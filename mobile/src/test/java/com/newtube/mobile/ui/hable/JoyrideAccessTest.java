package com.newtube.mobile.ui.hable;

import org.junit.Test;
import static org.junit.Assert.*;

public class JoyrideAccessTest {
    @Test public void platformGateKeepsLocalHableOnOlderOrIncompatibleDevices() {
        assertFalse(JoyrideAccess.compatible(32, new String[]{"arm64-v8a"}));
        assertFalse(JoyrideAccess.compatible(34, new String[]{"x86_64"}));
        assertFalse(JoyrideAccess.compatible(33, null));
        assertTrue(JoyrideAccess.compatible(33, new String[]{"armeabi-v7a"}));
        assertTrue(JoyrideAccess.compatible(37, new String[]{"arm64-v8a","armeabi-v7a"}));
    }
    @Test public void aCommandCanOnlyOpenSetup() {
        for(String phrase:new String[]{"Hey Habble open Joyride","open sky dive","Skydive","please open joy ride"})
            assertEquals(Command.Kind.JOYRIDE,Command.parse(phrase).kind);
        for(String phrase:new String[]{"start sharing","approve screen capture","open joyride and start","joyride sign in",
                "open joyride https://example.invalid","share my microphone","enable app control"})
            assertEquals(Command.Kind.UNKNOWN,Command.parse(phrase).kind);
        assertEquals(Command.Kind.FIND,Command.parse("search for open Joyride").kind);
    }
    @Test public void overdrawFallsOnlyUnderSustainedPressureAndRecoversSlowly() {
        UniverseBudget budget=new UniverseBudget();
        for(int i=0;i<24000;i++)assertEquals(1f,budget.next(i%12==0),0f);
        float previous=1;
        for(int i=0;i<120000;i++){
            float density=budget.next(i%2==0);
            assertTrue(density>=.48f && density<=previous && previous-density<=.00801f);
            previous=density;
        }
        assertEquals(.48f,previous,.00001f);
        for(int i=0;i<119;i++)assertEquals(previous,budget.next(false),0f);
        for(int i=0;i<2000;i++)previous=budget.next(false);
        assertEquals(1f,previous,.00001f);
    }
}
