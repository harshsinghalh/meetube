#!/usr/bin/env python3
"""Provision one scoped Cobalt client without emitting the key or touching existing keys."""
import argparse
import json
import os
from pathlib import Path
import stat
import uuid

HERE = Path(__file__).resolve().parent
SERVICES = json.loads((HERE / 'registry.json').read_text())['services']


def provision(directory, allowed):
    if directory.resolve().is_relative_to(HERE.parents[2]):
        raise ValueError('Keep the key directory outside this repository')
    if not allowed or set(allowed) - SERVICES.keys() or len(set(allowed)) == len(SERVICES):
        raise ValueError('Choose a nonempty proper subset of services')
    directory.mkdir(mode=0o700, exist_ok=True)
    attrs = directory.lstat()
    if not stat.S_ISDIR(attrs.st_mode) or attrs.st_uid != os.getuid() or attrs.st_mode & 0o077:
        raise PermissionError('Use an owner-only directory')
    key = str(uuid.uuid4())
    content = {key: dict(limit=10, allowedServices=sorted(set(allowed)))}
    with (directory / 'keys.json').open('x') as output:
        json.dump(content, output)
        # Compose local file secrets preserve host mode. The containing directory
        # denies all traversal except the owner, while UID 1000 can read its mount.
        os.fchmod(output.fileno(), 0o444)
    return ','.join(sorted(SERVICES.keys() - set(allowed)))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    parser.add_argument('allowed', nargs='+', choices=sorted(SERVICES))
    args = parser.parse_args()
    print(provision(args.directory, args.allowed))
