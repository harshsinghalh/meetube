package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.widget.NestedScrollView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.Haptics;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** One draft and one playback clock. AETHER remains independent until the user links it. */
public final class LyricsStudio {
    public static final int CLASSIC = -1, STARS = 0, LINE = 1, VERSE = 2;
    private static final int[] STYLES = {CLASSIC, VERSE, STARS, LINE};
    private static final int[] SIZES = {85, 100, 115, 130};
    private static final int[] INKS = {0, Color.WHITE, 0xff98f7de, 0xffffb6cd, 0xffffd792};
    private static final String[] SAMPLE = {"Blue hour", "Lights on the water", "After the rain", "A quiet city"};
    private static final String ENGINE = "app.aether.ui.lyrics.LightingLyrics";

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("lighting.lyric.look", Context.MODE_PRIVATE);
    }

    private static int index(int[] values, int v, int fallback) {
        for (int i = 0; i < values.length; i++) if (values[i] == v) return i;
        return fallback;
    }

    public static Bundle read(Context c) {
        SharedPreferences p = prefs(c);
        Bundle out = new Bundle();
        out.putInt("style", STYLES[index(STYLES, p.getInt("style", CLASSIC), 0)]);
        out.putInt("scale", SIZES[index(SIZES, p.getInt("scale", 100), 1)]);
        out.putInt("ink", INKS[index(INKS, p.getInt("ink", 0), 0)]);
        out.putBoolean("center", p.getBoolean("center", false));
        out.putBoolean("bloom", p.getBoolean("bloom", true));
        out.putBoolean("reduced", p.getBoolean("reduced", false));
        out.putBoolean("word", MeeTune.wordLyrics(c));
        out.putBoolean("roman", MeeTune.romanizedLyrics(c));
        out.putBoolean("latin", p.getBoolean("latin", false));
        if (p.getBoolean("linked", false)) {
            // Read through the pinned source's settings file. No AETHER service or database startup.
            SharedPreferences aether = c.getSharedPreferences("aether", Context.MODE_PRIVATE);
            out.putBoolean("linked", true);
            out.putInt("style", Math.max(0, Math.min(2, aether.getInt("lyrics_style", out.getInt("style")))));
            out.putBoolean("latin", aether.getBoolean("latin_first", out.getBoolean("latin")));
        }
        return out;
    }

    static boolean linked(Context c) {
        return prefs(c).getBoolean("linked", false);
    }

    static boolean save(Context c, Bundle draft) {
        int style = draft.getInt("style", CLASSIC);
        boolean link = draft.getBoolean("linked") && style >= STARS && style <= VERSE;
        if (link) {
            // Deliberately supply only lyrics settings. A stale draft cannot reset the queue,
            // full-screen flag, crossfade or the global motion preference.
            Bundle patch = new Bundle();
            patch.putInt("style", style);
            patch.putBoolean("roman", draft.getBoolean("roman"));
            patch.putBoolean("latin", draft.getBoolean("latin"));
            if (AetherMode.settings(c, patch) == null) return false;
        }
        prefs(c).edit().putBoolean("linked", link).putInt("style", style)
                .putInt("scale", draft.getInt("scale", 100)).putInt("ink", draft.getInt("ink"))
                .putBoolean("bloom", draft.getBoolean("bloom", true)).putBoolean("center", draft.getBoolean("center"))
                .putBoolean("reduced", draft.getBoolean("reduced")).putBoolean("latin", draft.getBoolean("latin")).apply();
        MeeTune.prefs(c).edit().putBoolean("romanized_lyrics", draft.getBoolean("roman"))
                .putBoolean("word_lyrics", draft.getBoolean("word", true)).apply();
        return true;
    }

    /** The optional complete build includes the original Compose renderers. */
    public static View engine(Context c, Bundle look, List<Bundle> rows, LongSupplier position,
                              BooleanSupplier playing, LongConsumer seek) {
        if (look.getInt("style", CLASSIC) == CLASSIC || rows.isEmpty() || android.os.Build.VERSION.SDK_INT < 29) return null;
        try {
            return (View) Class.forName(ENGINE).getMethod("mount", Context.class, Bundle.class, List.class,
                    LongSupplier.class, BooleanSupplier.class, LongConsumer.class)
                    .invoke(null, c, look, rows, position, playing, seek);
        } catch (ReflectiveOperationException | LinkageError failure) {
            android.util.Log.w("LyricsStudio", "Using classic lyrics", failure);
            return null;
        }
    }

    public static void show(Activity owner, Runnable onApply) {
        if (!owner.isFinishing() && !owner.isDestroyed()) new LyricsStudio(owner).open(onApply);
    }

    private final Activity owner;
    private final Bundle draft;
    private final HableViews ui;
    private final boolean installed;
    private final FrameLayout preview;
    private final TextView detail;
    private HableViews.Choices styles;
    private LinearLayout type;
    private Switch latin, glow, link, words;
    private final long[] start = {SystemClock.uptimeMillis()};
    private LinearLayout classicRows;
    private int displayedStyle = Integer.MIN_VALUE;
    private boolean pendingPreview;
    private final Runnable updatePreview = this::drawLatestPreview;

    private void drawLatestPreview() {
        pendingPreview = false;
        if (preview.isAttachedToWindow()) renderPreview();
    }

    private LyricsStudio(Activity activity) {
        owner = activity;
        draft = read(activity);
        installed = AetherMode.installed(activity);
        if (!installed) draft.putInt("style", CLASSIC);
        ui = new HableViews(activity, new GlassTheme(GlassTheme.AMOLED, Glass.isSolid(), true, 1), true);
        preview = new FrameLayout(activity);
        preview.setBackground(ui.pane(25, true));
        preview.setClipToOutline(true);
        detail = ui.text("", 13, ui.theme.secondary);
        detail.setLineSpacing(dp(2), 1f);
        detail.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    private int dp(int n) { return Math.round(n * owner.getResources().getDisplayMetrics().density); }

    private HableViews.Choices choice(LinearLayout container, String[] labels, int selected, Consumer<Integer> select) {
        HableViews.Choices row = ui.choices(labels, () -> {}, i -> { select.accept(i); render(); });
        row.select(selected);
        ui.add(container, row, 8);
        return row;
    }

    private Switch toggle(LinearLayout group, String label, String key) {
        Switch control = ui.switchControl(label, draft.getBoolean(key), checked -> {
            draft.putBoolean(key, checked);
            if ("linked".equals(key) && checked && draft.getInt("style") == CLASSIC) {
                Bundle aether = AetherMode.settings(owner, null);
                int style = aether == null ? VERSE : aether.getInt("style", VERSE);
                draft.putInt("style", style);
                styles.select(index(STYLES, style, 1));
            }
            // A link preference alone changes no pixels in the renderer.
            if (!"linked".equals(key) || draft.getInt("style") != displayedStyle) render();
        });
        ui.add(group, control, 0);
        return control;
    }

    private void open(Runnable onApply) {
        BottomSheetDialog sheet = Haptics.watch(new BottomSheetDialog(owner));
        LinearLayout page = ui.box(true);
        page.setBackground(ui.pane(32, true));
        page.setPadding(dp(16), dp(14), dp(16), dp(12));
        LinearLayout top = ui.box(false);
        TextView title = ui.text("Lyrics studio", 22, ui.theme.ink);
        title.setTypeface(ui.strong);
        ui.weight(top, title, 3);
        top.addView(ui.button("Cancel", sheet::dismiss));
        TextView done = ui.button("Done", () -> {
            if (!save(owner, draft)) {
                Toast.makeText(owner, "Couldn’t link AETHER. Turn linking off to save locally.", Toast.LENGTH_LONG).show();
                return;
            }
            sheet.dismiss();
            if (onApply != null && !owner.isDestroyed() && !owner.isFinishing()) onApply.run();
        });
        done.setSelected(true);
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-2, -2);
        action.setMarginStart(dp(8));
        top.addView(done, action);
        ui.add(page, top, 0);

        NestedScrollView scroll = new NestedScrollView(owner);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = ui.box(true);
        scroll.addView(body, new FrameLayout.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1f));
        body.setPadding(0, dp(14), 0, dp(16));
        body.addView(preview, new LinearLayout.LayoutParams(-1, dp(186)));
        if (installed) {
            styles = choice(body, new String[]{"Classic", "Verse", "Stars", "Line"},
                    index(STYLES, draft.getInt("style"), 0), i -> {
                        draft.putInt("style", STYLES[i]);
                        if (STYLES[i] == CLASSIC) link.setChecked(false);
                    });
        }
        ui.add(body, detail, 12);
        type = ui.box(true);
        ui.add(body, type, 0);
        ui.add(type, ui.text("Text size", 15, ui.theme.ink), 20);
        choice(type, new String[]{"85%", "100%", "115%", "130%"}, index(SIZES, draft.getInt("scale"), 1),
                i -> draft.putInt("scale", SIZES[i]));
        ui.add(type, ui.text("Active line", 15, ui.theme.ink), 14);
        choice(type, new String[]{"Auto", "Pearl", "Mint", "Rose", "Gold"},
                index(INKS, draft.getInt("ink"), 0), i -> draft.putInt("ink", INKS[i]));
        toggle(type, "Center lyrics", "center");
        words = toggle(body, "Highlight timed words", "word");
        glow = toggle(body, "Verse bloom and depth", "bloom");
        toggle(body, "Reduce motion", "reduced");
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            toggle(body, "Words in Latin letters", "roman");
            latin = toggle(body, "Latin letters first", "latin");
        }
        if (installed) {
            link = toggle(body, "Link with AETHER", "linked");
            ui.add(body, ui.text("Share the animation, Latin lettering and Verse appearance. Classic keeps AETHER separate.",
                    13, ui.theme.secondary), 2);
        }
        ui.add(body, ui.text("MeeTube and MeeTune use the same look. Untimed lyrics stay readable in Classic.",
                13, ui.theme.secondary), 14);
        render();
        sheet.setContentView(page);
        sheet.setOnShowListener(d -> {
            sheet.getBehavior().setSkipCollapsed(true);
            sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        });
        sheet.setOnDismissListener(d -> {
            preview.removeCallbacks(updatePreview);
            pendingPreview = false;
        });
        sheet.show();
    }

    private void render() {
        int style = draft.getInt("style", CLASSIC);
        boolean prose = style == CLASSIC || style == VERSE;
        type.setVisibility(prose ? View.VISIBLE : View.GONE);
        words.setVisibility(prose ? View.VISIBLE : View.GONE);
        glow.setVisibility(style == VERSE && android.os.Build.VERSION.SDK_INT >= 31 && !draft.getBoolean("reduced")
                ? View.VISIBLE : View.GONE);
        if (latin != null) latin.setVisibility(style == VERSE && draft.getBoolean("roman") ? View.VISIBLE : View.GONE);
        if (style != displayedStyle) {
            displayedStyle = style;
            switch (style) {
                case STARS: detail.setText("Constellations moves between clusters of words as the song plays."); break;
                case LINE: detail.setText("Line traces the song as one continuous handwritten stroke."); break;
                case VERSE: detail.setText("Verse follows the singer. Tap a line to seek or scroll to read ahead."); break;
                default: detail.setText("Classic uses your lyrics font and animation. Auto follows the album in Joi.");
            }
        }
        if (style == CLASSIC || !preview.isAttachedToWindow()) {
            if (pendingPreview) {
                preview.removeCallbacks(updatePreview);
                pendingPreview = false;
            }
            renderPreview();
        } else if (!pendingPreview) {
            // Rapid option changes should mount just the final Compose renderer
            // for the frame. The preview clock survives each switch.
            pendingPreview = true;
            preview.postOnAnimation(updatePreview);
        }
    }

    private void renderPreview() {
        int ink = draft.getInt("ink");
        if (ink == 0) ink = Color.WHITE;
        View sample = null;
        if (draft.getInt("style", CLASSIC) != CLASSIC) {
            Bundle options = new Bundle(draft);
            options.putInt("ink", ink);
            options.putLong("duration", 12000);
            sample = engine(owner, options, samples(draft.getBoolean("word")),
                    () -> (SystemClock.uptimeMillis() - start[0]) % 12000,
                    () -> true, t -> start[0] = SystemClock.uptimeMillis() - t);
        }
        if (sample == null) {
            if (classicRows == null) {
                classicRows = ui.box(true);
                classicRows.setGravity(Gravity.CENTER_VERTICAL);
                classicRows.setPadding(dp(20), 0, dp(20), 0);
                android.graphics.Typeface font = MeeTune.lyricsTypeface(owner);
                for (int i = 0; i < 3; i++) {
                    TextView text = ui.text(SAMPLE[i], 21, i == 1 ? ink : 0x85ffffff);
                    text.setTypeface(font);
                    text.setSingleLine();
                    ui.add(classicRows, text, i == 0 ? 0 : 8);
                }
            }
            for (int i = 0; i < classicRows.getChildCount(); i++) {
                TextView text = (TextView)classicRows.getChildAt(i);
                text.setTextSize(21 * draft.getInt("scale") / 100);
                text.setGravity(draft.getBoolean("center") ? Gravity.CENTER : Gravity.START);
                if (i == 1 && text.getCurrentTextColor() != ink) text.setTextColor(ink);
            }
            sample = classicRows;
        }
        if (preview.getChildAt(0) == sample) return;
        preview.removeAllViews();
        preview.addView(sample, -1, -1);
    }

    private static List<Bundle> samples(boolean words) {
        List<Bundle> rows = new ArrayList<>();
        for (int i = 0; i < SAMPLE.length; i++) {
            Bundle row = new Bundle();
            String text = SAMPLE[i];
            row.putString("text", text);
            row.putLong("start", 3000L * i);
            if (words) {
                String[] parts = text.split(" ");
                long[] stamps = new long[parts.length * 4];
                int from = 0;
                for (int w = 0; w < parts.length; w++) {
                    stamps[4*w] = 3000L*i + 3000L*w / parts.length;
                    stamps[4*w + 1] = 3000L*i + 3000L*(w+1) / parts.length;
                    stamps[4*w + 2] = from;
                    stamps[4*w + 3] = from + parts[w].length();
                    from += parts[w].length() + 1;
                }
                row.putLongArray("words", stamps);
            }
            rows.add(row);
        }
        return rows;
    }
}
