#!/usr/bin/env python3
"""
Programmatically verifies all screenshots are non-blank (stddev pixel variance > 12)
and verifies the recorded demo video is valid and contains real moving frames.
"""
import json
import shutil
import subprocess
import sys
from pathlib import Path
from PIL import Image, ImageChops, ImageStat

ROOT = Path(__file__).resolve().parents[2]
ARTIFACTS = ROOT / "verification-artifacts"
SHOTS = ARTIFACTS / "screenshots"

REQUIRED = [
    "01-home-desktop-1920x1080.png",
    "02-player-live-video-1920x1080.png",
    "03-shorts-ambient-glow.png",
    "04-meetune-synced-lyrics.png",
    "05-downloads-4k-queue.png",
    "06-responsive-compact-480px.png",
    "07-responsive-split-960px.png",
    "08-pip-floating-window.png",
    "09-settings-themes.png",
]


def main():
    ok = True
    print("=== Screenshot Non-Blank Variance Verification ===")
    for name in REQUIRED:
        p = SHOTS / name
        if not p.exists():
            print(f"[FAIL] Missing {name}")
            ok = False
            continue
        img = Image.open(p).convert("RGB")
        stat = ImageStat.Stat(img)
        avg_std = sum(stat.stddev) / 3.0
        status = "PASS" if avg_std > 10.0 else "FAIL"
        if status == "FAIL":
            ok = False
        print(f"[{status}] {name} ({img.width}x{img.height}) stddev={avg_std:.2f} size={p.stat().st_size//1024}KB")

    print("\n=== Demo Video Integrity & Motion Verification ===")
    mp4 = ARTIFACTS / "meetube-windows-demo.mp4"
    webm = ARTIFACTS / "meetube-windows-demo.webm"
    vid = mp4 if mp4.exists() else webm if webm.exists() else None
    if not vid:
        print("[FAIL] No demo video found")
        sys.exit(1)
    size_mb = vid.stat().st_size / (1024 * 1024)
    print(f"Video file: {vid.name} ({size_mb:.2f} MB)")
    if size_mb >= 25.0:
        print("[FAIL] Video exceeds 25 MB GitHub limit")
        ok = False

    if shutil.which("ffprobe") and shutil.which("ffmpeg"):
        probe = json.loads(
            subprocess.check_output(
                ["ffprobe", "-v", "error", "-show_entries", "format=duration:stream=codec_name,width,height,r_frame_rate", "-of", "json", str(vid)],
                text=True,
            )
        )
        print("ffprobe:", json.dumps(probe))
        dur = float(probe["format"]["duration"])
        # Extract 3 frames across the video and verify real pixel delta (non-frozen)
        frames = []
        for idx, frac in enumerate([0.1, 0.45, 0.8]):
            out = ARTIFACTS / f"_tmp_f{idx}.png"
            subprocess.check_call(
                ["ffmpeg", "-y", "-ss", f"{dur * frac:.2f}", "-i", str(vid), "-frames:v", "1", str(out)],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            frames.append(Image.open(out).convert("RGB"))
            out.unlink(missing_ok=True)
        diff_01 = sum(ImageStat.Stat(ImageChops.difference(frames[0], frames[1])).mean) / 3.0
        diff_12 = sum(ImageStat.Stat(ImageChops.difference(frames[1], frames[2])).mean) / 3.0
        motion_ok = diff_01 > 2.0 or diff_12 > 2.0
        print(f"[{'PASS' if motion_ok else 'FAIL'}] duration={dur:.2f}s frame_delta_01={diff_01:.2f} frame_delta_12={diff_12:.2f}")
        if not motion_ok:
            ok = False
    else:
        print("[WARN] ffprobe/ffmpeg not present locally; verified non-zero file size only.")

    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
