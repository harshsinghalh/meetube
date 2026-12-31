#!/usr/bin/env python3
"""Run the production Java provider and a test-only client in the isolated stack."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile

from smoke import run

JVM_IMAGE = 'debian:bookworm-slim@sha256:8fc23199a66929a35c183c2592c022cd5a99f07fd512fc0e1b9cee4b7329fe2c'


def client_test(runtime, client):
    runtime = runtime.resolve()
    client = client.resolve()
    if not (runtime / 'bin' / 'java').is_file() or not (runtime / 'release').is_file():
        raise ValueError('Supply a dedicated Java 21 runtime directory')
    if not list(client.glob('*.jar')) or any(
            file.is_symlink() or not file.is_file() or file.suffix != '.jar' for file in client.iterdir()):
        raise ValueError('The client directory must contain only the test jars')

    def verify(network, path, digest):
        engine = os.getenv('DOCKER', 'docker')
        internal = subprocess.check_output([engine, 'network', 'inspect', '--format',
                                            '{{.Internal}}', network], text=True).strip()
        if internal != 'true':
            raise RuntimeError('Test network must be isolated')
        command = [engine, 'run', '--network', network, '--rm', '--pull=never',
                   '--user', f'{os.getuid()}:{os.getgid()}', '--read-only', '--cap-drop=ALL',
                   '--security-opt=no-new-privileges', '--tmpfs', '/tmp:rw,noexec,nosuid,nodev,size=128m',
                   '--log-driver=none', '-e', 'EXPECTED_SHA256=' + digest]
        for name in ('HTTP_PROXY','HTTPS_PROXY','NO_PROXY','FTP_PROXY','ALL_PROXY'):
            command.extend(['-e',name+'=','-e',name.lower()+'='])
        for source, dest in [(runtime, '/jdk'), (client, '/client'),
                             (path / 'fullchain.pem', '/run/secrets/tls_chain'),
                             (path / 'keys.json', '/run/secrets/client_keys')]:
            command.extend(['--mount', f'type=bind,src={source},dst={dest},readonly'])
        command.extend([JVM_IMAGE, '/jdk/bin/java', '-Xmx128m', '-Djava.io.tmpdir=/tmp', '-cp',
                        '/client/*', 'com.newtube.mobile.meesave.Fixture', 'https://edge.test:8443/'])
        result = subprocess.run(command, capture_output=True, timeout=480)
        key = next(iter(json.loads((path / 'keys.json').read_text())))
        text = result.stdout.decode(errors='replace')
        if any(value in text.lower() for value in (key, 'api-key', 'sig=', '?id=')):
            raise RuntimeError('Sensitive output detected')
        if result.returncode:
            # Report only Java class names and test stages on failure.
            import re
            names = re.findall(rb'[a-zA-Z0-9_.]+(?:Exception|Error)\b', result.stderr)
            print('JVM failure categories', [name.decode() for name in names[:5]])
            stage = re.search(rb'MeeSave fixture failed at ([a-z0-9 ]{1,50}) \(', result.stderr)
            if stage:
                print('Test stage', stage[1].decode())
            raise RuntimeError('Android provider fixture failed')
        print(text, end='')

    return verify


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('runtime', type=Path)
    parser.add_argument('client', type=Path)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix='aurora-core-') as temp:
        run(Path(temp), native_test=client_test(args.runtime, args.client))
