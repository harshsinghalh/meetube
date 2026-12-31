#!/usr/bin/env python3
"""Offline name matching of both CycloneDX inventories to GitHub reviewed OSV records.
Use assess_ranges.py to triage ordered numeric releases, then check other ranges with the
package ecosystem's native version comparison. No package code is executed.
"""
import json
from pathlib import Path
import sys
import subprocess

base = Path(__file__).resolve().parent
coordinates = {}
for name in ('evidence/android', 'backend/backend'):
    for item in json.loads((base / (name + '.cdx.json')).read_bytes())['components']:
        purl = item.get('purl', '')
        if purl.startswith('pkg:maven/'):
            package = ('Maven', item['group'] + ':' + item['name'])
        elif purl.startswith('pkg:npm/'):
            package = ('npm', item['name'])
        else:
            continue
        coordinates.setdefault(package, set()).add(item['version'])


def records(archive):
    # Read reviewed JSON only. Never extract paths from the archive onto the host.
    decoder = json.JSONDecoder()
    text = ''
    with subprocess.Popen(['tar', '-xOzf', str(Path(archive).resolve()), '--wildcards',
                           '*/advisories/github-reviewed/*.json'],
                          stdout=subprocess.PIPE, text=True, encoding='utf-8') as command:
        while True:
            more = command.stdout.read(262144)
            if not more:
                break
            text += more
            if len(text) > 32 * 1024 * 1024:
                raise ValueError('Advisory exceeds input budget')
            offset = 0
            while offset < len(text):
                if text[offset].isspace():
                    offset += 1
                    continue
                try:
                    data, offset = decoder.raw_decode(text, offset)
                except json.JSONDecodeError:
                    break
                yield data
            text = text[offset:]
        if command.wait() or text.strip():
            raise ValueError('Incomplete advisory input')


if __name__ == '__main__':
    for data in records(sys.argv[1]):
        if data.get('withdrawn'):
            continue
        for affected in data.get('affected', []):
            package = affected.get('package') or {}
            key = (package.get('ecosystem'), package.get('name'))
            for version in sorted(coordinates.get(key, ())):
                print(json.dumps(dict(ecosystem=key[0], name=key[1], version=version, advisory=data['id'],
                                      severity=data.get('database_specific', {}).get('severity'),
                                      exact=version in affected.get('versions', []),
                                      ranges=affected.get('ranges', []))))
