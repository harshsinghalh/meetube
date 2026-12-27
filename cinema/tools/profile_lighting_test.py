"""Test the local profiling command with canned adb responses. No Android timing is measured."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class ProfileTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.dest = self.root / "capture"
        adb = self.root / "adb"
        adb.write_text("""#!/usr/bin/env bash
set -eu
case "$*" in
    get-state) echo device ;;
    'shell dumpsys package '*) echo versionCode=10015 ;;
    'shell getprop ro.kernel.qemu') echo 1 ;;
    'shell getprop ro.build.version.sdk') echo "$TEST_API" ;;
    'shell perfetto --query') echo "$SOURCE" ;;
    'shell -T perfetto --txt -c - -o -')
        grep -F 'duration_ms: 1000' >/dev/null
        printf '%s' "$TRACE" ;;
    'shell dumpsys gfxinfo '*framestats)
        echo 'Window: music'
        echo 'Flags,IntendedVsync,FrameCompleted,'
        echo '0,1,10000001,'
        echo '---PROFILEDATA---' ;;
    'shell dumpsys '*) echo ok ;;
    *) exit 3 ;;
esac
""")
        adb.chmod(0o700)
        self.env = dict(os.environ, PATH=str(self.root)+os.pathsep+os.environ["PATH"],
                        ANDROID_SERIAL="fixture", TEST_API="34", HABLE_MODE="active",
                        SOURCE="android.surfaceflinger.frametimeline", TRACE="fixture")

    def capture(self, *options):
        script = Path(__file__).with_name("profile_lighting.sh")
        return subprocess.run(["bash", str(script), str(self.dest), "1", *options],
                              env=self.env, capture_output=True, text=True, timeout=15)

    def test_timeline(self):
        result = self.capture("hable", "timeline")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual((self.dest / "session.perfetto-trace").read_text(), "fixture")
        self.assertIn("operator_reported_mode=active", (self.dest / "condition.txt").read_text())
        self.assertEqual(json.loads((self.dest / "budgets.json").read_text())["music"]["samples"], 1)
        self.assertEqual(self.dest.stat().st_mode & 0o077, 0)

    def test_legacy_mode_without_trace(self):
        self.env.update(TEST_API="29", HABLE_MODE="")
        result = self.capture("music")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertFalse((self.dest / "session.perfetto-trace").exists())

    def test_old_device(self):
        self.env.update(TEST_API="29")
        self.assertIn("Android 12", self.capture("hable", "timeline").stderr)

    def test_missing_source(self):
        self.env.update(SOURCE="")
        self.assertIn("unavailable", self.capture("hable-myott", "timeline").stderr)

    def test_empty_trace(self):
        self.env.update(TRACE="")
        result = self.capture("hable", "timeline")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("capture failed", result.stderr)

    def test_missing_condition(self):
        self.env.update(HABLE_MODE="")
        self.assertNotEqual(self.capture("hable").returncode, 0)


if __name__ == "__main__":
    unittest.main()
