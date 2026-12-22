package com.newtube.mobile.cinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Checks the actual video surface on the disposable landscape AVD used by device.sh. */
@RunWith(AndroidJUnit4.class)
public final class LightingDeviceTest {
    @Test public void inspectOnlyTheSideMargins() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(CinemaUpdate.PACKAGE + ".debug", app.getPackageName());
        SharedPreferences prefs = Cinema.prefs(app);
        for (String key : new String[]{"edges","left","right","gradient","segments","safe","sparkle"}) {
            assertFalse("Requires clean test lighting preferences", prefs.contains(key));
        }
        try {
            check(prefs, true, true, true, false);
            check(prefs, true, false, true, true);
            check(prefs, false, true, false, false);
        } finally {
            prefs.edit().remove("gradient").remove("segments").remove("left").remove("right").commit();
        }
    }

    private static void check(SharedPreferences p, boolean left, boolean right, boolean gradient, boolean segments) {
        p.edit().putBoolean("left",left).putBoolean("right",right)
                .putBoolean("gradient",gradient).putBoolean("segments",segments).commit();
        try (ActivityScenario<CinemaPreview> ignored = ActivityScenario.launch(CinemaPreview.class)) {
            for (int attempt = 0; attempt < 24; attempt++) {
                SystemClock.sleep(450);
                Bitmap b = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
                if (b == null) continue;
                try {
                    int margin = (b.getWidth() - b.getHeight()*16/9)/2;
                    if (margin < 12) continue;
                    if (matches(b,margin,false,left,gradient) && matches(b,margin,true,right,gradient)) {
                        android.util.Log.i("CinemaLighting","Matched left=" + left + " right=" + right
                                + " gradient=" + gradient + " segments=" + segments);
                        return;
                    }
                } finally {
                    b.recycle();
                }
            }
            fail("Unexpected light level, horizontal falloff or wrong side. left=" + left
                    + " right=" + right + " gradient=" + gradient + " segments=" + segments);
        }
    }

    private static boolean matches(Bitmap b, int width, boolean right, boolean enabled, boolean gradient) {
        int x = width/8, x2 = width*3/5;
        if (right) {
            x = b.getWidth()-1-x;
            x2 = b.getWidth()-1-x2;
        }
        // Avoid player controls at the top and bottom. A dark fade would make these columns differ.
        int peak = 0, first = b.getPixel(x,b.getHeight()/4), variation = 0;
        for (int y=b.getHeight()/4; y<b.getHeight()*7/10; y+=3) {
            int c = b.getPixel(x,y);
            if (distance(c,b.getPixel(x2,y)) > 4) return false;
            peak = Math.max(peak,distance(c,Color.BLACK));
            variation = Math.max(variation,distance(first,c));
        }
        if (!enabled) return peak <= 3;
        return peak >= 95 && (gradient ? variation > 30 : variation <= 4);
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs(Color.red(a)-Color.red(b)),Math.max(Math.abs(Color.green(a)-Color.green(b)),
                Math.abs(Color.blue(a)-Color.blue(b))));
    }
}
