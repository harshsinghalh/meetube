#!/usr/bin/env python3
"""Fail closed before online deployment. Network authorization still needs manual review."""
import json
import os
from pathlib import Path
import re
import stat
import subprocess
import uuid
from urllib.parse import urlsplit

from keys import HERE, SERVICES


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def limits(info):
    require(info.get('CgroupDriver') not in (None, 'none') and
            all(info.get(k) is True for k in ['MemoryLimit', 'PidsLimit', 'CPUCfsQuota', 'SwapLimit']),
            'Docker must enforce cgroup memory, swap, CPU quota and PID limits')


def origin(url):
    fields = urlsplit(url)
    host = fields.hostname or ''
    require(fields.scheme == 'https' and fields.path == '/' and fields.username is None and
            not fields.query and not fields.fragment and re.fullmatch(
                r'(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}', host) and
            not host.endswith(('.invalid', '.example', '.test', '.internal', '.localhost', '.local',
                               '.cobalt.tools')) and host != 'cobalt.tools',
            'Supply a dedicated public HTTPS DNS origin ending in /')
    require(url == 'https://' + host + (f':{fields.port}' if fields.port else '') + '/',
            'Use the exact canonical public origin')
    return host


def check_files(directory, disabled):
    directory = Path(directory)
    require(not directory.resolve().is_relative_to(HERE.parents[2]), 'Keep secrets outside Git')
    attrs = directory.lstat()
    require(stat.S_ISDIR(attrs.st_mode) and attrs.st_uid == os.getuid() and
            not attrs.st_mode & 0o077, 'Use an owner-only private directory')
    for name in ('keys.json', 'privkey.pem', 'fullchain.pem'):
        info = (directory / name).lstat()
        require(stat.S_ISREG(info.st_mode) and info.st_nlink == 1 and info.st_uid == os.getuid() and
                not info.st_mode & 0o022 and 0 < info.st_size < 1024 * 1024, 'Invalid secret file')
    blocked = set(disabled.split(','))
    allowed = SERVICES.keys() - blocked
    require(blocked <= SERVICES.keys() and allowed, 'Check disabled service IDs')
    data = json.loads((directory / 'keys.json').read_text())
    require(isinstance(data, dict) and data, 'Provide one or more scoped keys')
    for key, item in data.items():
        # Do not include credential text in exception strings or output.
        require(str(uuid.UUID(key)) == key and uuid.UUID(key).version == 4 and
                isinstance(item, dict) and set(item) == {'limit', 'allowedServices'} and
                type(item['limit']) is int and 0 < item['limit'] <= 10 and
                type(item['allowedServices']) is list and item['allowedServices'] and
                set(item['allowedServices']) <= allowed, 'Invalid API key or scope')


def main():
    engine = os.getenv('DOCKER', 'docker')
    info = subprocess.check_output([engine, 'info', '--format',
                                    '{{.CgroupDriver}} {{.MemoryLimit}} {{.PidsLimit}} {{.CPUCfsQuota}} {{.SwapLimit}}'],
                                   text=True).split()
    labels = ['MemoryLimit', 'PidsLimit', 'CPUCfsQuota', 'SwapLimit']
    limits(dict(CgroupDriver=info[0], **dict(zip(labels, (entry == 'true' for entry in info[1:])))))
    host = origin(os.environ['AURORA_PUBLIC_URL'])
    directory = Path(os.environ['AURORA_SECRET_DIR'])
    check_files(directory, os.environ['AURORA_DISABLED_SERVICES'])
    subprocess.run(['openssl', 'x509', '-in', str(directory / 'fullchain.pem'),
                    '-noout', '-checkend', '86400'], stdout=subprocess.DEVNULL, check=True)
    name = subprocess.check_output(['openssl', 'x509', '-in', str(directory / 'fullchain.pem'),
                                    '-noout', '-checkhost', host], text=True)
    require('does match certificate' in name, 'Incorrect certificate hostname')
    network = os.environ['AURORA_FILTERED_NETWORK']
    require(network not in ('host', 'bridge', 'none') and re.fullmatch(r'[a-zA-Z0-9][a-zA-Z0-9_.-]+', network),
            'Provide an isolated filtered network')
    subprocess.run([engine, 'network', 'inspect', network], stdout=subprocess.DEVNULL, check=True)
    print('Configuration checks passed. Verify certificate trust, egress rules and provider rights separately.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, KeyError, IndexError, TypeError, ValueError, subprocess.CalledProcessError):
        raise SystemExit('Preflight failed. Check Docker limits, origin, TLS files, scoped keys and egress network.')
