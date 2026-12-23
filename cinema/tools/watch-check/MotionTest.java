package com.newtube.mobile.cinema;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.Assert.*;

/** Same decoded frames and clock for each renderer. No MediaCodec or device GPU on this host. */
@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {30, 34}, application = Application.class, qualifiers = "w800dp-h360dp-land-mdpi")
public class MotionTest {
    private static final int WIDTH = 800, HEIGHT = 360, MARGIN = 80;
    private static final int FRAME = EdgeColours.WIDTH * EdgeColours.HEIGHT;

    private static final class Output extends TextureView {
        final int[] pixels = new int[FRAME];
        int reads;

        Output(Activity activity) { super(activity); }

        @Override public boolean isAvailable() { return true; }

        void fill(Bitmap target) {
            target.setPixels(pixels, 0, EdgeColours.WIDTH, 0, 0, EdgeColours.WIDTH, EdgeColours.HEIGHT);
        }

        @Override public Bitmap getBitmap(Bitmap target) {
            reads++;
            fill(target);
            return target;
        }
    }

    private static Bitmap capture(LightStrip strip) {
        ReflectionHelpers.callInstanceMethod(strip, "allocate");
        ReflectionHelpers.callInstanceMethod(strip, "tune",
                ReflectionHelpers.ClassParameter.from(long.class, SystemClock.uptimeMillis()));
        return ReflectionHelpers.getField(strip, "capture");
    }

    @Test public void previewAndWatchAgreeOnTheSameDecodedFrames() throws Exception {
        byte[] frames = Files.readAllBytes(Path.of(System.getenv("LIGHTING_COMPARISON"), "clip.rgb"));
        assertEquals(360 * FRAME * 3, frames.length);
        compare(frames, false);
        compare(frames, true);
    }

    private static void compare(byte[] frames, boolean fallback) {
        try (var host = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = host.get();
            FrameLayout area = new FrameLayout(activity);
            activity.setContentView(area);
            Output video = new Output(activity);
            area.addView(video, new FrameLayout.LayoutParams(WIDTH - 2 * MARGIN, HEIGHT, Gravity.CENTER));
            // On the texture path, use the built-in battery mode so both capture paths
            // have the same 160 ms target interval. Sample every fifth frame (167 ms).
            var prefs = Cinema.prefs(activity);
            prefs.edit().putInt("performance", fallback ? 1 : 3)
                    .putBoolean("segments", false).putBoolean("individual_leds", false).commit();
            LightStrip preview = LightStrip.attach(area, video, () -> null, () -> true);
            prefs.edit().putBoolean("segments", true).putBoolean("individual_leds", true).commit();
            LightStrip watch = LightStrip.attach(area, video, () -> null, () -> video, () -> true);
            int exact = View.MeasureSpec.EXACTLY;
            area.measure(exact | WIDTH, exact | HEIGHT);
            area.layout(0, 0, WIDTH, HEIGHT);
            Bitmap previewCapture = capture(preview);
            Bitmap watchCapture = capture(watch);
            Bitmap a = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
            Bitmap b = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
            Canvas ca = new Canvas(a), cb = new Canvas(b);
            int[] column = new int[HEIGHT];
            int[] steps = new int[2];
            boolean pinkLeft = false, cyanLeft = false;
            for (int frame = 0; frame < 360; frame++) {
                ShadowSystemClock.advanceBy(Duration.ofMillis((frame+1)*1000/30 - frame*1000/30));
                if (!fallback || frame % 5 == 0) {
                    int offset = frame * FRAME * 3;
                    for (int i = 0; i < FRAME; i++) {
                        video.pixels[i] = Color.rgb(frames[offset++] & 255, frames[offset++] & 255,
                                frames[offset++] & 255);
                    }
                    video.fill(previewCapture);
                    preview.onPixelCopyFinished(PixelCopy.SUCCESS);
                    if (fallback) {
                        watch.run();
                    } else {
                        video.fill(watchCapture);
                        watch.onPixelCopyFinished(PixelCopy.SUCCESS);
                    }
                }
                a.eraseColor(0);
                b.eraseColor(0);
                preview.draw(ca);
                watch.draw(cb);
                assertTrue("Different lighting at frame " + frame, a.sameAs(b));
                assertEquals(0, b.getPixel(MARGIN, HEIGHT / 2));
                assertEquals(0, b.getPixel(WIDTH - MARGIN - 1, HEIGHT / 2));
                int l = b.getPixel(MARGIN - 1, HEIGHT / 4);
                int r = b.getPixel(WIDTH - MARGIN, HEIGHT / 4);
                int dl = Color.red(l) - Color.green(l), dr = Color.red(r) - Color.green(r);
                if (frame < 165 && dl > 18 && dr < -18) pinkLeft = true;
                if (frame > 195 && dl < -18 && dr > 18) cyanLeft = true;
                for (int side = 0; side < 2; side++) {
                    for (int distance : new int[]{1, MARGIN / 2, MARGIN - 1}) {
                        int x = side == 0 ? distance : WIDTH - 1 - distance;
                        b.getPixels(column, 0, 1, x, 0, 1, HEIGHT);
                        for (int y = 1; y < HEIGHT; y++) {
                            for (int k = 0; k <= 16; k += 8) {
                                int step = Math.abs(((column[y] >> k) & 255) - ((column[y-1] >> k) & 255));
                                steps[side] = Math.max(steps[side], step);
                            }
                        }
                    }
                }
            }
            System.out.println("Motion SDK " + android.os.Build.VERSION.SDK_INT + " fallback " + fallback
                    + " left " + steps[0] + " right " + steps[1] + " texture reads " + video.reads);
            assertEquals(fallback ? 72 : 0, video.reads);
            assertTrue(pinkLeft && cyanLeft);
            assertTrue(steps[0] <= 9 && steps[1] <= 9);
            preview.close();
            watch.close();
            a.recycle();
            b.recycle();
        }
    }
}
