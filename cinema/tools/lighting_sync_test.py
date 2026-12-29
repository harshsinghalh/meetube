"""Use real Git objects and merges in isolated, disposable repositories."""
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import lighting_sync as sync
from lighting_sync import run


class Preflight(unittest.TestCase):
    def setUp(self):
        self.tmp = TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(self.tmp.name)
        self.env = patch.dict(os.environ)
        self.env.start()
        self.addCleanup(self.env.stop)
        for key in list(os.environ):
            if key.startswith("GIT_"):
                del os.environ[key]
        run("init", "-q", "-b", "main")
        run("config", "user.name", "Test")
        run("config", "user.email", "test@example.invalid")
        self.ancestor = self.commit({"base": "original", "other": "untouched"})
        run("branch", "incoming")
        self.pin = {"tag":"v3.9.5", "repository":sync.UPSTREAM, "commit":self.ancestor, "submodules":{}}
        self.base = self.commit({"base": "Lighting", sync.LOCK: json.dumps(self.pin),
            "cinema/src/main/java/com/newtube/mobile/ott/LightingRelease.java": 'UPSTREAM = "3.9.5"'})
        run("switch", "-q", "incoming")

    def commit(self, files):
        for path, value in files.items():
            file = Path(path)
            file.parent.mkdir(exist_ok=True, parents=True)
            file.write_text(value)
        run("add", "-A")
        run("commit", "-qm", "fixture")
        return run("rev-parse", "HEAD")

    def report(self, files):
        tip = self.commit(files)
        run("switch", "-q", "main")
        sync.verify_pin(self.base, tip, "v3.9.6")
        return sync.inspect(self.base, tip, "v3.9.6")

    def test_already_merged(self):
        sync.verify_pin(self.base, self.ancestor, "v3.9.5")
        self.assertEqual("current", sync.inspect(self.base, self.ancestor, "v3.9.5")["state"])

    def test_local_stage_never_overwrites(self):
        report = self.report({"other": "next release"})
        self.assertEqual("ready", report["state"])
        ref = sync.stage(report)
        self.assertEqual(run("rev-parse", ref+"^1"), self.base)
        self.assertEqual(run("rev-parse", ref+"^2"), report["upstream"])
        self.assertEqual(run("show",ref+":base"), "Lighting")
        self.assertEqual(run("show",ref+":other"), "next release")
        self.assertRaises(RuntimeError, sync.stage, report)
        self.assertEqual(self.base, run("rev-parse","HEAD"))
        self.assertEqual("", run("status","--porcelain"))

    def test_rejects_dirty_or_moved_checkout(self):
        report = self.report({"other": "updated"})
        Path("base").write_text("unsaved")
        self.assertRaises(RuntimeError, sync.stage, report)
        self.commit({"base":"new work"})
        self.assertRaises(RuntimeError, sync.stage, report)

    def test_conflicts_and_files_fork_owns(self):
        path = sync.HOST+"ui/meetune/JoiPlayer.java"
        Path("link").symlink_to("base")
        report = self.report({"base":"incoming", "cinema/test":"a", "gradlew":"b", path:"c",
                              "a/AndroidManifest.xml":"d", ".github/workflows/foo.yml":"test"})
        self.assertEqual("review", report["state"])
        self.assertEqual(["base"],report["conflicts"])
        self.assertEqual(["base"],report["integration"])
        self.assertIn(path, report["protected"])
        self.assertIn("cinema/test", report["protected"])
        self.assertIn(".github/workflows/foo.yml", report["protected"])
        for filename in ("link", "a/AndroidManifest.xml", "gradlew"):
            self.assertIn(filename, report["sensitive"])
        self.assertRaises(ValueError, sync.stage, report)
        self.assertEqual(Path("base").read_text(), "Lighting")

    def test_clean_overlap_is_not_auto_approved(self):
        report = self.report({"base":"Lighting"})
        self.assertEqual([],report["conflicts"])
        self.assertEqual("review", report["state"])

    def test_retag_and_downgrade(self):
        tip=self.commit({"other":"updated"})
        for tag in ("v3.9.4", "v3.9.5", "v3.9.6-rc1", "v3.9.6\n", "--help"):
            self.assertRaises(ValueError,sync.verify_pin,self.base,tip,tag)
        self.assertRaises(ValueError,sync.verify_pin,self.base,self.ancestor,"v3.9.6")
        run("tag","-a","v3.9.6","-m","test",tip)
        with patch.object(sync,"HUB",os.getcwd()):
            self.assertEqual(tip, sync.fetch("v3.9.6"))

    def test_ref_changed_during_download(self):
        with patch.object(sync, "run", side_effect=["a"*40+" refs/tags/v3.9.6","","b"*40+" refs/tags/v3.9.6"]):
            self.assertRaises(RuntimeError,sync.fetch,"v3.9.6")

    def test_invalid_tags_stop_before_network(self):
        with patch.object(sync,"run") as git:
            for n in range(10000):
                self.assertRaises(ValueError,sync.fetch,"v3.9.6/"+str(n))
            git.assert_not_called()


if __name__ == "__main__":
    unittest.main()
