"""Validate the complete signed Lighting set before preparing the update channel.

No credentials, signing, remote writes or changes to input APKs. Use a new output
directory. The optional parts let old Lighting clients reconstruct a signed APK.
"""
import argparse
import hashlib
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

PACKAGE = "io.github.harshsinghalh.meetube.lighting"
CERT = "32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055"
ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64")
MAX = 256 * 1024 * 1024


def require(condition, message):
    if not condition:
        raise ValueError(message)


def checked_apk(tools, path, abi, version, code):
    require(0 < path.stat().st_size <= MAX, "APK outside client size limit")
    def tool(name, *args):
        return subprocess.check_output([tools/name, *args, path], text=True)
    signature = tool("apksigner", "verify", "--verbose", "--print-certs")
    require(re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)$", signature, re.M)
            == [CERT], "Unexpected signer")
    info = tool("aapt", "dump", "badging")
    require(info.startswith(f"package: name='{PACKAGE}' versionCode='{code}' versionName='{version} Lighting' "),
            "Host version or package mismatch")
    require(f"native-code: '{abi}'" in info.splitlines(), "CPU mismatch")
    require("sdkVersion:'29'" in info.splitlines(), "Review minimum Android version")
    tool("zipalign", "-c", "-P", "16", "4")
    with zipfile.ZipFile(path) as apk:
        names = apk.namelist()
        require(len(names) == len(set(names)), "Duplicate ZIP entries")
        require(apk.testzip() is None, "Corrupt APK")
        for entry in (f"lib/{abi}/libquickjs.so", f"lib/{abi}/libhabble_asr.so",
                      "assets/skydive/peer.mjs", "classes.dex", "AndroidManifest.xml"):
            require(entry in names and apk.getinfo(entry).file_size > 0, "Missing " + entry)
        # Each ABI must carry exactly the same app code and resources.
        return {name: hashlib.sha256(apk.read(name)).digest() for name in names
                if not name.startswith(("lib/", "META-INF/")) and not name.endswith("/")}


def parts(path):
    """Split in order and re-read the result, using bounded memory."""
    width, extra = divmod(path.stat().st_size, 3)
    require(3 <= path.stat().st_size <= MAX, "Invalid split size")
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for index in range(1, 4):
            dest = path.with_name(path.name+".part"+str(index))
            left = width + (index <= extra)
            with dest.open("xb") as out:
                while left:
                    block = source.read(min(1048576, left))
                    if not block:
                        break
                    out.write(block)
                    left -= len(block)
            require(0 < dest.stat().st_size < 100*1024*1024, "Invalid part size")
            with dest.open("rb") as check:
                for block in iter(lambda:check.read(1048576), b""):
                    digest.update(block)
    return digest.hexdigest()


def prepare(tools, source, output, version, include_parts):
    match = re.fullmatch(r"1\.0\.([1-9][0-9]{0,3})",version)
    require(match, "Invalid Lighting version")
    require(not output.exists(), "Use a fresh destination")
    code = 10000 + int(match[1])
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        folder = Path(tmp)/"files"
        folder.mkdir()
        sums = []
        reference = None
        for abi in ABIS:
            suffix = "" if abi == ABIS[0] else "-" + abi
            name = f"MeeTube-Lighting-{version}{suffix}.apk"
            apk = folder/name
            shutil.copyfile(source/name, apk)
            payload = checked_apk(tools,apk,abi,version,code)
            if reference is None:
                reference = payload
            require(reference == payload, "Different app code or resources across devices")
            with apk.open("rb") as f:
                digest = hashlib.sha256()
                for block in iter(lambda:f.read(1048576), b""):
                    digest.update(block)
            if include_parts:
                require(digest.hexdigest() == parts(apk), "Parts did not reassemble")
            sums.append(digest.hexdigest() + "  " + name + "\n")
            print(abi, name, digest.hexdigest(), flush=True)
        (folder/"SHA256SUMS").write_text("".join(sums), encoding="ascii")
        folder.rename(output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", required=True, type=Path)
    parser.add_argument("--parts", action="store_true")
    parser.add_argument("version")
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    prepare(args.build_tools, args.input, args.output, args.version, args.parts)
