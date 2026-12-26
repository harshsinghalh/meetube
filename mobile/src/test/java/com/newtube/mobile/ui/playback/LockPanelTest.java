package com.newtube.mobile.ui.playback;

import static org.junit.Assert.*;
import org.junit.Test;

public class LockPanelTest {
    @Test public void onlySingleTapsToggleThePanel() {
        assertEquals(3000,LockPanel.TIMEOUT_MS);
        LockPanel panel=new LockPanel();
        for(int i=0;i<12000;i++) {
            panel.down(i,250);
            panel.move(i+4,252,8);
            assertTrue(panel.up());
            assertFalse(panel.up());
            panel.down(i,250);
            panel.move(i+16,250,8);
            panel.move(i,250,8);
            assertFalse(panel.up());
            panel.down(i,250);
            panel.cancel();
            assertFalse(panel.up());
        }
    }
}
