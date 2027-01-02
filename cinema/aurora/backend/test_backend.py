"""Offline tests. Requires Python 3.10+, javac and java."""
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import uuid

from keys import HERE, SERVICES, provision
import registry
import watch_lab
from preflight import limits, origin, check_files


class BackendTest(unittest.TestCase):
    def test_lab_scope(self):
        project = 'aurora-000000000000'
        roles = ['api', 'edge', 'fixture']
        info = '\n'.join(f'{role} {n} 0 {project}_private true' for n, role in enumerate(roles, 42))
        with patch.object(watch_lab.subprocess, 'check_output', return_value=info):
            self.assertEqual(watch_lab.inspect(project)['api'], (42, 0))
        for bad in [info.replace('private', 'public'), info.replace('true', 'false'),
                    info.replace('edge', 'invalid'), info.replace('42', '0')]:
            with patch.object(watch_lab.subprocess, 'check_output', return_value=bad):
                with self.assertRaises(RuntimeError):
                    watch_lab.inspect(project)

    def test_lab_tree_excludes_unrelated_processes(self):
        counters = {1: (8000, 9000), 2: (20, 2), 3: (40, 1), 4: (7, 6), 5: (44, 500)}
        children = {1: [2, 5], 2: [3], 3: [4]}
        self.assertEqual(watch_lab.tree(2, children, counters), (67, 9))
        with self.assertRaises(RuntimeError):
            watch_lab.tree(6, children, counters)

    def test_keys(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            for invalid in ([], ['unknown'], list(SERVICES)):
                with self.assertRaises(ValueError):
                    provision(directory, invalid)
            directory.chmod(0o755)
            with self.assertRaises(PermissionError):
                provision(directory, ['streamable'])
            directory.chmod(0o700)
            blocked = provision(directory, ['streamable'])
            self.assertEqual(set(blocked.split(',')), SERVICES.keys() - {'streamable'})
            with self.assertRaises(FileExistsError):
                provision(directory, ['youtube'])
            keys = json.loads((directory / 'keys.json').read_text())
            self.assertEqual(len(keys), 1)
            [key] = keys
            self.assertEqual(uuid.UUID(key).version, 4)
            self.assertEqual(keys[key], dict(limit=10, allowedServices=['streamable']))

    def test_reject_in_repo(self):
        with self.assertRaises(ValueError):
            provision(HERE, ['streamable'])

    def test_deployment(self):
        self.assertEqual('media.example.org', origin('https://media.example.org:9443/'))
        for bad in ('http://foo.org/', 'https://api.cobalt.tools/', 'https://192.168.1.2/',
                    'https://user@foo.org/', 'https://foo.org/a/', 'https://foo.org/?key=x'):
            with self.assertRaises(ValueError):
                origin(bad)
        valid = dict(CgroupDriver='systemd', MemoryLimit=True, PidsLimit=True, CPUCfsQuota=True, SwapLimit=True)
        limits(valid)
        for key in valid:
            with self.assertRaises(ValueError):
                limits({**valid, key: 'none' if key == 'CgroupDriver' else False})
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            blocked = provision(directory, ['streamable'])
            for name in ['fullchain.pem','privkey.pem']:
                (directory / name).write_text('synthetic')
            check_files(directory, blocked)
            with self.assertRaises(ValueError):
                check_files(directory, 'streamable')

    def test_recognition(self):
        generated = HERE.parents[2] / 'mobile/src/stmobile/java/com/newtube/mobile/meesave/CobaltServices.java'
        self.assertEqual(registry.java(json.loads((HERE / 'registry.json').read_text())), generated.read_text())
        self.assertEqual(21, len(SERVICES))
        tests = {'': None, 'youtube.net': None, 'm.youtu.be': None, 'foo.youtube.com': None,
                 '.reddit.com': None, 'a..tumblr.com': None, '-a.reddit.com': None,
                 'a-.reddit.com': None, 'news.reddit.com': 'reddit', 'x.tumblr.com': 'tumblr',
                 's' * 64 + '.tumblr.com': None, ('a.' * 123) + 'reddit.com': None,
                 'https://www.youtube.com/': None, 's.example@youtube.com': None}
        for details in SERVICES.values():
            for host in details['hosts']:
                tests[host] = tests[host.upper()] = details['name']
                tests[host + '.example.org'] = tests[host + '.'] = None
        cases = [f'check({json.dumps(host)}, {json.dumps(expected)});' for host, expected in tests.items()]
        with tempfile.TemporaryDirectory() as tmp:
            runner = Path(tmp) / 'Verify.java'
            runner.write_text("""package com.newtube.mobile.meesave;
import java.util.Objects;

public class Verify {
    static void check(String host, String expected) {
        if (!Objects.equals(CobaltServices.lookup(host),expected)) throw new AssertionError(host);
    }
    public static void main(String[] args) {
        check(null,null);
""" + '\n'.join(cases) + '\n    }\n}\n')
            subprocess.run(['javac', '-d', tmp, str(generated), str(runner)], check=True)
            subprocess.run(['java', '-cp', tmp, 'com.newtube.mobile.meesave.Verify'], check=True)
        print(len(cases) + 1, 'lookup cases verified')


if __name__ == '__main__':
    unittest.main()
