package com.newtube.mobile.ui.meetune;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;

/** Run with -PembeddedAether. Mount the actual library and exercise lifecycle and preferences. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EmbeddedLyricsTest {
    @Test public void nativePreferenceRoundTripDoesNotChangeOtherAudioSettings() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = controller.get();
            Assume.assumeTrue(AetherMode.installed(a));
            Bundle original = AetherMode.settings(a, null);
            assertNotNull(original);
            for (int style : new int[]{2, 0, 1}) {
                Bundle draft = LyricsStudio.read(a);
                draft.putInt("style", style);
                draft.putBoolean("linked", true);
                draft.putBoolean("roman", style != 0);
                draft.putBoolean("latin", style == 2);
                draft.putInt("scale", 115);
                assertTrue(LyricsStudio.save(a, draft));
                Bundle result = AetherMode.settings(a, null);
                assertEquals(style, result.getInt("style"));
                assertEquals(style != 0, result.getBoolean("roman"));
                assertEquals(style == 2, result.getBoolean("latin"));
                assertEquals(original.getInt("fade"), result.getInt("fade"));
                assertEquals(original.getBoolean("mix"), result.getBoolean("mix"));
                assertEquals(original.getBoolean("motion"), result.getBoolean("motion"));
                Bundle nativeEdit = new Bundle();
                nativeEdit.putInt("style", (style + 1) % 3);
                AetherMode.settings(a, nativeEdit);
                assertEquals((style + 1) % 3, LyricsStudio.read(a).getInt("style"));
            }
        }
    }

    @Test public void threeNativeRenderersUseTheHostClockAndStopWhenDetached() throws Exception {
        // Compose needs a bounded display clock. Advancing an unpaused
        // Robolectric clock can run infinitely many frames at one timestamp.
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofNanos(8_333_333));
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = controller.get();
            Assume.assumeTrue(AetherMode.installed(a));
            a.setTheme(R.style.Theme_NewTube);
            FrameLayout root = new FrameLayout(a);
            root.setBackgroundColor(0xff000000);
            a.setContentView(root);
            var rows = new ArrayList<Bundle>();
            String[] labels = {"Blue hour", "Still water", "After rain", "City lights"};
            for (int i = 0; i < labels.length; i++) {
                Bundle row = new Bundle();
                String text = labels[i];
                long start = i * 3000L;
                int first = text.indexOf(' ');
                row.putLong("start", start);
                row.putString("text", text);
                row.putLongArray("words", new long[]{start, start+1300, 0, first,
                        start+1350, start+2600, first+1, text.length()});
                rows.add(row);
            }
            var looper = Shadows.shadowOf(Looper.getMainLooper());
            for (int style : new int[]{2, 0, 1}) {
                Bundle options = LyricsStudio.read(a);
                options.putInt("style", style);
                options.putInt("ink", 0xff98f7de);
                options.putLong("duration", 12000);
                long[] elapsed = {0};
                int[] reads = {0};
                boolean[] active = {true};
                View stage = LyricsStudio.engine(a, options, rows, () -> {
                    reads[0]++;
                    return elapsed[0];
                }, () -> active[0], t -> elapsed[0] = t);
                assertNotNull("Missing engine " + style, stage);
                root.addView(stage, -1, -1);
                Bitmap bitmap = Bitmap.createBitmap(405, 640, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                for (int i = 0; i < 12; i++) {
                    elapsed[0] = i * 400L;
                    if (i == 8) active[0] = false;
                    looper.idleFor(Duration.ofMillis(48));
                    root.measure(View.MeasureSpec.EXACTLY | 405, View.MeasureSpec.EXACTLY | 640);
                    root.layout(0, 0, 405, 640);
                    root.draw(canvas);
                }
                // ContinuousLine prepares native glyph outlines off the UI
                // thread. Allow that worker real time while advancing VSYNC.
                long until = System.nanoTime() + Duration.ofSeconds(12).toNanos();
                while (reads[0] <= 1 && System.nanoTime() < until) {
                    Thread.sleep(16);
                    looper.idleFor(Duration.ofMillis(25));
                    root.draw(canvas);
                }
                assertTrue("Renderer did not read playback time " + style, reads[0] > 1);
                String directory = System.getenv("JOI_CAPTURES");
                if (directory != null) try (var out = new FileOutputStream(directory + "/lyrics-" + style + ".png")) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                bitmap.recycle();
                root.removeView(stage);
                looper.idleFor(Duration.ofMillis(100));
                int detached = reads[0];
                looper.idleFor(Duration.ofMillis(600));
                assertEquals("Detached stage still polling " + style, detached, reads[0]);
            }
        }
    }
}
