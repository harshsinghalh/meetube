"""Prepare a device-specific unsigned mirror from the full unsigned APK before zipalign/signing.

Keep every executable and resource for the requested ABI. Only the Automix weights move to
first use. Deflate the DEX files for installation by ART on Android 10+. Preserve the compression mode of mmap resources and videos.
"""
import argparse
import zipfile
from pathlib import Path

WEIGHTS = {"assets/beat_this_final0_q8.onnx", "assets/vocals_umxhq_int8.onnx"}


def mirror(source, dest, abi):
    with zipfile.ZipFile(source) as original, zipfile.ZipFile(dest, "w") as output:
        if not WEIGHTS.issubset(original.namelist()):
            raise ValueError("Expected a full AETHER distribution")
        for item in original.infolist():
            if item.filename in WEIGHTS:
                continue
            if item.filename.startswith("lib/") and not item.filename.startswith("lib/"+abi+"/"):
                continue
            data = original.read(item)
            dex = item.filename.startswith("classes") and item.filename.endswith(".dex")
            compression = zipfile.ZIP_DEFLATED if dex else item.compress_type
            output.writestr(item.filename, data, compress_type=compression, compresslevel=9)
    with zipfile.ZipFile(source) as original, zipfile.ZipFile(dest) as result:
        names = set(result.namelist())
        if f"lib/{abi}/libaether_analysis.so" not in names or result.testzip() is not None:
            raise ValueError("Damaged APK or wrong ABI")
        for item in original.infolist():
            if not item.filename.startswith("lib/") and item.filename not in WEIGHTS:
                if result.getinfo(item.filename).CRC != item.CRC:
                    raise ValueError("Changed content " + item.filename)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("abi", choices=("arm64-v8a", "armeabi-v7a", "x86_64"))
    args = parser.parse_args()
    mirror(args.source, args.output, args.abi)
