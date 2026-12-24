package com.newtube.mobile.cinema;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Paint;
import android.graphics.Rect;
import java.io.File;
import java.io.FileOutputStream;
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
    private Bitmap render(boolean gradient, boolean alternating, boolean right, int falloff) {
        return render(gradient,alternating,right,falloff,(strip,video) -> {});
    }

    private Bitmap render(boolean gradient, boolean alternating, boolean right, int falloff,
                          BiConsumer<LightStrip, View> check) {
        Cinema.prefs(RuntimeEnvironment.getApplication()).edit()
                .putBoolean("gradient",gradient).putBoolean("individual_leds",alternating)
                .putBoolean("right",right).putBoolean("brightness",false)
                .putBoolean("corners",false).putInt("falloff",falloff).commit();
        return renderFrame(null, alternating, check);
    }

    private Bitmap renderFrame(Bitmap frame, boolean alternating, BiConsumer<LightStrip, View> check) {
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
                boolean red = alternating ? (y/2)%2 == 0 : y < capture.getHeight()/2;
                for (int x=0; x<capture.getWidth()/2; x++) {
                    capture.setPixel(x,y,red ? Color.RED : Color.GREEN);
                }
            }
            if (frame != null) {
                new Canvas(capture).drawBitmap(frame, null, new Rect(0,0,capture.getWidth(),capture.getHeight()),
                        new Paint(Paint.FILTER_BITMAP_FLAG));
            }
            strip.onPixelCopyFinished(PixelCopy.SUCCESS);
            Bitmap b = Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
            strip.draw(new Canvas(b));
            check.accept(strip,video);
            strip.close();
            return b;
        }
    }

    @Test public void allSpreadsLeaveTheEntirePictureUntouched() throws Exception {
        // Optional offline capture using a decoded frame from the bundled side lighting demo.
        String dir = System.getenv("JOI_CAPTURES");
        Bitmap frame = dir == null ? null : BitmapFactory.decodeFile(new File(dir,"scene.png").getPath());
        var prefs = Cinema.prefs(RuntimeEnvironment.getApplication());
        Bitmap previous = null;
        for (int mode = 0; mode < 3; mode++) {
            prefs.edit().putInt("spread",mode).commit();
            Bitmap output = renderFrame(frame,false,(strip,video) -> {});
            for (int y=0; y<HEIGHT; y++) {
                assertEquals(0,output.getPixel(MARGIN,y));
                assertEquals(0,output.getPixel(WIDTH-MARGIN-1,y));
            }
            Bitmap picture = Bitmap.createBitmap(output,MARGIN,0,WIDTH-2*MARGIN,HEIGHT);
            assertTrue(picture.sameAs(Bitmap.createBitmap(picture.getWidth(),HEIGHT,Bitmap.Config.ARGB_8888)));
            if (previous != null) assertFalse(previous.sameAs(output));
            previous = output.copy(Bitmap.Config.ARGB_8888,false);
            if (frame != null) {
                new Canvas(output).drawBitmap(frame,null,new Rect(MARGIN,0,WIDTH-MARGIN,HEIGHT),
                        new Paint(Paint.FILTER_BITMAP_FLAG));
                try (var stream = new FileOutputStream(new File(dir,"light-"+mode+".png"))) {
                    assertTrue(output.compress(Bitmap.CompressFormat.PNG,100,stream));
                }
            }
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

    @Test public void bothLegacySwitchesCannotBringBackBlocks() {
        var prefs = Cinema.prefs(RuntimeEnvironment.getApplication());
        prefs.edit().putBoolean("segments",true).putInt("strength",3).commit();
        Bitmap b = render(true,true,false,2);
        int largest = 0;
        for (int y=1; y<HEIGHT; y++) {
            int now = b.getPixel(MARGIN-1,y);
            int previous = b.getPixel(MARGIN-1,y-1);
            largest = Math.max(largest, Math.abs(Color.red(now)-Color.red(previous)));
            assertEquals(255, Color.red(now)+Color.green(now), 2);
            assertEquals(Color.BLACK,b.getPixel(WIDTH-1,y));
        }
        assertTrue("Alternating red/green jump " + largest, largest <= 4);
        assertTrue(prefs.getBoolean("individual_leds",false));
        assertEquals(3,prefs.getInt("strength",0));
    }

    @Test public void coloursSpreadFartherAwayFromThePicture() {
        Bitmap b = render(true,false,true,2);
        int y = HEIGHT/2 - HEIGHT/10;
        int near = b.getPixel(MARGIN-1,y), far = b.getPixel(0,y);
        assertTrue(Color.red(near) > 220);
        assertTrue(Color.green(far) > 14);
        assertTrue(Color.green(far) * Color.red(near) > 2 * Color.green(near) * Color.red(far));
        assertEquals(0, Color.blue(near) | Color.blue(far));
        assertEquals(Color.BLUE, b.getPixel(WIDTH-MARGIN,y));
    }

    @Test public void logoStripesStaySmoothOnBothSidesAtEveryFalloff() {
        // Contrasting stripes near the corners like a pair of channel logos.
        for (int mode = 0; mode <= 3; mode++) {
            final float rate = new float[]{0f,.9f,1.2f,2.5f}[mode];
            render(true, true, true, mode, (strip, video) -> {
                Bitmap frame = ReflectionHelpers.getField(strip, "capture");
                int[] left = {0xff664636,0xffffcc00,0xff6481a5,0xffffcc00,0xff684939};
                int[] right = {0xff602010,0xffffcd00,0xffee9900,0xff365589,0xff57210b};
                for (int y=0; y<frame.getHeight(); y++) {
                    int z = Math.min(y/2,4);
                    for (int x=0; x<frame.getWidth(); x++) {
                        int colour = x < frame.getWidth()/2 ? left[z] : right[z];
                        frame.setPixel(x,y,y >= 54 ? (x < frame.getWidth()/2 ? Color.BLUE : Color.RED) : colour);
                    }
                }
                strip.onPixelCopyFinished(PixelCopy.SUCCESS);
                EdgeColours colours = ReflectionHelpers.getField(strip,"colours");
                colours.tick(1000);
                // Supply the settled frame to a fresh view size to reset the cached shaders.
                strip.layout(0,0,WIDTH,HEIGHT*2);
                Bitmap b = Bitmap.createBitmap(WIDTH,HEIGHT*2,Bitmap.Config.ARGB_8888);
                strip.draw(new Canvas(b));
                for (int x : new int[]{0,MARGIN/2,MARGIN-1,WIDTH-MARGIN,WIDTH-MARGIN/2,WIDTH-1}) {
                    int maxStep = 0;
                    for (int y=1; y<b.getHeight(); y++) {
                        int a = b.getPixel(x,y-1), c = b.getPixel(x,y);
                        for (int shift=0; shift<=16; shift+=8) {
                            maxStep = Math.max(maxStep,Math.abs(((a>>shift)&255)-((c>>shift)&255)));
                        }
                    }
                    assertTrue("Column "+x+" jump "+maxStep,maxStep<=4);
                    // At Steep's far edge even a full red channel can only reach 35.
                    float d = rate * (1 - Math.min(x, WIDTH-1-x)/(MARGIN-1f));
                    int red = Color.red(b.getPixel(x,120));
                    assertTrue("Red at x="+x+" was "+red, red >= 135/(1+d*d)-1);
                    assertTrue(red <= 255/(1+d*d)+2);
                }
                assertEquals(Color.TRANSPARENT,b.getPixel(MARGIN,120));
                assertEquals(Color.TRANSPARENT,b.getPixel(WIDTH-MARGIN-1,120));
            });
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
                // The wider outer ramp extends eight zones either side of the cut.
                // Sample beyond it, so only horizontal falloff affects this check.
                int top = b.getPixel(l,HEIGHT/5);
                int bottom = b.getPixel(l,4*HEIGHT/5);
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
