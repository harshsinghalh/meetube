#!/usr/bin/env python3
"""Offline Cobalt TLS integration test. Pull the two pinned images before running."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import secrets
import subprocess
import tempfile

from keys import HERE, provision


def create_lab(path, hostname):
    for name, cert, key in [(hostname, 'fullchain.pem', 'privkey.pem'),
                            ('api.streamable.com', 'fixture.pem', 'fixture.key')]:
        subprocess.run(['openssl', 'req', '-x509', '-newkey', 'rsa:2048', '-nodes',
                        # The isolated 24-hour test includes startup, fault injection and cleanup.
                        '-days', '2', '-subj', f'/CN={name}', '-addext',
                        f'subjectAltName=DNS:{name}', '-keyout', key, '-out', cert],
                       stderr=subprocess.DEVNULL, cwd=path, check=True)
    subprocess.run(['ffmpeg', '-v', 'error', '-f', 'lavfi', '-i', 'testsrc2=s=160x90:r=12',
                    '-f', 'lavfi', '-i', 'anullsrc=r=44100:cl=stereo', '-t', '1',
                    '-c:v', 'libx264', '-threads', '1', '-c:a', 'aac', '-movflags',
                    '+faststart', 'sample.mp4'], cwd=path, check=True)
    for file in path.iterdir():
        file.chmod(0o444)
    return hashlib.sha256((path / 'sample.mp4').read_bytes()).hexdigest()


def run(path, count=1, native_test=None):
    disabled = provision(path, ['streamable'])
    hostname = 'edge.test' if native_test else 'edge'
    digest = create_lab(path, hostname)
    env = dict(os.environ, AURORA_PUBLIC_URL=f'https://{hostname}:8443/', AURORA_SECRET_DIR=str(path),
               AURORA_DISABLED_SERVICES=disabled, COMPOSE_DISABLE_ENV_FILE='1')
    command = [env.get('DOCKER', 'docker'), 'compose', '-p', 'aurora-' + secrets.token_hex(6),
               '-f', 'compose.yaml', '-f', 'tests/compose.fixture.yaml']

    def compose(*args, timeout=480, **kwargs):
        return subprocess.run(command + list(args), check=True, env=env, cwd=HERE,
                              timeout=timeout, capture_output=True, **kwargs).stdout

    config = json.loads(compose('config', '--format', 'json'))
    if list(config['networks']) != ['private'] or not config['networks']['private']['internal']:
        raise RuntimeError('Refusing a non-isolated test network')
    for service in config['services'].values():
        if list(service['networks']) != ['private'] or service.get('ports') or '@sha256:' not in service['image']:
            raise RuntimeError('Fixture must be offline and pinned')
    try:
        compose('up', '-d', '--pull', 'never', '--wait', '--wait-timeout', '120')
        if native_test:
            native_test(config['networks']['private']['name'], path, digest)
        else:
            result = compose('exec', '-T', '-e', 'NODE_EXTRA_CA_CERTS=/run/secrets/tls_chain',
                             '-e', 'EXPECTED_SHA256=' + digest, 'api', 'node', '--input-type=module', '-',
                             input=(HERE / 'tests/client.mjs').read_bytes())
            print(result.decode(), end='')
            # Restart clears the in-memory rate limiter and signed tunnels. Re-resolve from source.
            compose('restart', 'api')
            compose('up', '-d', '--pull', 'never', '--wait', '--wait-timeout', '120')
            recovery = compose('exec', '-T', '-e', 'NODE_EXTRA_CA_CERTS=/run/secrets/tls_chain',
                               '-e', 'EXPECTED_SHA256=' + digest, '-e', 'COUNT=' + str(count),
                               'api', 'node', '--input-type=module', '-', timeout=90 + count * 8,
                               input=(HERE / 'tests/recover.mjs').read_bytes())
            print(recovery.decode(), end='')
        logs = compose('logs', '--no-log-prefix', 'edge')
        events = [json.loads(line) for line in logs.splitlines() if line.startswith(b'{')]
        if len(events) < (3 if native_test else 5) or any(set(e) != {'route', 'status', 'bytes', 'seconds'} for e in events):
            raise RuntimeError('Missing or unexpected proxy metrics')
        key = next(iter(json.loads((path / 'keys.json').read_text())))
        if any(token in logs.lower() for token in (key.encode(), b'api-key', b'streamable', b'sig=', b'?id=')):
            raise RuntimeError('Sensitive fields in proxy logs')
        print(len(events), 'redacted edge events')
    except subprocess.CalledProcessError as error:
        # Never dump raw transport/application logs on test failure.
        for line in error.stderr.decode(errors='replace').splitlines():
            if line.startswith('Failure during '):
                print(line)
        print(compose('ps', '--all', '--format', '{{.Service}} {{.Status}}').decode())
        raise
    finally:
        compose('down', '--timeout', '5')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--count', type=int, default=1, help='post-restart transfers at eight second intervals')
    count = parser.parse_args().count
    if not 1 <= count <= 10800:
        parser.error('Use 1 through 10800 transfers')
    with tempfile.TemporaryDirectory(prefix='aurora-smoke-') as temp:
        run(Path(temp), count)
