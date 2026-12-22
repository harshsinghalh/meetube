package com.newtube.mobile.cinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.liskovsoft.smartyoutubetv2.tv.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class CinemaDeviceTest {
    @Test public void offlineLoopSurvivesPausesAndRecreation() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(CinemaUpdate.PACKAGE + ".debug", app.getPackageName());
        SharedPreferences prefs = Cinema.prefs(app);
        // Leave an existing device owner's options intact. Use a clean test install.
        assertFalse("Needs a disposable test install",prefs.contains("safe") || prefs.contains("style") || prefs.contains("edges"));
        prefs.edit().putInt("style",2).putBoolean("edges",true).commit();
        try (ActivityScenario<CinemaPreview> scenario = ActivityScenario.launch(CinemaPreview.class)) {
            for (int loop=0;loop<3;loop++) {
                boolean lit = false;
                for (int i=0;i<20 && !lit;i++) {
                    SystemClock.sleep(500);
                    Bitmap shot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
                    if (shot == null) continue;
                    int w = shot.getWidth(), h = shot.getHeight();
                    if (w > h*16/9) {
                        int inset = (w - h*16/9)/3;
                        lit = colour(shot, inset) && colour(shot,w-1-inset);
                    }
                    shot.recycle();
                }
                assertTrue("Expected colour in both video margins",lit);
                scenario.onActivity(activity -> {
                    assertEquals(2,Cinema.prefs(activity).getInt("style",0));
                    ViewGroup parent = activity.findViewById(android.R.id.content);
                    ViewGroup preview = (ViewGroup) parent.getChildAt(0);
                    assertTrue(preview.getChildAt(0) instanceof LightStrip);
                    ImageButton play = activity.findViewById(R.id.mobile_player_play_pause);
                    for (int i=0;i<12;i++) {
                        assertTrue(play.performClick());
                        View seek = activity.findViewById(i%2==0 ? R.id.mobile_player_next : R.id.mobile_player_previous);
                        assertTrue(seek.performClick());
                    }
                });
                if (loop != 2) scenario.recreate();
            }
        } finally {
            prefs.edit().remove("style").remove("edges").commit();
        }
    }

    private static boolean colour(Bitmap b, int x) {
        for (int y=b.getHeight()/4;y<b.getHeight()/2;y+=4) {
            int c=b.getPixel(x,y);
            if (Math.abs(Color.red(c)-Color.blue(c))>12) return true;
        }
        return false;
    }
}
