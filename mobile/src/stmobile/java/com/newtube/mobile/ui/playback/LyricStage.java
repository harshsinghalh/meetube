package com.newtube.mobile.ui.playback;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import com.newtube.mobile.ui.meetune.LyricsStudio;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** Timed provider data for the optional AETHER renderers. Keep the host's plain-text fallback
 * for malformed data and oversized files, with no second lookup for the same song. */
final class LyricStage {
    private LyricStage() {}

    static View create(Context context, Bundle look, Lyrics lyrics, String translation, int ink,
                       long duration, LongSupplier position, BooleanSupplier playing, LongConsumer seek) {
        if (look.getInt("style", LyricsStudio.CLASSIC) == LyricsStudio.CLASSIC) return null;
        List<Bundle> rows = rows(lyrics, look.getBoolean("word", true), translation);
        if (rows.isEmpty()) return null;
        if (look.getInt("style") == LyricsStudio.VERSE) rows = withBreaks(rows, lyrics.breaks);
        Bundle options = new Bundle(look);
        if (options.getInt("ink") == 0) options.putInt("ink", ink);
        options.putLong("duration", duration);
        return LyricsStudio.engine(context, options, rows, position, playing, seek);
    }

    static List<Bundle> rows(Lyrics lyrics, boolean words, String language) {
        if (lyrics == null || lyrics.times == null || lyrics.times.length != lyrics.lines.size()
                || lyrics.times.length > 1200) return Collections.emptyList();
        boolean translated = language != null && !language.isEmpty() && lyrics.translated(language);
        List<Bundle> result = new ArrayList<>(lyrics.times.length);
        int count = 0;
        long previous = 0;
        for (int i = 0; i < lyrics.times.length; i++) {
            long time = lyrics.times[i];
            String text = lyrics.lines.get(i);
            if (time < previous || time > 86_400_000L || text == null || text.length() > 512
                    || (count += text.length()) > 48_000) return Collections.emptyList();
            previous = time;
            if (text.trim().isEmpty()) continue;
            Bundle row = new Bundle();
            row.putLong("start", time);
            row.putString("text", text);
            if (translated) {
                String gloss = lyrics.translation(i, language);
                if (gloss != null && gloss.length() <= 1024) row.putString("gloss", gloss);
            }
            if (words && lyrics.words != null && i < lyrics.words.length) {
                long[] marks = timings(text, lyrics.words[i]);
                if (marks != null) row.putLongArray("words", marks);
            }
            result.add(row);
        }
        return result;
    }

    /** LRC bare stamps and TTML pauses are separate from the text in MeeTune. Verse expects
     * a blank row at the start of each gap. Never move a timed line to make room for a gap. */
    static List<Bundle> withBreaks(List<Bundle> rows, long[] breaks) {
        if (rows.isEmpty() || breaks.length == 0 || breaks.length > 1200) return rows;
        long[] pauses = breaks.clone();
        java.util.Arrays.sort(pauses);
        List<Bundle> merged = new ArrayList<>(rows.size() + pauses.length);
        int i = 0;
        long last = -1;
        for (Bundle row : rows) {
            long next = row.getLong("start");
            while (i < pauses.length && pauses[i] <= last) i++;
            if (last >= 0 && i < pauses.length && pauses[i] < next) merged.add(breakAt(pauses[i]));
            merged.add(row);
            last = next;
        }
        while (i < pauses.length && pauses[i] <= last) i++;
        if (i < pauses.length && pauses[i] <= 86_400_000L) merged.add(breakAt(pauses[i]));
        return merged;
    }

    private static Bundle breakAt(long time) {
        Bundle gap = new Bundle();
        gap.putLong("start", time);
        gap.putString("text", "");
        return gap;
    }

    private static long[] timings(String text, Lyrics.Word[] words) {
        if (words == null || words.length == 0 || words.length > text.length()) return null;
        long[] result = new long[words.length * 4];
        int p = 0, offset = 0;
        long at = 0;
        for (Lyrics.Word w : words) {
            if (w == null || w.at < at || w.at >= w.end || w.end > 86_400_000L
                    || w.from < offset || w.from >= w.to || w.to > text.length()
                    || Character.isLowSurrogate(text.charAt(w.from))
                    || Character.isHighSurrogate(text.charAt(w.to - 1))) return null;
            result[p++] = at = w.at;
            result[p++] = w.end;
            result[p++] = w.from;
            result[p++] = offset = w.to;
        }
        return result;
    }
}
