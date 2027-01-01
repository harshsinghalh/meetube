"""Prepare a local, seekable StemFusion bundle. No media is sent to a server."""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import shutil
import struct
import tempfile
from typing import NamedTuple
from zipfile import ZIP_STORED, ZipFile, ZipInfo

import numpy as np

STEMS = ("vocals", "drums", "bass", "other")
MODELS = ("v1-Small", "v1-Large")
BLOCK = 65536
MAX_BYTES = 2**31 - 1


class Audio(NamedTuple):
    rate: int
    frames: int
    channels: int
    format: int
    width: int
    offset: int


def dimensions(rate: int, frames: int) -> None:
    if not 8000 <= rate <= 192000 or not 0 < frames <= rate * 1200:
        raise ValueError("Expected 8–192 kHz and up to 20 minutes of nonempty audio.")
    if frames * 16 + 4096 > MAX_BYTES:
        raise ValueError("A StemFusion file must be smaller than 2 GiB.")


def inspect_wav(path: Path) -> Audio:
    """Validate the PCM extent before allocating tensors or loading the model."""
    if not path.is_file():
        raise ValueError(f"Expected a local WAV file: {path.name}")
    with path.open("rb") as f:
        size = os.fstat(f.fileno()).st_size
        header = f.read(12)
        if len(header) != 12:
            raise ValueError(f"Invalid or truncated RIFF WAV: {path.name}")
        riff, length, wave = struct.unpack("<4sI4s", header)
        if riff != b"RIFF" or wave != b"WAVE" or length + 8 != size:
            raise ValueError(f"Invalid or truncated RIFF WAV: {path.name}")
        fmt = None
        for _ in range(1024):
            if f.tell() + 8 > size:
                break
            key, count = struct.unpack("<4sI", f.read(8))
            offset = f.tell()
            if offset + count > size:
                raise ValueError("Truncated WAV chunk.")
            if key == b"fmt ":
                if fmt is not None or count < 16:
                    raise ValueError("Invalid WAV format header.")
                fmt = f.read(min(count, 40))
            elif key == b"data":
                if fmt is None:
                    raise ValueError("WAV format must precede samples.")
                kind, channels, rate, speed, stride, bits = struct.unpack_from("<HHIIHH", fmt)
                if kind == 0xFFFE:  # WAVE_FORMAT_EXTENSIBLE
                    if len(fmt) < 40 or fmt[26:] != bytes.fromhex("000000001000800000aa00389b71"):
                        raise ValueError("Unknown extended WAV format.")
                    kind = struct.unpack_from("<H", fmt, 24)[0]
                if channels not in (1, 2) or (kind, bits) not in ((1, 16), (1, 24), (1, 32), (3, 32)):
                    raise ValueError("Expected mono/stereo 16/24/32-bit PCM or 32-bit float WAV.")
                if stride != channels * (bits // 8) or speed != rate * stride or count % stride:
                    raise ValueError("Inconsistent WAV frame size.")
                dimensions(rate, count // stride)
                return Audio(rate, count // stride, channels, kind, bits // 8, offset)
            f.seek(offset + count + (count & 1))
    raise ValueError("Missing WAV data or too many chunks.")


def samples(path: Path, info: Audio):
    """Yield frame-major normalized blocks, including both channels for mono."""
    with path.open("rb") as f:
        f.seek(info.offset)
        for start in range(0, info.frames, BLOCK):
            n = min(BLOCK, info.frames - start)
            size = n * info.channels * info.width
            data = f.read(size)
            if len(data) != size:
                raise ValueError("WAV changed during conversion.")
            if info.format == 3:
                block = np.frombuffer(data, dtype="<f4")
            elif info.width == 3:
                # Left justify signed 24-bit samples in little-endian int32.
                wide = np.zeros((n * info.channels, 4), dtype=np.uint8)
                wide[:, 1:] = np.frombuffer(data, dtype=np.uint8).reshape(-1, 3)
                block = wide.view("<i4").astype(np.float32) / 2**31
            else:
                block = np.frombuffer(data, dtype=f"<i{info.width}").astype(np.float32)
                block /= 2 ** (8 * info.width - 1)
            if not np.isfinite(block).all():
                raise ValueError("Non-finite WAV samples.")
            yield np.broadcast_to(block.reshape(n, info.channels), (n, 2))


def write_bundle(dest: Path, model: str, rate: int, frames: int, blocks) -> None:
    """Write in canonical order with no data descriptors, compression or source metadata."""
    dimensions(rate, frames)
    if model not in (*MODELS, "user"):
        raise ValueError("Unknown model.")
    manifest = dict(version=1, sample_rate=rate, channels=2, frames=frames,
                    encoding="s16le", model=model, stems=STEMS)
    # If any stem would clip, attenuate all four equally. Never normalize them independently.
    peak = 1.0
    for stem in STEMS:
        for block in blocks(stem):
            if not np.isfinite(block).all():
                raise ValueError("Non-finite stem samples.")
            peak = max(peak, float(np.max(np.abs(block))))
    if peak > 1.0:
        print(f"Applying {(-20 * math.log10(peak)):.2f} dB to all stems to prevent clipping.")
    with tempfile.TemporaryDirectory(prefix=".stemfusion-", dir=dest.parent) as temp:
        staged = Path(temp) / "bundle"
        with ZipFile(staged, "x", ZIP_STORED, allowZip64=False) as archive:
            archive.writestr(ZipInfo("manifest.json"), json.dumps(manifest, separators=(",", ":")))
            for stem in STEMS:
                count = 0
                with archive.open(ZipInfo(stem + ".pcm"), "w") as out:
                    for block in blocks(stem):
                        if block.ndim != 2 or block.shape[1] != 2 or not np.isfinite(block).all():
                            raise ValueError("Expected finite stereo samples.")
                        count += len(block)
                        if count > frames:
                            raise ValueError("Stem is longer than the source.")
                        pcm = np.rint(block * (32768.0 / peak)).clip(-32768, 32767)
                        out.write(pcm.astype("<i2").tobytes())
                if count != frames:
                    raise ValueError("Stem is shorter than the source.")
        # Publish a complete file only. Hard linking fails safely if a concurrent export won.
        os.link(staged, dest)


def pack(folder: Path, dest: Path) -> None:
    files = {name: folder / (name + ".wav") for name in STEMS}
    info = {key: inspect_wav(path) for key, path in files.items()}
    first = info[STEMS[0]]
    if any((item.rate, item.frames) != (first.rate, first.frames) for item in info.values()):
        raise ValueError("The four stems must have the same sample rate and length.")
    check_space(dest, first.frames)
    write_bundle(dest, "user", first.rate, first.frames, lambda name: samples(files[name], info[name]))


def check_space(dest: Path, frames: int) -> None:
    if dest.suffix.lower() != ".stemfusion" or os.path.lexists(dest):
        raise ValueError("Choose an unused output filename ending in .stemfusion.")
    if shutil.disk_usage(dest.parent).free < frames * 16 + 4096:
        raise ValueError("Insufficient space for the bundle.")


def verify_weights(directory: Path, names) -> None:
    """The reviewed release embeds an eight-hex-digit SHA-256 prefix in each name."""
    for name in names:
        path = directory / name
        if not path.is_file():
            raise ValueError(f"Missing local checkpoint {name}. See README.md for setup.")
        prefix = path.stem.rsplit("-", 1)[-1]
        with path.open("rb") as f:
            sha = hashlib.file_digest(f, "sha256").hexdigest()
        if len(prefix) != 8 or not sha.startswith(prefix):
            raise ValueError(f"Checkpoint checksum failed: {name}")


def separate(source: Path, dest: Path, weights: Path, model: str, quality: str | None, device: str | None) -> None:
    info = inspect_wav(source)
    check_space(dest, info.frames)
    if info.frames < info.rate // 10:
        raise ValueError("Use at least 100 ms of audio for separation.")
    # torchaudio builds a kernel at the reduced sample-rate ratio.
    if max(44100, info.rate) // math.gcd(44100, info.rate) > 2048:
        raise ValueError("Use a conventional WAV sample rate, for example 44100 or 48000 Hz.")
    import torch
    from stem_fission import MODELS as specifications, StemSeparator

    spec = specifications[model]
    verify_weights(weights, (spec.encoder_weights, *spec.separator_weights.values()))
    separator = StemSeparator.from_pretrained(model, weights_dir=weights, quality=quality, device=device)
    waveform = np.empty((2, info.frames), dtype=np.float32)
    for i, block in enumerate(samples(source, info)):
        waveform[:, i * BLOCK:i * BLOCK + len(block)] = block.T
    result = separator.separate(torch.from_numpy(waveform), info.rate)
    if set(result) != set(STEMS):
        raise ValueError("The separator did not return four stems.")

    def blocks(name):
        track = result[name]
        if tuple(track.shape) != (2, info.frames):
            raise ValueError("The separator lost frame alignment.")
        for i in range(0, info.frames, BLOCK):
            yield track[:, i:i + BLOCK].detach().cpu().float().numpy().T

    write_bundle(dest, model, info.rate, info.frames, blocks)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="mode", required=True)
    mix = sub.add_parser("separate", help="Separate an authorized local WAV using Meta Stem Fission")
    mix.add_argument("source", type=Path)
    mix.add_argument("dest", type=Path)
    mix.add_argument("--weights-dir", type=Path, required=True)
    mix.add_argument("--model", choices=MODELS, default="v1-Small")
    mix.add_argument("--quality", choices=("medium", "high", "highest"))
    mix.add_argument("--device", choices=("cuda", "cpu"))
    stems = sub.add_parser("pack", help="Package four previously aligned WAV stems")
    stems.add_argument("source", type=Path)
    stems.add_argument("dest", type=Path)
    args = parser.parse_args()
    try:
        if args.mode == "pack":
            pack(args.source, args.dest)
        else:
            separate(args.source, args.dest, args.weights_dir, args.model, args.quality, args.device)
    except (ImportError, OSError, RuntimeError, ValueError, struct.error, MemoryError) as error:
        parser.error(str(error) or type(error).__name__)
    print(f"Ready: {args.dest.name} ({args.dest.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()
