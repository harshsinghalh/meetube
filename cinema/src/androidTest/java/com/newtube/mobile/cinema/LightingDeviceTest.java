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
        for (String key : new String[]{"edges","left","right","gradient",Cinema.LED_SEGMENTS,"falloff","safe","sparkle"}) {
            assertFalse("Requires clean test lighting preferences", prefs.contains(key));
        }
        try {
            check(prefs, true, true, true, false);
            check(prefs, true, false, true, true);
            check(prefs, false, true, false, false);
            prefs.edit().putInt("falloff",0).commit();
            check(prefs, true, true, true, false);
        } finally {
            prefs.edit().remove("gradient").remove(Cinema.LED_SEGMENTS).remove("falloff").remove("left").remove("right").commit();
        }
    }

    private static void check(SharedPreferences p, boolean left, boolean right, boolean gradient, boolean segments) {
        p.edit().putBoolean("left",left).putBoolean("right",right)
                .putBoolean("gradient",gradient).putBoolean(Cinema.LED_SEGMENTS,segments).commit();
        boolean fade = p.getInt("falloff",2) != 0;
        try (ActivityScenario<CinemaPreview> ignored = ActivityScenario.launch(CinemaPreview.class)) {
            for (int attempt = 0; attempt < 24; attempt++) {
                SystemClock.sleep(450);
                Bitmap b = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
                if (b == null) continue;
                try {
                    int margin = (b.getWidth() - b.getHeight()*16/9)/2;
                    if (margin < 12) continue;
                    if (matches(b,margin,false,left,gradient,fade) && matches(b,margin,true,right,gradient,fade)) {
                        android.util.Log.i("CinemaLighting","Matched left=" + left + " right=" + right
                                + " gradient=" + gradient + " segments=" + segments + " falloff=" + fade);
                        return;
                    }
                } finally {
                    b.recycle();
                }
            }
            fail("Unexpected light level, direction or side. left=" + left
                    + " right=" + right + " gradient=" + gradient + " segments=" + segments + " falloff=" + fade);
        }
    }

    private static boolean matches(Bitmap b, int width, boolean right, boolean enabled,
                                   boolean gradient, boolean fade) {
        int edge = right ? b.getWidth()-1 : 0;
        int step = right ? -1 : 1;
        int outer = edge + step * (width/10);
        int middle = edge + step * (width/2);
        int inner = edge + step * (width*9/10);
        // Use the same row in all three columns, outside the playback controls.
        int peak = 0, first = b.getPixel(inner,b.getHeight()/4), variation = 0;
        for (int y=b.getHeight()/4; y<b.getHeight()*7/10; y+=3) {
            int c = b.getPixel(inner,y);
            int near = distance(c,Color.BLACK);
            int mid = distance(b.getPixel(middle,y),Color.BLACK);
            int far = distance(b.getPixel(outer,y),Color.BLACK);
            if (!enabled) {
                if (Math.max(near,Math.max(mid,far)) > 3) return false;
            } else if (fade) {
                if (near + 3 < mid || mid + 3 < far) return false;
                if (near > 64 && (mid > near*.83f || far > mid*.78f || far < near*.22f)) return false;
            } else if (distance(c,b.getPixel(outer,y)) > 4 || distance(c,b.getPixel(middle,y)) > 4) {
                return false;
            }
            peak = Math.max(peak,near);
            variation = Math.max(variation,distance(first,c));
        }
        return !enabled || (peak >= 95 && (gradient ? variation > 30 : variation <= 4));
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs(Color.red(a)-Color.red(b)),Math.max(Math.abs(Color.green(a)-Color.green(b)),
                Math.abs(Color.blue(a)-Color.blue(b))));
    }
}
