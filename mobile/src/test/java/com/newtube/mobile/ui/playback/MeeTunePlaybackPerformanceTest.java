package com.newtube.mobile.ui.playback;

import static org.junit.Assert.*;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MeeTunePlaybackPerformanceTest {
    @Test public void rapidPauseAndResumeKeepOnlyOnePendingPulse() {
        class Probe extends ImageView {
            int pending;
            Probe() { super(RuntimeEnvironment.getApplication()); }
            @Override public void postOnAnimation(Runnable action) {
                if (action instanceof MeeTunePulse) pending++;
                else super.postOnAnimation(action);
            }
            @Override public boolean removeCallbacks(Runnable action) {
                if (!(action instanceof MeeTunePulse)) return super.removeCallbacks(action);
                pending--;
                return true;
            }
        }
        Probe bg = new Probe();
        MeeTunePulse pulse = new MeeTunePulse(bg);
        for (int i = 0; i < 1000; i++) {
            pulse.setRunning(true);
            pulse.setRunning(false);
        }
        assertEquals(1, bg.pending);
        pulse.stop();
        pulse.stop();
        assertEquals(0, bg.pending);
        pulse.setRunning(true);
        assertEquals(1, bg.pending);
        pulse.stop();
    }

    @Test public void timedLookupsFollowBackwardSeeksAndSimultaneousLyrics() {
        long[] times = new long[1200];
        for (int i = 0; i < times.length; i++) times[i] = i / 2 * 500L;
        Lyrics lyrics = new Lyrics("", "", Collections.nCopies(times.length, "row"), times, "");
        for (int i = 0; i < 100_000; i++) {
            long at = (i * 17681L) % 305000 - 1000;
            int expected = at < 0 ? -1 : Math.min(1199, (int)(at / 500) * 2 + 1);
            assertEquals(expected, lyrics.lineAt(at));
        }
        Lyrics unordered = new Lyrics("", "", Arrays.asList("a","b","c"), new long[]{4, 12, 6}, "");
        assertEquals(0, unordered.lineAt(7));
        assertEquals(2, unordered.lineAt(12));
    }

    @Test public void karaokeReusesOneBufferWhilePlayingAndSeeking() {
        Lyrics lyrics = new Lyrics("", "", Collections.singletonList("red blue"), new long[]{0}, "");
        lyrics.words = new Lyrics.Word[][]{{new Lyrics.Word(0, 300, 0, 3), new Lyrics.Word(300, 700, 4, 8)}};
        TextView view = new TextView(RuntimeEnvironment.getApplication());
        view.setText("red blue");
        Lyrics.Highlight highlight = new Lyrics.Highlight();
        assertTrue(highlight.apply(view, lyrics, 0, 0, Color.WHITE));
        Spanned buffer = (Spanned)view.getText();
        for (int i = 0; i < 1200; i++) {
            long now = (i % 100) * 10L;
            assertTrue(highlight.apply(view, lyrics, 0, now, Color.WHITE));
            assertSame(buffer, view.getText());
            ForegroundColorSpan[] spans = buffer.getSpans(0, buffer.length(), ForegroundColorSpan.class);
            assertEquals(now < 300 ? 1 : 2, spans.length);
            for (ForegroundColorSpan span : spans) {
                int from = buffer.getSpanStart(span);
                assertEquals(from + lyrics.words[0][from == 0 ? 0 : 1].lit(now), buffer.getSpanEnd(span));
            }
        }
        view.setText("red blue\nrouge bleu");
        assertTrue(highlight.apply(view, lyrics, 0, 50, Color.CYAN));
        assertNotSame(buffer, view.getText());
        assertEquals("red blue\nrouge bleu", view.getText().toString());
        Spanned translated = (Spanned)view.getText();
        assertEquals(1, translated.getSpans(9, 18, ForegroundColorSpan.class).length);
    }

    @Test public void hiddenLyricsAndRetiredSkinsStopPlaybackWork() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            long[] position = {1500};
            var controls = (MeeTunePlayerSkin.Controls) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{MeeTunePlayerSkin.Controls.class}, (instance, method, args) -> {
                switch (method.getName()) {
                    case "position": return position[0];
                    case "duration": return 180000L;
                    case "playing": case "live": case "hasComments": case "liked": return false;
                    case "related": return Collections.emptyList();
                    case "seek": position[0] = (long)args[0]; break;
                }
                return null;
            });
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent, controls);
            skin.show();
            long[] times = new long[80];
            for (int i = 0; i < times.length; i++) times[i] = i * 1000L;
            Lyrics lyrics = new Lyrics("", "", Collections.nCopies(times.length, "row"), times, "");
            ReflectionHelpers.setField(skin, "mLyrics", lyrics);
            ReflectionHelpers.callInstanceMethod(skin,"showLyrics");
            ViewGroup lines = parent.findViewById(R.id.meetune_player_lyrics_lines);
            assertEquals(0, lines.getChildCount());
            ReflectionHelpers.callInstanceMethod(skin, "setMode", ReflectionHelpers.ClassParameter.from(int.class, 1));
            assertEquals(80, lines.getChildCount());
            skin.setLyricsOffset(350);
            assertTrue(lines.getChildAt(5).performClick());
            assertEquals(4650L, position[0]);
            TextView first = (TextView) lines.getChildAt(0);
            ReflectionHelpers.callInstanceMethod(skin, "setMode", ReflectionHelpers.ClassParameter.from(int.class, 0));
            position[0] = 12000;
            ReflectionHelpers.callInstanceMethod(skin, "setMode", ReflectionHelpers.ClassParameter.from(int.class, 1));
            ReflectionHelpers.callInstanceMethod(skin, "followLyrics",
                    ReflectionHelpers.ClassParameter.from(long.class, position[0]));
            assertEquals(80, lines.getChildCount());
            assertSame(first, lines.getChildAt(0));
            assertTrue(lines.getChildAt(15).performClick());
            assertEquals(14650L, position[0]);
            Object callbacks = ReflectionHelpers.getField(skin, "mDrawCallbacks");
            for (int i = 0; i < 8; i++) {
                assertNotNull(ReflectionHelpers.getField(callbacks, "observer"));
                skin.hide();
                assertNull(ReflectionHelpers.getField(callbacks, "observer"));
                skin.show();
            }
            skin.release();
            assertNull(ReflectionHelpers.getField(callbacks, "observer"));
        }
    }

    @Test public void ambientUsesASeparateSmallBufferAcrossAspectRatios() {
        Bitmap input = Bitmap.createBitmap(64,36,Bitmap.Config.ARGB_8888);
        input.eraseColor(Color.BLUE);
        for (int h : new int[]{36,72,156,180}) {
            Bitmap result = MeeTuneVideoAmbient.prepare(input, h);
            assertEquals(72, result.getWidth());
            assertEquals(h, result.getHeight());
            assertEquals(Color.BLUE, result.getPixel(36,h/2));
            assertNotSame(input, result);
            assertFalse(input.isRecycled());
            result.recycle();
        }
        input.recycle();
    }
}
