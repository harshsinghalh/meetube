#!/usr/bin/env python3
"""Recompute the published host draw timings. No display presentation timestamps are available."""
import csv
from math import ceil
from pathlib import Path
from statistics import median


def summarize(trace):
    with trace.open(newline="") as data:
        records = csv.DictReader(data)
        values = []
        paced = []
        for i, row in enumerate(records):
            if int(row["sample"]) != i or int(row["host_draw_ns"]) <= 0:
                raise ValueError(f"Invalid sample {i} in {trace.name}")
            values.append(int(row["host_draw_ns"]))
            if "scheduled_offset_ns" in row:
                target = int(row["scheduled_offset_ns"])
                start = int(row["start_offset_ns"])
                if start < target or (paced and target <= paced[-1][0]):
                    raise ValueError(f"Bad wall clock at {i} in {trace.name}")
                paced.append((target, start+values[-1]))
    if not values:
        raise ValueError(f"No samples in {trace.name}")
    values.sort()
    total = len(values)
    late = sum(ns * 120 > 1_000_000_000 for ns in values)
    quantiles = [median(values), values[ceil(total*.95)-1], values[ceil(total*.99)-1], values[-1]]
    times = " | ".join(f"{ns/1e6:.3f}" for ns in quantiles)
    wall = "—"
    if paced:
        late_events = sum((end-target)*120 > 1_000_000_000 for target, end in paced)
        wall = f"{late_events:,} in {paced[-1][1]/1e9:.2f} s"
    return f"| [{trace.stem}](traces/{trace.name}) | {total:,} | {times} | {late:,} ({100*late/total:.2f}%) | {wall} |"


if __name__ == "__main__":
    print("| Host draw trace | Samples | Median ms | p95 ms | p99 ms | Max ms | Over 8.33 ms | Late including wakeup |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|")
    for path in sorted(Path(__file__).with_name("traces").glob("*.csv")):
        print(summarize(path))
