"""Analyze both local source clips without exporting frames or decoding audio.

Usage: python3 analyze_reference.py <autumn.mp4> <ocean.mp4> <report-directory>
Requires ffmpeg, ffprobe and numpy. The region definitions assume the supplied framing.
"""
import csv
from pathlib import Path
import subprocess
import sys

import numpy as np


def analyze(source, output, subject):
    raw = subprocess.check_output([
        "ffprobe", "-loglevel", "error", "-select_streams", "v:0",
        "-show_entries", "frame=best_effort_timestamp_time", "-of", "csv=p=0", str(source)
    ], text=True).splitlines()
    stamps = [float(t.strip(",")) for t in raw if t.strip(",")]
    command = ["ffmpeg", "-v", "error", "-threads", "2", "-i", str(source), "-an", "-vsync", "0",
               "-vf", "scale=180:390:flags=area", "-pix_fmt", "rgb24", "-f", "rawvideo", "pipe:1"]
    samples = []
    with subprocess.Popen(command, stdout=subprocess.PIPE) as proc:
        for i, stamp in enumerate(stamps):
            frame = np.frombuffer(proc.stdout.read(390 * 180 * 3), np.uint8).reshape(390, 180, 3).astype(np.int16)
            if i == 0:
                first = prior = frame
            diff = np.abs(frame - prior)
            samples.append([stamp, diff[subject].mean(), diff[30:172, :33].mean(), diff[214:231].mean(),
                            diff[278:328, 65:115].mean(), *frame[286:385, :16].mean(axis=(0, 1)),
                            np.abs(frame[30:215] - first[30:215]).mean()])
            prior = frame
        if proc.stdout.read() or proc.wait() or not samples:
            raise RuntimeError("Frame count or decoder error")
    with output.open("w", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(["seconds", "subject_mad", "environment_mad", "title_mad", "transport_mad",
                         "red", "green", "blue", "art_delta_from_first"])
        writer.writerows(np.round(samples, 3))
    print(output.name, len(samples), "frames", np.mean(samples, axis=0).round(3))


if __name__ == "__main__":
    autumn, ocean, directory = map(Path, sys.argv[1:])
    directory.mkdir(exist_ok=True, parents=True)
    analyze(autumn, directory / "4484.csv", (slice(99, 135), slice(51, 105)))
    analyze(ocean, directory / "4474.csv", (slice(104, 132), slice(86, 95)))
