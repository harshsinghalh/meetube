package com.newtube.mobile.cinema;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.PixelCopy;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.util.function.BiConsumer;

import static org.junit.Assert.*;

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, application = Application.class, qualifiers = "w800dp-h360dp-land-xhdpi")
public class LightStripRenderTest {
    private static final int WIDTH = 1600, HEIGHT = 720, MARGIN = 160;

    // Supply a known capture to the real view. The right side is always blue.
    private Bitmap render(boolean gradient, boolean segments, boolean right, int falloff) {
        return render(gradient,segments,right,falloff,(strip,video) -> {});
    }

    private Bitmap render(boolean gradient, boolean segments, boolean right, int falloff,
                          BiConsumer<LightStrip, View> check) {
        Cinema.prefs(RuntimeEnvironment.getApplication()).edit()
                .putBoolean("gradient",gradient).putBoolean(Cinema.LED_SEGMENTS,segments)
                .putBoolean("right",right).putBoolean("brightness",false)
                .putBoolean("corners",false).putInt("falloff",falloff).commit();
        try (var host = Robolectric.buildActivity(CinemaPreview.class).create().start().visible()) {
            FrameLayout root = ReflectionHelpers.getField(host.get(),"root");
            View video = ReflectionHelpers.getField(host.get(),"video");
            LightStrip strip = LightStrip.attach(root,video,() -> null, () -> false);
            for (int n=0; n<2; n++) {
                root.measure(View.MeasureSpec.makeMeasureSpec(WIDTH,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(HEIGHT,View.MeasureSpec.EXACTLY));
                root.layout(0,0,WIDTH,HEIGHT);
            }
            ReflectionHelpers.callInstanceMethod(strip,"allocate");
            Bitmap capture = ReflectionHelpers.getField(strip,"capture");
            capture.eraseColor(Color.BLUE);
            for (int y=0; y<capture.getHeight(); y++) {
                boolean red = segments ? (y/2)%2 == 0 : y < capture.getHeight()/2;
                for (int x=0; x<capture.getWidth()/2; x++) {
                    capture.setPixel(x,y,red ? Color.RED : Color.GREEN);
                }
            }
            strip.onPixelCopyFinished(PixelCopy.SUCCESS);
            Bitmap b = Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
            strip.draw(new Canvas(b));
            check.accept(strip,video);
            strip.close();
            return b;
        }
    }

    @Test public void uniformBlendsVerticallyWithoutFadingOrCoveringTheVideo() {
        Bitmap b = render(true,false,true,0);
        for (int y=0; y<HEIGHT; y++) {
            int colour = b.getPixel(MARGIN-1,y);
            if (y < HEIGHT/3) assertEquals(Color.RED,colour);
            if (y > 2*HEIGHT/3) assertEquals(Color.GREEN,colour);
            assertEquals(255,Color.red(colour)+Color.green(colour),2);
            assertEquals(0,Color.blue(colour));
            if (y > 0) {
                int step = Color.green(colour) - Color.green(b.getPixel(MARGIN-1,y-1));
                assertTrue("Visible step at row "+y,step>=-1 && step<=4);
            }
            assertEquals(Color.BLUE,b.getPixel(WIDTH-MARGIN,y));
            // A dithered gradient can round neighbouring pixels up or down by one.
            int outer = b.getPixel(0,y), inner = b.getPixel(140,y);
            assertEquals(Color.red(outer),Color.red(inner),1);
            assertEquals(Color.green(outer),Color.green(inner),1);
            assertEquals(Color.blue(outer),Color.blue(inner),1);
            assertEquals(Color.alpha(outer),Color.alpha(inner));
            assertEquals(b.getPixel(WIDTH-1,y),b.getPixel(WIDTH-141,y));
            assertEquals(Color.TRANSPARENT,b.getPixel(MARGIN,y));
            assertEquals(Color.TRANSPARENT,b.getPixel(WIDTH-MARGIN-1,y));
        }
    }

    @Test public void anUpgradedPlayerWithOldSegmentsOnGetsTheContinuousGradient() {
        var prefs = Cinema.prefs(RuntimeEnvironment.getApplication());
        prefs.edit().putBoolean("segments",true).putInt("strength",3).commit();
        try (var host = Robolectric.buildActivity(CinemaPreview.class).create().start().visible()) {
            FrameLayout root = ReflectionHelpers.getField(host.get(),"root");
            View video = ReflectionHelpers.getField(host.get(),"video");
            for (boolean explicit : new boolean[]{false,true}) {
                if (explicit) prefs.edit().putBoolean(Cinema.LED_SEGMENTS,true).commit();
                LightStrip strip = LightStrip.attach(root,video,() -> null, () -> false);
                assertEquals(explicit,(boolean) ReflectionHelpers.getField(strip,"segmented"));
                strip.close();
            }
            assertEquals(3,prefs.getInt("strength",0));
        }
    }

    @Test public void everySegmentHasOneExactColourAndTheDisabledSideStaysBlack() {
        Bitmap b = render(true,true,false,2);
        for (int z=0; z<EdgeColours.ZONES; z++) {
            for (int y=HEIGHT*z/EdgeColours.ZONES; y<HEIGHT*(z+1)/EdgeColours.ZONES; y++) {
                assertEquals(z%2 == 0 ? Color.RED : Color.GREEN,b.getPixel(MARGIN-1,y));
                assertEquals(Color.BLACK,b.getPixel(WIDTH-1,y));
            }
        }
    }

    @Test public void solidModeCombinesOnlyRowsOnTheSameEdge() {
        Bitmap b = render(false,true,true,0);
        for (int y=0; y<HEIGHT; y++) {
            assertEquals(Color.rgb(128,128,0),b.getPixel(0,y));
            assertEquals(Color.rgb(128,128,0),b.getPixel(MARGIN-1,y));
            assertEquals(Color.BLUE,b.getPixel(WIDTH-1,y));
        }
    }

    @Test public void allFalloffModesKeepTheirStrengthOutsideTheTransition() {
        int[] outside = {0,141,105,35};
        int[] middle = {0,212,187,100};
        for (int mode=1; mode<=3; mode++) {
            Bitmap b = render(true,false,true,mode);
            int previous = 255;
            for (int distance=0; distance<MARGIN; distance++) {
                int l = MARGIN-1-distance;
                int r = WIDTH-1-l;
                int top = b.getPixel(l,HEIGHT/4);
                int bottom = b.getPixel(l,3*HEIGHT/4);
                int other = b.getPixel(r,HEIGHT/2);
                int value = Color.red(top);
                // Dithering can move a channel by one code value.
                assertTrue(value <= previous+1);
                assertEquals(value,Color.green(bottom),1);
                assertEquals(value,Color.blue(other),1);
                assertEquals(0,Color.green(top) | Color.blue(top) | Color.red(bottom)
                        | Color.blue(bottom) | Color.red(other) | Color.green(other));
                if (distance == 0) assertEquals(255,value);
                if (distance == MARGIN/2) assertEquals(middle[mode],value,2);
                if (distance == MARGIN-1) assertEquals(outside[mode],value,1);
                previous = value;
            }
            assertEquals(Color.TRANSPARENT,b.getPixel(MARGIN,HEIGHT/2));
            assertEquals(Color.TRANSPARENT,b.getPixel(WIDTH-MARGIN-1,HEIGHT/2));
        }
    }

    @Test public void aSolidHueStillFadesAwayFromEachSource() {
        Bitmap b = render(false,false,true,2);
        for (int y=0; y<HEIGHT; y+=5) {
            assertEquals(Color.rgb(128,128,0),b.getPixel(MARGIN-1,y));
            assertEquals(Color.BLUE,b.getPixel(WIDTH-MARGIN,y));
            int outer = b.getPixel(0,y);
            assertEquals(52,Color.red(outer),1);
            assertEquals(Color.red(outer),Color.green(outer));
            assertEquals(0,Color.blue(outer));
            assertEquals(105,Color.blue(b.getPixel(WIDTH-1,y)),1);
        }
    }

    @Test public void changingTheLayoutReanchorsBothLightsIndependently() {
        render(true,false,true,2,(strip,video) -> {
            Bitmap output = Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            int y = HEIGHT/4;
            for (int n=0; n<128; n++) {
                int left = n == 0 ? 0 : n == 1 ? 1 : (n*17)%353;
                int right = n == 2 ? 0 : n == 3 ? 1 : 3 + (n*7)%177;
                video.layout(left,0,WIDTH-right,HEIGHT);
                output.eraseColor(Color.TRANSPARENT);
                strip.draw(canvas);
                assertEquals(Color.TRANSPARENT,output.getPixel(left,y));
                assertEquals(Color.TRANSPARENT,output.getPixel(WIDTH-right-1,y));
                if (left > 0) assertEquals(Color.RED,output.getPixel(left-1,y));
                if (right > 0) assertEquals(Color.BLUE,output.getPixel(WIDTH-right,y));
                if (left > 1) assertEquals(105,Color.red(output.getPixel(0,y)),1);
                if (right > 1) assertEquals(105,Color.blue(output.getPixel(WIDTH-1,y)),1);
            }
        });
    }
}
