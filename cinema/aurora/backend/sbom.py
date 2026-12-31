#!/usr/bin/env python3
"""CycloneDX component inventory of the two pinned backend images, offline."""
import json
import os
from pathlib import Path
import re
import subprocess
from urllib.parse import quote

HERE = Path(__file__).resolve().parent
DOCKER = os.getenv('DOCKER', 'docker')
images = re.findall(r'^    image: (\S+@sha256:[\da-f]{64})$', (HERE / 'compose.yaml').read_text(), re.M)
if len(images) != 2:
    raise ValueError('Inspect changed compose file')
components = []


def inventory(image, executable, script):
    return subprocess.check_output([DOCKER, 'run', '--rm', '--network=none', '--pull=never',
                                    '--read-only', '--cap-drop=ALL', '--security-opt=no-new-privileges',
                                    '--entrypoint', executable, image,
                                    '-e' if executable == 'node' else '-c', script], text=True, timeout=120)


def package(image, kind, name, version, license_name, purl=None):
    item = dict(type=kind, name=name, version=version,
                properties=[{'name': 'aurora:container', 'value': image}])
    if purl:
        item['purl'] = purl
    if license_name:
        item['licenses'] = [{'license': {'name': str(license_name)}}]
    components.append(item)


for image in images:
    name, digest = image.split('@sha256:')
    repo, version = name.rsplit(':', 1)
    arch = subprocess.check_output([DOCKER, 'image', 'inspect', '--format={{.Architecture}}',
                                    image], text=True).strip()
    components.append(dict(type='container', name=repo, version=version, hashes=[
        {'alg': 'SHA-256', 'content': digest}], properties=[{'name':'aurora:arch','value':arch}]))
    packages = inventory(image, 'sh', 'cat /lib/apk/db/installed')
    for section in packages.split('\n\n'):
        apk = dict(line.split(':', 1) for line in section.splitlines() if line[:2] in ['P:', 'V:', 'L:', 'A:'])
        if 'P' in apk:
            purl = f'pkg:apk/alpine/{apk["P"]}@{apk["V"]}?arch={apk["A"]}'
            package(image, 'library', apk['P'], apk['V'], apk.get('L'), purl)
    if repo != 'ghcr.io/imputnet/cobalt':
        continue
    manifest = json.loads(inventory(image, 'node', r"""
        const fs = require('node:fs');
        const cp = require('node:child_process');
        const path = require('node:path');
        const found = new Map();
        // Traverse package roots, including scoped packages and pnpm external links.
        const visited = new Set();
        function scan(dir) {
            if (!fs.existsSync(dir)) return;
            const real = fs.realpathSync(dir);
            if (visited.has(real)) return;
            visited.add(real);
            for (const name of fs.readdirSync(dir)) {
                if (name.startsWith('.')) continue;
                const root = path.join(dir, name);
                if (name.startsWith('@')) scan(root);
                else if (fs.existsSync(path.join(root,'package.json'))) {
                    const pkg = JSON.parse(fs.readFileSync(path.join(root,'package.json')));
                    if (pkg.name && pkg.version) found.set(pkg.name+'@'+pkg.version,
                        [pkg.name, pkg.version, pkg.license ?? '']);
                    scan(path.join(root, 'node_modules'));
                }
            }
        }
        scan('node_modules');
        for (const d of fs.readdirSync('node_modules/.pnpm')) scan('node_modules/.pnpm/'+d+'/node_modules');
        const build = cp.execFileSync(require('ffmpeg-static'), ['-version'],{encoding:'utf8'});
        console.log(JSON.stringify({libs:[...found.values()].sort(),node:process.versions.node,
            ffmpeg:build.split(' ')[2],gpl:build.includes('--enable-gpl')}));
    """))
    package(image, 'application', 'node', manifest['node'], 'MIT')
    package(image, 'application', 'ffmpeg', manifest['ffmpeg'],
            'GPL-enabled build · review bundled libraries' if manifest['gpl'] else 'Review bundled libraries')
    package(image, 'application', '@imput/cobalt-api', version, 'AGPL-3.0')
    for name, version, license_name in manifest['libs']:
        package(image, 'library', name, version, license_name, f'pkg:npm/{quote(name)}@{quote(version)}')

print(json.dumps(dict(bomFormat='CycloneDX', specVersion='1.5', version=1, components=components),
                 ensure_ascii=False, separators=(',', ':')))
