"""Offline checks using deterministic non-musical synthetic samples only."""
import hashlib
import json
import os
import struct
import tempfile
import unittest
from dataclasses import replace
from pathlib import Path
from unittest.mock import patch
from zipfile import ZIP_STORED, ZipFile

import numpy as np

import prepare


def wav(path, data, *, channels=2, width=2, kind=1, rate=44100):
    stride = channels * width
    fmt = struct.pack("<HHIIHH", kind, channels, rate, rate * stride, stride, width * 8)
    body = b"WAVEfmt " + struct.pack("<I", len(fmt)) + fmt + b"data" + struct.pack("<I", len(data)) + data
    if len(data) % 2:
        body += b"\0"
    path.write_bytes(b"RIFF" + struct.pack("<I", len(body)) + body)


class ExportTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.folder = Path(temp.name)
        self.dest = self.folder / "output.stemfusion"
        self.source = self.folder / "vocals.wav"
        self.data = {}
        for i, name in enumerate(prepare.STEMS):
            pcm = np.zeros((prepare.BLOCK + 1, 2), dtype="<i2")
            pcm[i] = [32767, -32768]
            pcm[-1] = [i + 1, -(i + 1)]
            self.data[name] = pcm.tobytes()
            wav(self.folder / f"{name}.wav", self.data[name])

    def test_pcm_round_trip(self):
        prepare.pack(self.folder, self.dest)
        with ZipFile(self.dest) as z:
            self.assertEqual(z.namelist(), ["manifest.json", *[f"{s}.pcm" for s in prepare.STEMS]])
            self.assertTrue(all(item.compress_type == ZIP_STORED and item.flag_bits == 0 for item in z.infolist()))
            self.assertLessEqual(z.getinfo("manifest.json").file_size, 2048)
            self.assertEqual(json.loads(z.read("manifest.json")), {
                "version": 1, "sample_rate": 44100, "frames": prepare.BLOCK + 1,
                "channels": 2, "model": "user", "encoding": "s16le", "stems": list(prepare.STEMS)})
            for name in prepare.STEMS:
                self.assertEqual(z.read(name + ".pcm"), self.data[name])
        second = self.folder / "repeat.stemfusion"
        prepare.pack(self.folder, second)
        self.assertEqual(second.read_bytes(), self.dest.read_bytes())

    def test_non_sixteen_bit_and_mono(self):
        for width, kind, data in [
            (3, 1, bytes.fromhex("000080000040")),
            (4, 1, struct.pack("<ii", -(1 << 31), 1 << 30)),
            (4, 3, struct.pack("<ff", -1.0, 0.5))
        ]:
            with self.subTest(width=width, kind=kind):
                wav(self.source, data, channels=1, kind=kind, width=width)
                block = next(prepare.samples(self.source, prepare.inspect_wav(self.source)))
                np.testing.assert_array_equal(block, [[-1, -1], [0.5, 0.5]])

    def test_stereo_peak_gain_is_shared(self):
        for index, name in enumerate(prepare.STEMS):
            wav(self.folder / (name + ".wav"), struct.pack("<ff", 2 / (2**index), -1), kind=3, width=4)
        prepare.pack(self.folder, self.dest)
        with ZipFile(self.dest) as z:
            self.assertEqual(struct.unpack("<hh", z.read("vocals.pcm")), (32767, -16384))
            self.assertEqual(struct.unpack("<hh", z.read("bass.pcm")), (8192, -16384))

    def test_reject_truncated_invalid_and_nonfinite(self):
        valid = self.source.read_bytes()
        for size in [*range(12), 12, 20, 43, len(valid) - 1]:
            with self.subTest(size=size):
                self.source.write_bytes(valid[:size])
                with self.assertRaisesRegex(ValueError, "truncated RIFF WAV"):
                    prepare.pack(self.folder, self.dest)
        wav(self.source, struct.pack("<ff", np.nan, np.inf), kind=3, width=4)
        with self.assertRaisesRegex(ValueError, "Non-finite"):
            next(prepare.samples(self.source, prepare.inspect_wav(self.source)))
        self.assertFalse(self.dest.exists())

    def test_refuse_misaligned_sources(self):
        for data, rate in [(b"\x00" * 4, 44100), (self.data["vocals"], 48000)]:
            wav(self.source, data, rate=rate)
            with self.assertRaisesRegex(ValueError, "same sample rate"):
                prepare.pack(self.folder, self.dest)
        self.assertFalse(self.dest.exists())

    def test_rate_duration_and_storage_bounds(self):
        for rate, n in [(7999, 3), (192001, 10), (8000, 0), (44100, 44100 * 1200 + 1), (192000, 192000 * 1200)]:
            with self.assertRaises(ValueError):
                prepare.dimensions(rate, n)
        prepare.dimensions(44100, 44100 * 1200)
        with patch("prepare.shutil.disk_usage") as disk:
            disk.return_value.free = 0
            with self.assertRaisesRegex(ValueError, "Insufficient"):
                prepare.pack(self.folder, self.dest)

    def test_destination_collision_and_rollback(self):
        self.dest.write_bytes(b"older")
        with self.assertRaisesRegex(ValueError, "unused"):
            prepare.pack(self.folder, self.dest)
        self.assertEqual(self.dest.read_bytes(), b"older")
        self.dest.unlink()
        with patch("prepare.os.link", side_effect=OSError("interrupted")):
            with self.assertRaises(OSError):
                prepare.pack(self.folder, self.dest)
        self.assertFalse(self.dest.exists())
        self.assertFalse(list(self.folder.glob(".stemfusion-*")))
        with self.assertRaisesRegex(ValueError, "shorter"):
            prepare.write_bundle(self.dest, "user", 48000, 4, lambda name: [np.zeros((3, 2))])
        self.assertFalse(self.dest.exists())

    def test_reject_missing_and_corrupt_checkpoints(self):
        name = "encoder-abcd1234.pt"
        with self.assertRaisesRegex(ValueError, "Missing"):
            prepare.verify_weights(self.folder, [name])
        (self.folder / name).write_bytes(b"wrong checkpoint")
        with self.assertRaisesRegex(ValueError, "checksum"):
            prepare.verify_weights(self.folder, [name])

    @unittest.skipUnless(os.environ.get("STEMFUSION_TEST_MODEL") == "1", "needs PyTorch and Stem Fission")
    def test_offline_upstream_with_synthetic_weights(self):
        # Exercise the actual model loader, encoder, separator, resampling and exporter.
        # Tiny untrained checkpoints exercise plumbing only, never model quality.
        import torch
        from stem_fission import MODELS
        from stem_fission.encoder import AudioEncoder, EncoderConfig
        from stem_fission.separator import Separator, SeparatorConfig

        def checkpoint(name, module):
            path = self.folder / (name + ".pt")
            torch.save(module.state_dict(), path)
            digest = hashlib.sha256(path.read_bytes()).hexdigest()[:8]
            final = f"{name}-{digest}.pt"
            path.rename(self.folder / final)
            return final

        torch.manual_seed(27)
        encoder = EncoderConfig(dim=128, depth=1, heads=2)
        separator = SeparatorConfig(stems=4, dim=16, heads=2, bands=6, spectral_dim=8,
                                    spectral_heads=2, feature_layers=2, strides=(1, 2, 1))
        name = "v1-Small"
        spec = replace(MODELS[name], encoder=encoder, separator=separator,
                       encoder_weights=checkpoint("encoder", AudioEncoder(encoder)),
                       separator_weights={("drums", "bass", "other", "vocals"):
                                          checkpoint("separator", Separator(separator))})
        rng = np.random.default_rng(27)
        noise = rng.integers(-8192, 8192, size=(24000, 2), dtype="<i2")
        wav(self.source, noise.tobytes(), rate=48000)
        with patch.dict(MODELS, {name: spec}), patch("torch.hub.download_url_to_file", side_effect=AssertionError):
            prepare.separate(self.source, self.dest, self.folder, name, "medium", "cpu")
        with ZipFile(self.dest) as z:
            self.assertIsNone(z.testzip())
            manifest = json.loads(z.read("manifest.json"))
            self.assertEqual((manifest["model"], manifest["sample_rate"], manifest["frames"]), (name, 48000, 24000))
            data = [z.read(stem + ".pcm") for stem in prepare.STEMS]
            self.assertTrue(all(len(chunk) == 24000 * 4 and any(chunk) for chunk in data))
            self.assertEqual(len(set(data)), 4)


if __name__ == "__main__":
    unittest.main()
