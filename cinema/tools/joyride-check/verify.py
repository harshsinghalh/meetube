"""Check embedded Joyride sources, merged release manifest or packaged APK offline."""
import argparse
from pathlib import Path
import os
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[3]
JOY = ROOT / "cinema/joyride"
APP = JOY / "app/src/main"
HOST = "io.github.harshsinghalh.meetube.lighting"
PREFIX = "inc.fun.joyride."
GATE = "com.newtube.mobile.ui.hable.JoyrideProfileGate"
ANDROID = "{http://schemas.android.com/apk/res/android}"
MERGED = ROOT / ("mobile/build/intermediates/merged_manifest/stmobileRelease/"
                 "processStmobileReleaseMainManifest/AndroidManifest.xml")
FILES = ["commands.mjs", "android.mjs", "session.mjs", "peer.mjs", "timing.json"]


def require(test, message):
    if not test:
        raise SystemExit("Joyride check failed: " + message)


def backup(legacy, modern):
    for section in (legacy, modern.find("cloud-backup"), modern.find("device-transfer")):
        require(section is not None, "missing backup policy")
        private = {e.get("path") for e in section.findall("exclude") if e.get("domain") == "sharedpref"}
        require({"joyride_account.xml", "joyride_setup.xml"} <= private, section.tag + " exclusion")


def components(xml, gate="@bool/joyride_supported", local=False):
    app = xml.find("application")
    require(app is not None, "missing application")
    if not local:
        require(xml.get("package") == HOST, "wrong package")
        require(all(app.get(ANDROID + k, "false") == "false" for k in ("debuggable", "testOnly")), "test APK")
    grants = {u.get(ANDROID + "name") for u in xml.findall("uses-permission")}
    for perm in ("FOREGROUND_SERVICE_MEDIA_PROJECTION", "FOREGROUND_SERVICE_MICROPHONE", "RECORD_AUDIO"):
        require("android.permission." + perm in grants, "missing " + perm)
    expected = {
        GATE: ("receiver", None),
        PREFIX + "MainActivity": ("activity", None),
        HOST + ".WidgetStart": ("activity-alias", None),
        PREFIX + "StartWidget": ("receiver", None),
        PREFIX + "StartTile": ("service", "android.permission.BIND_QUICK_SETTINGS_TILE"),
        PREFIX + "SignInService": ("service", None),
        PREFIX + "skydive.SkydiveForeground": ("service", None),
        PREFIX + "skydive.SkydiveWindows": ("service", "android.permission.BIND_ACCESSIBILITY_SERVICE"),
    }
    for c in app:
        name = c.get(ANDROID + "name", "").replace("${applicationId}", HOST)
        if local and name.startswith("."):
            name = PREFIX + name[1:]
        if not (name.startswith(PREFIX) or name in (GATE, HOST + ".WidgetStart")):
            continue
        require(name in expected, "unexpected or duplicate component " + name)
        tag, permission = expected.pop(name)
        require(c.tag == tag and c.get(ANDROID + "enabled") == gate, name + " API gate")
        require(c.get(ANDROID + "exported") == ("true" if permission else "false"), name + " visibility")
        if name == GATE:
            require(c.get(ANDROID + "process") in (None, HOST) and not c.findall("intent-filter"),
                    "profile gate must be private and in the host")
        elif tag != "activity-alias":
            require(c.get(ANDROID + "process") in (":joyride", HOST + ":joyride"),
                    name + " must share the Joyride process")
        if permission:
            require(c.get(ANDROID + "permission") == permission, name + " permission")
        if tag in ("activity", "activity-alias"):
            require(not c.findall("intent-filter"), name + " unexpected public launcher")
        if tag == "activity-alias":
            require(c.get(ANDROID + "targetActivity") in (PREFIX + "MainActivity", ".MainActivity"), "widget target")
        if name.endswith(".SkydiveForeground"):
            types = c.get(ANDROID + "foregroundServiceType", "")
            require(set(types.split("|")) == {"mediaProjection", "microphone"} or types == "0x000000a0",
                    "unexpected screen or microphone service type")
    require(not expected, "missing " + ", ".join(expected))


def source_checks():
    components(ET.parse(APP / "AndroidManifest.xml").getroot(), local=True)
    for folder, expected in [("values", "false"), ("values-v33", "true")]:
        tree = ET.parse(APP / f"res/{folder}/availability.xml")
        require(tree.findtext("bool[@name='joyride_supported']") == expected, folder + " API gate")
    rules = ROOT / "mobile/src/main/res/xml"
    backup(ET.parse(rules / "backup_rules.xml").getroot(), ET.parse(rules / "data_extraction_rules.xml").getroot())


def aapt2():
    sdk = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT", "")
    tool = shutil.which("aapt2") or Path(sdk) / "build-tools/36.0.0/aapt2"
    require(Path(tool).is_file(), "set ANDROID_HOME or provide aapt2 on PATH")
    return str(tool)


def binary_xml(apk, path):
    output = subprocess.check_output([aapt2(), "dump", "xmltree", str(apk), "--file", path], text=True)
    root = ET.Element("document")
    stack = [(-1, root)]
    for line in output.splitlines():
        prefix = line.lstrip()
        if prefix.startswith("E: "):
            indent = len(line) - len(prefix)
            while stack[-1][0] >= indent:
                stack.pop()
            stack.append((indent, ET.SubElement(stack[-1][1], prefix.split()[1])))
        elif prefix.startswith("A: "):
            key, _, value = prefix[3:].partition("=")
            key = key.split("(")[0].replace("http://schemas.android.com/apk/res/android:", ANDROID)
            stack[-1][1].set(key, value.split(" (Raw: ")[0].strip('"'))
    require(len(root) == 1, "cannot read " + path)
    return root[0]


def packaged_resources(apk):
    resources = {}
    values = {}
    active = None
    with subprocess.Popen([aapt2(), "dump", "resources", str(apk)], stdout=subprocess.PIPE, text=True,
                          errors="replace") as process:
        for line in process.stdout:
            if line.startswith("    resource "):
                active = None
                _, key, name, *_ = line.split()
                if name in ("xml/backup_rules", "xml/data_extraction_rules", "bool/joyride_supported"):
                    active = name
                    resources[name] = "@" + key
                    values[name] = {}
            elif active:
                matched = re.match(r"\s+\(([^)]*)\) (?:\(file\) )?(\S+)", line)
                if matched:
                    values[active][matched[1]] = matched[2]
        require(process.wait() == 0, "aapt2 resource dump")
    require(values.get("bool/joyride_supported") == {"": "false", "v33": "true"}, "packaged API 33 gate")
    manifest = binary_xml(apk, "AndroidManifest.xml")
    components(manifest, resources["bool/joyride_supported"])
    parsed = []
    for attr, name in [("fullBackupContent", "xml/backup_rules"), ("dataExtractionRules", "xml/data_extraction_rules")]:
        require(name in resources and manifest.find("application").get(ANDROID + attr) == resources[name], attr)
        require(set(values[name]) == {""}, "unexpected backup policy variant")
        parsed.append(binary_xml(apk, values[name][""]))
    backup(*parsed)


def packaged_code(apk):
    with ZipFile(apk) as archive:
        names = archive.namelist()
        for name in FILES:
            key = "assets/skydive/" + name
            require(names.count(key) == 1, key)
            require(archive.read(key) == (JOY / "kernel/runtime/skydive" / name).read_bytes(), key + " changed")
        targets = {n.split("/")[1] for n in names if n.startswith("lib/") and n.endswith(".so")}
        require(targets, "missing native libraries")
        for target in targets:
            for filename in ("libjingle_peerconnection_so.so", "libquickjs.so"):
                key = f"lib/{target}/{filename}"
                require(names.count(key) == 1, key)
        missing = {b"Linc/fun/joyride/" + n + b";" for n in (
            b"MainActivity", b"LoginCallback", b"ChatLogin", b"SignInService", b"skydive/SkydivePeer",
            b"skydive/SkydiveForeground", b"skydive/SkydiveWindows", b"skydive/SkydiveSignaling")}
        missing.add(b"Lcom/newtube/mobile/ui/hable/JoyrideProfileGate;")
        for name in names:
            if re.fullmatch(r"classes\d*\.dex", name):
                data = archive.read(name)
                missing = {descriptor for descriptor in missing if descriptor not in data}
                require(b"Linc/fun/joyride/LoginCallbackTest;" not in data, "test class in release")
        require(not missing, "DEX descriptors missing " + repr(missing))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--source", action="store_true", help="source manifest and policy checks only")
    mode.add_argument("--apk", type=Path, help="verify final package directly with Android Build Tools 36")
    args = parser.parse_args()
    source_checks()
    if args.apk:
        packaged_resources(args.apk)
        packaged_code(args.apk)
        print("Joyride packaged manifest, API gate, backup exclusions, runtime, ABI and DEX checks passed.")
    elif not args.source:
        require(MERGED.is_file(), "assemble the embedded stmobileRelease manifest first")
        components(ET.parse(MERGED).getroot())
        print("Joyride merged release manifest and source checks passed.")
    else:
        print("Joyride source manifest, API gate and backup exclusion checks passed.")
