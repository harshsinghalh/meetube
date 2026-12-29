"""Review gates for the integrated Lighting variant. Run after release assembly."""
import json
from pathlib import Path
import argparse
from xml.etree import ElementTree
from zipfile import ZipFile

root = Path(__file__).resolve().parents[2]
mobile = root / "mobile/build"
schema = root / "cinema/ott/app/build/schemas/com.euthopiar.data.local.AppDatabase/8.json"
manifest = mobile / "intermediates/merged_manifest/stmobileRelease/processStmobileReleaseMainManifest/AndroidManifest.xml"


def require(test, message):
    if not test:
        raise SystemExit(message)


def verify_backup_rules():
    rules = root / "mobile/src/main/res/xml"
    legacy = ElementTree.parse(rules / "backup_rules.xml").getroot()
    modern = ElementTree.parse(rules / "data_extraction_rules.xml")
    for section in (legacy, modern.find("cloud-backup"), modern.find("device-transfer")):
        require(section is not None, "Missing backup policy")
        excluded = {(e.get("domain"), e.get("path")) for e in section.findall("exclude")}
        required = {("root", "app_webview/"), ("root", "app_webview_myott/"),
                    ("file", "global_prefs/"), ("file", "datastore/euthopiar_settings.preferences_pb")}
        required.update(("sharedpref", name+".xml") for name in ("joyride_account", "joyride_setup", "aether_account", "AuthTokenCache",
            "trakt_auth_prefs", "simkl_auth_prefs", "euthopiar_session", "euthopiar_settings",
            "youtube_web_signin", "meetune_lock_code"))
        require(required <= excluded, f"Review {section.tag} privacy exclusions: {required - excluded}")


def verify_manifest():
    data = ElementTree.parse(manifest)
    ns = "{http://schemas.android.com/apk/res/android}"
    require(data.getroot().get("package") == "io.github.harshsinghalh.meetube.lighting", "Wrong host package")
    app = data.find("application")
    require(app.get(ns + "name") == "com.newtube.mobile.MobileMainApplication", "Wrong Application")
    require(app.get(ns+"dataExtractionRules") == "@xml/data_extraction_rules"
            and app.get(ns+"fullBackupContent") == "@xml/backup_rules", "Unexpected backup policy")
    verify_backup_rules()
    wake = "com.newtube.mobile.ui.hable."
    require(app.get(ns+"debuggable", "false") == "false" and app.get(ns+"testOnly", "false") == "false",
            "Debug or test-only manifest in release")
    require(sum(p.get(ns+"name") == "android.permission.ACCESS_LOCAL_NETWORK"
                for p in data.findall("uses-permission")) == 1, "Review local network permission declarations")
    listener = app.find(f"service[@{ns}name='{wake}HableService']")
    require(listener is not None and listener.get(ns+"exported") == "false"
            and listener.get(ns+"foregroundServiceType") == "microphone"
            and listener.get(ns+"stopWithTask") == "true" and not listener.findall("intent-filter"),
            "Review merged wake service exposure and lifetime")
    for name in ("HableEntry", "HableSettings"):
        activity = app.find(f"activity[@{ns}name='{wake}{name}']")
        require(activity is not None and activity.get(ns+"exported") == "false"
                and not activity.findall("intent-filter"), f"Unexpected public Hable entry {name}")
    permissions = {p.get(ns+"name") for p in data.findall("uses-permission")}
    required = {"RECORD_AUDIO","POST_NOTIFICATIONS","FOREGROUND_SERVICE",
                "FOREGROUND_SERVICE_MICROPHONE","SYSTEM_ALERT_WINDOW"}
    require({"android.permission."+key for key in required} <= permissions, "Missing Hable grant declaration")
    providers = [n for n in app.findall("provider") if n.get(ns+"name") == "com.newtube.mobile.ott.OttStyleProvider"]
    require(len(providers) == 1 and providers[0].get(ns+"exported") == "false"
            and providers[0].get(ns+"grantUriPermissions") == "false" and providers[0].get(ns+"process") is None
            and providers[0].get(ns+"authorities") == data.getroot().get("package")+".myott.styles",
            "Review the private My OTT provider")
    embedded = {n.get(ns+"name"): n for n in app if n.get(ns+"name", "").startswith("com.euthopiar.")}
    require(set(embedded) == {"com.euthopiar.HableCueSettings","com.euthopiar.StudioActivity", "com.euthopiar.MainActivity", "com.euthopiar.download.EuthopiarDownloadService",
                              "com.euthopiar.download.EuthopiarDownloadJobService"}, "Review new components")
    for node in embedded.values():
        require(node.get(ns+"process") == ":myott" and node.get(ns+"exported") == "false", "Unsafe component")
        require(not node.findall(".//data"), "Review links shared with the host")
    require(not embedded["com.euthopiar.MainActivity"].findall("intent-filter"), "Extra launcher or URL handler")


def verify_database():
    db = json.loads(schema.read_text())["database"]
    require(db["version"] == 8 and db["identityHash"] == "05d95d5ec411e58942b2891295424783",
            "Review database changes and migration tests before upgrading")
    tables = {row["tableName"]: row["primaryKey"]["columnNames"] for row in db["entities"]}
    require(tables["watchlist"] == ["mediaId", "profileId"], "Watchlist lost profile boundaries")


def verify_apk(path, expected_abi=None):
    with ZipFile(path) as apk:
        names = apk.namelist()
        # Check the resolved version in the host. The standalone library has an older transitive edge.
        version = apk.read("META-INF/androidx.fragment_fragment.version").decode().strip()
        require(tuple(map(int, version.split(".")[:2])) >= (1, 3), "Fragment too old for activity results")
        require(any(name.startswith("assets/selfiesegmentation_mlkit") and name.endswith(".tflite") for name in names),
                "Missing local portrait model")
        targets = ["arm64-v8a","armeabi-v7a"]
        if expected_abi:
            present = {name.split("/")[1] for name in names if name.startswith("lib/") and name.endswith(".so")}
            require(present == {expected_abi}, f"Expected {expected_abi} only, found {present}")
            targets = [expected_abi]
        elif path.name.endswith("-x86_64.apk"):
            targets = ["x86_64"]
        elif path.name.endswith("-armeabi-v7a.apk"):
            targets = ["armeabi-v7a"]
        elif path.name.endswith("-arm64-v8a.apk"):
            targets = ["arm64-v8a"]
        for abi in targets:
            for library in ["xeno_native", "quickjs", "nuvio_engine", "ffmpegJNI", "j2v8"]:
                name = f"lib/{abi}/lib{library}.so"
                require(names.count(name) == 1, "Missing or duplicated " + name)
        seen = set()
        expected = {"com/newtube/mobile/ui/hable/Hable", "com/newtube/mobile/ui/hable/HableOrb",
                    "com/euthopiar/HableCaptions", "com/euthopiar/HableCueSettings",
                    "com/newtube/mobile/ui/vision/Vision", "com/newtube/mobile/ui/vision/VisionStudio",
                    "com/newtube/mobile/ui/vision/VisionEffect", "androidx/media3/transformer/Transformer",
                    "com/newtube/mobile/ui/hable/HablePanel", "com/newtube/mobile/ui/hable/HableSettings",
                    "com/newtube/mobile/ui/hable/WakeRecorder", "com/euthopiar/HableOtt",
                    "com/newtube/mobile/ui/hable/HableService", "com/newtube/mobile/ui/hable/HomeLens",
                    "com/newtube/mobile/ui/hable/HableEntry", "com/newtube/mobile/ui/hable/VoiceLight",
                    "com/newtube/mobile/ui/hable/HableCosmos", "com/newtube/mobile/ui/hable/HableLiquid",
                    "com/newtube/mobile/ui/hable/UniverseRenderer", "com/newtube/mobile/ui/hable/UniverseSurface",
                    "com/newtube/mobile/ui/hable/UniverseMotion", "com/newtube/mobile/ui/hable/UniverseParticles",
                    "com/newtube/mobile/ui/hable/UniverseExplorer", "com/newtube/mobile/ui/hable/UniverseCanvas",
                    "com/euthopiar/StudioKt", "com/euthopiar/StudioCatalog", "com/newtube/mobile/ott/OttStyleProvider",
                    "com/newtube/mobile/ui/meetune/OnDeviceMatte", "com/newtube/mobile/ui/meetune/JoiPortrait",
                    "com/newtube/mobile/ui/meetune/JoiSubject", "com/euthopiar/MainActivity", "com/euthopiar/data/local/AppDatabase_Impl",
                    "com/euthopiar/ui/navigation/AppNavHostKt", "com/euthopiar/ui/player/PlayerScreenKt",
                    "com/newtube/mobile/ott/EmbeddedOtt", "com/newtube/mobile/ott/LightingRelease",
                    "com/euthopiar/OttEffectsKt", "com/newtube/mobile/ott/OttControls",
                    "com/newtube/mobile/cinema/SakugaTimeline", "com/newtube/mobile/ui/meetune/JoiCutIn",
                    "com/newtube/mobile/ui/meetune/JoiRail", "com/newtube/mobile/ui/meetune/JoiStripLoop", "com/newtube/mobile/cinema/LightStrip"}
        for name in names:
            if name.startswith("classes") and name.endswith(".dex"):
                data = apk.read(name)
                seen.update(c for c in expected if ("L"+c+";").encode() in data)
                require(b"Lcheck/JoiProbe;" not in data and b"JOI_CAPTURES" not in data, "Test code in release")
        require(seen == expected, f"Missing components: {expected - seen}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", nargs="?", type=Path, default=mobile /
                        "outputs/apk/stmobile/release/mobile-stmobile-universal-release-unsigned.apk")
    parser.add_argument("--abi", choices=("arm64-v8a", "armeabi-v7a", "x86_64"),
                        help="Require exactly this ABI even after a distribution rename")
    args = parser.parse_args()
    verify_manifest()
    verify_database()
    verify_apk(args.apk, args.abi)
    print("Lighting manifest, My OTT schema, native libraries and APK classes checked.")
