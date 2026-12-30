"""Compare the signed single-ABI APK with the universal unsigned release.

Use apksigner to verify the signer separately. This checks the packaging
transformation on our own local build artifacts, including native stripping.
"""
import argparse
from hashlib import sha256
from pathlib import Path
from struct import unpack_from
from zipfile import ZipFile

from phone import WEIGHTS

SIGNATURE_FILES = {"META-INF/LIGHTING.RSA", "META-INF/LIGHTING.SF", "META-INF/MANIFEST.MF"}


def require(test, message):
    if not test:
        raise ValueError(message)


def load_segments(data, abi, page_size):
    """Compare every byte mapped by the loader except the ELF file header.

    Removing non-runtime symbols may change ELF section table metadata. Check
    the program headers, including load offsets and virtual addresses, instead.
    """
    wide = abi in ("arm64-v8a", "x86_64")
    require(data[:4] == b"\x7fELF" and data[4:6] == bytes((2 if wide else 1, 1)), "ELF format")
    machine = {"arm64-v8a": 183, "armeabi-v7a": 40, "x86_64": 62}[abi]
    require(unpack_from("<H", data, 18)[0] == machine, "ELF architecture")
    header_size, ph_size = (64, 56) if wide else (52, 32)
    index = unpack_from("<Q", data, 32)[0] if wide else unpack_from("<I", data, 28)[0]
    stride, count = unpack_from("<HH", data, 54 if wide else 42)
    require(stride == ph_size and index + stride * count <= len(data), "ELF program header")
    segments = []
    for i in range(count):
        pos = index + i * stride
        if wide:
            kind, flags, off, addr, _, size, mem, align = unpack_from("<IIQQQQQQ", data, pos)
        else:
            kind, off, addr, _, size, mem, flags, align = unpack_from("<IIIIIIII", data, pos)
        if kind != 1:  # PT_LOAD
            continue
        require(off + size <= len(data) and mem >= size, "Invalid load segment")
        require(align >= page_size and (addr - off) % page_size == 0,
                f"requires {page_size} byte alignment, got {align}")
        segments.append((off, addr, flags, size, mem, align, data[max(header_size, off):off + size]))
    require(segments, "No ELF load segments")
    return segments


def verify(source, signed, abi, page_size):
    with ZipFile(source) as original, ZipFile(signed) as apk:
        require(WEIGHTS.issubset(original.namelist()), "Expected universal AETHER distribution")
        expected = {name for name in original.namelist()
                    if (not name.startswith("lib/") or name.startswith(f"lib/{abi}/"))
                    and name not in WEIGHTS}
        require(len(set(apk.namelist())) == len(apk.namelist()), "Duplicate entries")
        # V2/V3-only builds have no legacy JAR signature entries. All three
        # files must appear together on older packages. The distribution gate
        # separately verifies the signing block and exact signer with apksigner.
        require(set(apk.namelist()) in (expected, expected | SIGNATURE_FILES), "Unexpected files or omissions")
        native_count = 0
        for name in sorted(expected):
            before, after = original.read(name), apk.read(name)
            if name.startswith("lib/"):
                try:
                    require(load_segments(before, abi, page_size) == load_segments(after, abi, page_size),
                            "changed native payload")
                except ValueError as error:
                    raise ValueError(f"{name} {error}") from error
                native_count += 1
            else:
                require(before == after, name)
        require(native_count, "Missing native libraries")
        print(abi, "verified", native_count, "native libraries at", page_size, "byte page size and",
              len(expected) - native_count, "byte-identical non-native entries")
        print(signed.name, signed.stat().st_size, "bytes", sha256(signed.read_bytes()).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("signed", type=Path)
    parser.add_argument("abi", choices=("arm64-v8a", "armeabi-v7a", "x86_64"))
    parser.add_argument("--page-size", type=int, choices=(4096, 16384),
                        help="Required ELF alignment. Defaults to 16 KiB on 64-bit ABIs and 4 KiB on 32-bit.")
    args = parser.parse_args()
    default_size = 4096 if args.abi == "armeabi-v7a" else 16384
    verify(args.source, args.signed, args.abi, args.page_size or default_size)
