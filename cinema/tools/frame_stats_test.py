import unittest
from frame_stats import frames, describe


class TestFrameStats(unittest.TestCase):
    def test_old_and_new_formats(self):
        data = """Window: music
---PROFILEDATA---
Flags,IntendedVsync,FrameCompleted,
0,1,8333334,
0,2,8333336,
1,3,40000000,
0,4,9223372036854775807,
0,5,3,
0,6,
---PROFILEDATA---
Window: player
---PROFILEDATA---
Flags,FrameTimelineVsyncId,IntendedVsync,FrameCompleted,GpuCompleted,
0,42,1,17000001,16000000,
---PROFILEDATA---
"""
        rows = frames((data + data).splitlines())
        self.assertEqual(len(rows["music"]), 2)
        self.assertEqual(describe(rows["music"], [60, 120])["over_budget"], {"60": 0, "120": 1})
        self.assertEqual(describe(rows["player"], [60])["over_budget"], {"60": 1})
        self.assertEqual(describe(rows["player"], [120])["p95_ms"], 17)
        self.assertEqual(describe(rows["music"], [90])["p90_ms"], 8.333)

    def test_empty_trace_cannot_pass(self):
        self.assertFalse(frames(["No process found", "Flags,Vsync,", "0,10,"]))


if __name__ == "__main__":
    unittest.main()
