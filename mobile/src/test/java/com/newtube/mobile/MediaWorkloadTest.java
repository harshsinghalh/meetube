package com.newtube.mobile;

import org.junit.Test;
import static org.junit.Assert.*;

public class MediaWorkloadTest {
    @Test public void overlappingProvidersConstrainMotionUntilBothStop() {
        assertFalse(MediaWorkload.busy());
        for (int i=0;i<100_000;i++) {
            MediaWorkload.transferStarted();
            MediaWorkload.transferStarted();
            MediaWorkload.transferStopped();
            assertTrue(MediaWorkload.busy());
            MediaWorkload.transferStopped();
            assertFalse(MediaWorkload.busy());
        }
    }
}
