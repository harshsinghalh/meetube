#!/usr/bin/env python3
"""Triage OSV records from advisories.py. Unknown ranges block review."""
import json
import re
import sys
from collections import Counter


def numeric(raw):
    # Only numeric releases, explicit RC suffixes and Guava's -android family.
    match = re.fullmatch(r'([0-9]+(?:\.[0-9]+)*)(?:-android|-[Rr][Cc]-?([0-9]+))?', raw)
    if match is None:
        raise ValueError(raw)
    parts = [int(n) for n in match.group(1).split('.')]
    while parts and parts[-1] == 0:
        parts.pop()
    return tuple(parts), ((0, int(match.group(2))) if match.group(2) else (1, 0))


def assess(item):
    if item['exact']:
        return 'match'
    if not item['ranges']:
        return 'manual'
    try:
        current = numeric(item['version'])
        for span in item['ranges']:
            if span['type'] not in ('ECOSYSTEM', 'SEMVER'):
                return 'manual'
            lower = None
            for event in span['events']:
                if len(event) != 1:
                    return 'manual'
                kind, value = next(iter(event.items()))
                bound = numeric(value)
                if bound == current and value.endswith('-android') != item['version'].endswith('-android'):
                    return 'manual'
                if kind == 'introduced' and lower is None:
                    lower = bound
                elif kind in ('fixed', 'last_affected') and lower is not None:
                    if lower <= current and (current < bound or (current == bound and kind == 'last_affected')):
                        return 'match'
                    lower = None
                else:
                    return 'manual'
            if lower is not None and lower <= current:
                return 'match'
    except ValueError:
        return 'manual'
    return 'outside'


if __name__ == '__main__':
    counts = Counter()
    for line in sys.stdin:
        item = json.loads(line)
        status = assess(item)
        counts[status] += 1
        if status != 'outside':
            print(status, item['ecosystem'], item['name'], item['version'], item['severity'], item['advisory'])
    print('Reviewed affected-package records', sum(counts.values()), dict(counts))
    if counts['manual'] or counts['match'] or not counts:
        sys.exit(1)
