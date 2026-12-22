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

import static org.junit.Assert.*;

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, application = Application.class, qualifiers = "w800dp-h360dp-land-xhdpi")
public class LightStripRenderTest {
    private static final int WIDTH = 1600, HEIGHT = 720, MARGIN = 160;

    // Supply a known capture to the real view. The right side is always blue.
    private Bitmap render(boolean gradient, boolean segments, boolean right) {
        Cinema.prefs(RuntimeEnvironment.getApplication()).edit()
                .putBoolean("gradient",gradient).putBoolean("segments",segments)
                .putBoolean("right",right).putBoolean("brightness",false)
                .putBoolean("corners",false).commit();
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
            strip.close();
            return b;
        }
    }

    @Test public void gradientKeepsAHardCutAndDoesNotFadeOrCoverTheVideo() {
        Bitmap b = render(true,false,true);
        for (int y=0; y<HEIGHT; y++) {
            assertEquals(y < HEIGHT/2 ? Color.RED : Color.GREEN, b.getPixel(MARGIN-1,y));
            assertEquals(Color.BLUE,b.getPixel(WIDTH-MARGIN,y));
            assertEquals(b.getPixel(0,y),b.getPixel(140,y));
            assertEquals(b.getPixel(WIDTH-1,y),b.getPixel(WIDTH-141,y));
            assertEquals(Color.TRANSPARENT,b.getPixel(MARGIN,y));
            assertEquals(Color.TRANSPARENT,b.getPixel(WIDTH-MARGIN-1,y));
        }
    }

    @Test public void everySegmentHasOneExactColourAndTheDisabledSideStaysBlack() {
        Bitmap b = render(true,true,false);
        for (int z=0; z<EdgeColours.ZONES; z++) {
            for (int y=HEIGHT*z/EdgeColours.ZONES; y<HEIGHT*(z+1)/EdgeColours.ZONES; y++) {
                assertEquals(z%2 == 0 ? Color.RED : Color.GREEN,b.getPixel(MARGIN-1,y));
                assertEquals(Color.BLACK,b.getPixel(WIDTH-1,y));
            }
        }
    }

    @Test public void solidModeCombinesOnlyRowsOnTheSameEdge() {
        Bitmap b = render(false,true,true);
        for (int y=0; y<HEIGHT; y++) {
            assertEquals(Color.rgb(128,128,0),b.getPixel(0,y));
            assertEquals(Color.rgb(128,128,0),b.getPixel(MARGIN-1,y));
            assertEquals(Color.BLUE,b.getPixel(WIDTH-1,y));
        }
    }
}
