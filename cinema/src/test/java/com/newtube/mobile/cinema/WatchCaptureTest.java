package com.newtube.mobile.cinema;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.TextureView;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, application = Application.class, qualifiers = "w800dp-h360dp-land-xhdpi")
public class WatchCaptureTest {
    private static final class Output extends TextureView {
        int reads;
        int colour = Color.RED;
        Bitmap buffer;
        Output(Activity a) { super(a); }
        @Override public boolean isAvailable() { return true; }
        @Override public Bitmap getBitmap(Bitmap dst) {
            assertEquals(EdgeColours.WIDTH,dst.getWidth());
            assertEquals(EdgeColours.HEIGHT,dst.getHeight());
            if (buffer != null) assertSame(buffer,dst);
            buffer = dst;
            reads++;
            dst.eraseColor(colour);
            return dst;
        }
    }

    @Test public void missingProducerAndFailedCopiesCanUseTheDisplayedTexture() {
        try (var host = Robolectric.buildActivity(Activity.class).setup()) {
            Activity a = host.get();
            FrameLayout area = new FrameLayout(a);
            a.setContentView(area);
            Output output = new Output(a);
            area.addView(output,new FrameLayout.LayoutParams(1280,720,Gravity.CENTER));
            boolean[] playing = {true};
            LightStrip strip = LightStrip.attach(area,output,() -> null,() -> output,() -> playing[0]);
            int exact = android.view.View.MeasureSpec.EXACTLY;
            area.measure(exact | 1600,exact | 720);
            area.layout(0,0,1600,720);
            strip.run();
            assertEquals(1,output.reads);
            Bitmap b = Bitmap.createBitmap(1600,720,Bitmap.Config.ARGB_8888);
            strip.draw(new Canvas(b));
            assertEquals(Color.RED,b.getPixel(159,360));
            assertEquals(Color.RED,b.getPixel(1440,360));
            assertEquals(Color.TRANSPARENT,b.getPixel(160,360));
            strip.onPixelCopyFinished(PixelCopy.ERROR_SOURCE_NO_DATA);
            assertEquals(2,output.reads);
            playing[0] = false;
            strip.run();
            assertEquals(2,output.reads);
            strip.close();
            strip.onPixelCopyFinished(PixelCopy.ERROR_SOURCE_INVALID);
            assertEquals(2,output.reads);
        }
    }

    @Test public void anEmptySuccessfulCopyIsCheckedButRealBlackIsRespected() {
        try (var host = Robolectric.buildActivity(Activity.class).setup()) {
            Activity a = host.get();
            FrameLayout area = new FrameLayout(a);
            a.setContentView(area);
            Output output = new Output(a);
            area.addView(output,new FrameLayout.LayoutParams(1280,720,Gravity.CENTER));
            int exact = android.view.View.MeasureSpec.EXACTLY;
            for (int colour : new int[]{Color.RED, Color.BLACK}) {
                output.colour = colour;
                output.buffer = null;
                LightStrip strip = LightStrip.attach(area,output,() -> null,() -> output,() -> true);
                area.measure(exact | 1600,exact | 720);
                area.layout(0,0,1600,720);
                ReflectionHelpers.callInstanceMethod(strip,"allocate");
                strip.onPixelCopyFinished(PixelCopy.SUCCESS);
                Bitmap b = Bitmap.createBitmap(1600,720,Bitmap.Config.ARGB_8888);
                strip.draw(new Canvas(b));
                assertEquals(colour,b.getPixel(159,360));
                strip.close();
            }
            assertEquals(2,output.reads);
        }
    }
}
