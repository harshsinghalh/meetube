#!/usr/bin/env python3
"""Summarize a JoiProbe glass result. Device timings exclude screenshot collection.

Run against a disposable Android emulator with the signed APK and probe installed:
adb shell am instrument -w -r -e stage glass io.github.harshsinghalh.meetube.lighting.joitest/check.JoiProbe > result
python3 cinema/tools/joi-check/frames.py result --csv frames.csv
"""
import argparse
import csv
from math import ceil
from pathlib import Path
from statistics import median
import re

TARGET_NS = 1_000_000_000 / 120


def parse(source):
    rate = re.search(r"\bhz=([0-9.]+)", source)
    raw = re.search(r"\bframes=([\d|,\-\r\n]+)", source)
    if not rate or not raw or "outcome=PASS" not in source:
        raise ValueError("probe did not finish or output was truncated")
    rows = []
    for frame in raw[1].strip().strip("|").split("|"):
        phase, intended, total, lost = map(int, frame.split(","))
        if phase not in (0, 1) or lost < 0 or intended <= 0 or total <= 0:
            raise ValueError("invalid Android FrameMetrics sample")
        rows.append((phase, intended, total, lost))
    return float(rate[1]), rows


def summary(rows, phase):
    selected = sorted((stamp, duration, lost) for p, stamp, duration, lost in rows if p == phase)
    if len(selected) < 2:
        raise ValueError("insufficient frames")
    ns = sorted(duration for _, duration, _ in selected)
    misses = sum(value > TARGET_NS for value in ns)
    lost = sum(lost for _, _, lost in selected)
    ms = [round(x / 1_000_000, 3) for x in (median(ns), ns[ceil(len(ns)*.95)-1], ns[-1])]
    print(f"{len(ns)} frames, {lost} callbacks lost, p50/p95/max {ms} ms, "
          f"{misses}/{len(ns)} above 8.33 ms ({100*misses/len(ns):.1f}%)")
    # Only the drag is a continuous workload. The control test includes deliberate waits.
    if phase == 1:
        elapsed = (selected[-1][0]-selected[0][0]) / 1e9
        if elapsed <= 0:
            raise ValueError("missing vsync interval")
        print(f"Drag window {elapsed:.3f} s, {(len(ns)-1)/elapsed:.2f} observed frame intervals/s")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("result", type=Path)
    parser.add_argument("--csv", type=Path)
    args = parser.parse_args()
    hz, data = parse(args.result.read_text())
    print(f"Android reports {hz:g} Hz. FrameMetrics measures window work, not physical presentation.")
    for index, label in enumerate(["Controls", "Drag"]):
        print(label, end="  ")
        summary(data, index)
    if args.csv:
        with args.csv.open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(["phase", "intended_vsync_ns", "total_ns", "dropped_callbacks"])
            for group, timestamp, total, lost in data:
                writer.writerow([("controls", "drag")[group], timestamp, total, lost])
