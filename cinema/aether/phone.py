"""Prepare an unsigned single-ABI APK before zipalign and signing.

Automix weights move to first use. Keep mmap resources and video uncompressed.
Optional NDK stripping and stronger DEFLATE keep the ARM64 download below
GitHub's 100 MiB Git object limit without resampling any media.
"""
import argparse
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile
import zlib

WEIGHTS = {"assets/beat_this_final0_q8.onnx", "assets/vocals_umxhq_int8.onnx"}


def compact_entries(original, dest, abi, strip, sevenzip):
    """Build a standard DEFLATE archive containing only code, with no directory records."""
    expected = {}
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        for entry in original.infolist():
            name = entry.filename
            dex = re.fullmatch(r"classes[0-9]*\.dex", name)
            native = (name.startswith(f"lib/{abi}/") and
                      re.fullmatch(r"lib/[\w-]+/[\w.-]+\.so", name) and
                      entry.compress_type == zipfile.ZIP_DEFLATED)
            if not dex and not native:
                continue
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(original.read(entry))
            if native:
                subprocess.run([strip, "--strip-unneeded", str(path)], check=True)
            expected[name] = zlib.crc32(path.read_bytes()) if native else entry.CRC
        # Never update a stale archive. Using an explicit list avoids extra
        # filesystem entries, and disables extra creation timestamps.
        archive = root / "code.zip"
        subprocess.run([sevenzip, "a", "-tzip", "-mm=Deflate", "-mx=7", "-mmt=3",
                        "-mtc=off", "-bd", str(archive), *sorted(expected)],
                       cwd=root, check=True)
        with zipfile.ZipFile(archive) as code:
            if set(code.namelist()) != expected.keys() or any(
                item.compress_type != zipfile.ZIP_DEFLATED or expected[item.filename] != item.CRC
                for item in code.infolist()
            ):
                raise ValueError("Unexpected compact archive contents")
        shutil.copyfile(archive, dest)
    return expected


def mirror(source, dest, abi, strip=None, sevenzip=None):
    if source.resolve() == dest.resolve():
        raise ValueError("Choose a different output file")
    if bool(strip) != bool(sevenzip):
        raise ValueError("Provide both --strip and --sevenzip for compact packaging")
    with zipfile.ZipFile(source) as original:
        if not WEIGHTS.issubset(original.namelist()):
            raise ValueError("Expected a full AETHER distribution")
        expected = compact_entries(original, dest, abi, strip, sevenzip) if strip else {}
        with zipfile.ZipFile(dest, "a" if expected else "w") as output:
            for item in original.infolist():
                name = item.filename
                if name in WEIGHTS or name in expected:
                    continue
                if name.startswith("lib/") and not name.startswith(f"lib/{abi}/"):
                    continue
                dex = name.startswith("classes") and name.endswith(".dex")
                compression = zipfile.ZIP_DEFLATED if dex else item.compress_type
                output.writestr(name, original.read(item), compress_type=compression, compresslevel=9)
                expected[name] = item.CRC
    with zipfile.ZipFile(dest) as result:
        names = result.namelist()
        if (f"lib/{abi}/libaether_analysis.so" not in names or len(names) != len(expected)
                or set(names) != expected.keys() or result.testzip() is not None):
            raise ValueError("Damaged APK or wrong ABI")
        for name, crc in expected.items():
            if result.getinfo(name).CRC != crc:
                raise ValueError("Changed content " + name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("abi", choices=("arm64-v8a", "armeabi-v7a", "x86_64"))
    parser.add_argument("--strip", help="Absolute path to the Android NDK llvm-strip")
    parser.add_argument("--sevenzip", help="Absolute path to 7za or 7zz")
    args = parser.parse_args()
    mirror(args.source, args.output, args.abi, args.strip, args.sevenzip)
