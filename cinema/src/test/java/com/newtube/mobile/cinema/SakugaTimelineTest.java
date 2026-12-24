package com.newtube.mobile.cinema;

import android.app.Application;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(sdk={30,34},application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SakugaTimelineTest {
    @Test public void rapidScrubsStayInBoundsWithIndependentMotionAndGlow() {
        SharedPreferences options = RuntimeEnvironment.getApplication().getSharedPreferences("myott_style",0);
        Bitmap image = Bitmap.createBitmap(480,80,Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        for (int tempo=0;tempo<3;tempo++) {
            options.edit().putInt("tempo",tempo).putBoolean("particles",tempo!=0).commit();
            SakugaTimeline renderer = new SakugaTimeline(options);
            for (int i=0;i<500;i++) {
                int x = 10+(i*19)%380;
                int pass = canvas.save();
                image.eraseColor(Color.TRANSPARENT);
                renderer.draw(canvas,400,64,1,x,7,i%7!=0,true,true);
                assertEquals(pass+1,canvas.getSaveCount());
                canvas.restoreToCount(pass);
                assertEquals(Color.WHITE,image.getPixel(x,32));
                assertEquals(Color.TRANSPARENT,image.getPixel(401,32));
                assertEquals(Color.TRANSPARENT,image.getPixel(x,67));
                ShadowSystemClock.advanceBy(Duration.ofMillis(8));
            }
            image.eraseColor(0);
            renderer.draw(canvas,400,64,1,200,6,true,false,false);
            assertEquals(0,image.getPixel(210,32));
            renderer.draw(canvas,400,64,1,200,6,true,true,false);
            assertTrue(Color.alpha(image.getPixel(210,32))>0);
        }
    }
}
