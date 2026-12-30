package com.newtube.mobile.ui.playback;

import static org.junit.Assert.*;

import android.os.Bundle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class LyricStageTest {
    @Test public void preservesProviderTimeAndTranslationWithoutFetchingAnotherCopy() {
        Lyrics lyrics = new Lyrics("Title", "Artist", Arrays.asList("red blue", "", "green"),
                new long[]{70, 1600, 2000}, "local");
        lyrics.words = new Lyrics.Word[][]{{new Lyrics.Word(70, 700, 0, 3),
                new Lyrics.Word(720, 1400, 4, 8)}, null, null};
        lyrics.keepTranslation("fr", Arrays.asList("red blue", "green"), new String[]{"rouge bleu", "vert"});
        List<Bundle> rows = LyricStage.rows(lyrics, true, "fr");
        assertEquals(2, rows.size());
        assertEquals(70L, rows.get(0).getLong("start"));
        assertEquals("red blue", rows.get(0).getString("text"));
        assertEquals("rouge bleu", rows.get(0).getString("gloss"));
        assertArrayEquals(new long[]{70, 700, 0, 3, 720, 1400, 4, 8}, rows.get(0).getLongArray("words"));
        assertEquals(2000L, rows.get(1).getLong("start"));
        assertEquals("vert", rows.get(1).getString("gloss"));
        rows = LyricStage.rows(lyrics, false, "hi");
        assertNull(rows.get(0).getLongArray("words"));
        assertNull(rows.get(0).getString("gloss"));
        assertFalse(lyrics.translated("hi"));
    }

    @Test public void verseReceivesOnePausePerGapAndTheOriginalCueTimes() {
        Lyrics source = new Lyrics("", "", Arrays.asList("A", "B", "C"),
                new long[]{100L, 9500L, 12500L}, "file");
        source.breaks = new long[]{13000, 9500, 3200, 100, 2000, 2000};
        List<Bundle> rows = LyricStage.withBreaks(LyricStage.rows(source, false, null), source.breaks);
        assertEquals(5, rows.size());
        assertEquals(100L, rows.get(0).getLong("start"));
        assertEquals(2000L, rows.get(1).getLong("start"));
        assertEquals("", rows.get(1).getString("text"));
        assertEquals("B", rows.get(2).getString("text"));
        assertEquals(12500L, rows.get(3).getLong("start"));
        assertEquals(13000L, rows.get(4).getLong("start"));
        assertEquals(13000L, source.breaks[0]);
    }

    @Test public void malformedTimingIsNeverPassedToComposables() {
        List<String> source = Arrays.asList("alpha", "beta");
        for (long[] times : new long[][]{null, {3}, {-1, 0}, {2, 1}, {1, Long.MAX_VALUE}}) {
            Lyrics lyrics = new Lyrics("", "", source, times, "test");
            assertTrue(LyricStage.rows(lyrics, true, null).isEmpty());
        }
        Lyrics excessive = new Lyrics("", "", Collections.nCopies(1201, "a"), new long[1201], "test");
        assertTrue(LyricStage.rows(excessive, true, "").isEmpty());
        Lyrics text = new Lyrics("", "", Collections.singletonList("a🌎b"), new long[]{0}, "test");
        for (Lyrics.Word w : new Lyrics.Word[]{new Lyrics.Word(0,1,1,2), new Lyrics.Word(0,1,0,7),
                new Lyrics.Word(2,2,0,1), new Lyrics.Word(-1,3,0,1), null}) {
            text.words = new Lyrics.Word[][]{{w}};
            Bundle row = LyricStage.rows(text, true, null).get(0);
            assertNull(row.getLongArray("words"));
            assertEquals("a🌎b", row.getString("text"));
        }
    }

    @Test public void successiveSongsAndWordTogglesDoNotShareMutableTimingData() {
        long[] times = new long[240];
        List<String> lines = Collections.nCopies(times.length, "sample");
        Lyrics song = new Lyrics("", "", lines, times, "local");
        song.words = new Lyrics.Word[times.length][];
        for (int i = 0; i < times.length; i++) {
            times[i] = i * 1_000L;
            song.words[i] = new Lyrics.Word[]{new Lyrics.Word(times[i], times[i] + 850, 0, 6)};
        }
        for (int pass = 0; pass < 80; pass++) {
            boolean enabled = (pass & 1) == 0;
            List<Bundle> rows = LyricStage.rows(song, enabled, null);
            assertEquals(240, rows.size());
            for (int i = 0; i < rows.size(); i++) {
                assertEquals(times[i], rows.get(i).getLong("start"));
                if (!enabled) assertNull(rows.get(i).getLongArray("words"));
                else {
                    long[] marks = rows.get(i).getLongArray("words");
                    assertEquals(times[i], marks[0]);
                    marks[0] = -1;
                }
            }
        }
    }
}
