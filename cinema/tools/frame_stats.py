#!/usr/bin/env python3
"""Summarize Android HWUI frame timings from adb shell dumpsys gfxinfo PACKAGE framestats."""

import argparse
import csv
import json
import math
import sys
from collections import defaultdict

MAX_TIME = 2**63 - 1


def frames(lines):
    """Android 10+ adds columns over time. Use names and skip partial or flagged samples."""
    window, columns = "activity", None
    samples = defaultdict(dict)
    for line in lines:
        line = line.strip()
        if line.startswith("Window:"):
            window = line.split(":", 1)[1].strip()
            columns = None
        elif line == "---PROFILEDATA---":
            columns = None
        elif line.startswith("Flags,"):
            columns = next(csv.reader([line]))
        elif columns and line[:1].isdigit():
            row = dict(zip(columns, next(csv.reader([line]))))
            try:
                if int(row["Flags"]) != 0:
                    continue
                start = int(row["IntendedVsync"])
                end = int(row["FrameCompleted"])
                if not (0 < start < end < MAX_TIME):
                    continue
            except (KeyError, ValueError):
                continue
            # Consecutive snapshots can contain the same sample in the ring buffer.
            samples[window][start] = end - start
    return samples


def describe(samples, hz):
    durations = sorted(samples.values())
    def percentile(p):
        return round(durations[math.ceil(p * len(durations)) - 1] / 1e6, 3)
    return {
        "samples": len(durations),
        "p50_ms": percentile(.50),
        "p90_ms": percentile(.90),
        "p95_ms": percentile(.95),
        "p99_ms": percentile(.99),
        "max_ms": percentile(1),
        "over_budget": {str(rate): sum(n * rate > 1_000_000_000 for n in durations) for rate in hz}
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--hz", nargs="+", type=int, default=[60, 90, 120],
                        help="Hypothetical refresh budgets in Hz. These are not measured display rates.")
    args = parser.parse_args()
    if any(rate < 1 or rate > 1000 for rate in args.hz):
        parser.error("Supply a refresh budget between 1 and 1000 Hz")
    samples = frames(sys.stdin)
    if not samples:
        parser.error("No completed frames. Capture while the app is still running.")
    print(json.dumps({w: describe(values, args.hz) for w, values in samples.items()}, indent=2))


if __name__ == "__main__":
    main()
