package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import java.util.Locale;

/** Settings and colours shared between the album, mini-player and now-playing screen. */
public final class Joi {
    private Joi() {}

    public enum Option {
        ENABLE("Joi interface", "Switch back to the original MeeTune layout at any time.", true),
        ALBUM("Album pages", "Use the artwork layout for albums and playlists.", true),
        COVER("Album cover", 0, "Edge to edge", "Rounded card"),
        CROP("Artwork focus", 1, "Top", "Centre", "Bottom"),
        RIBBON("Artwork strip", 0, "Shards", "Panorama", "Slant", "Off"),
        SIZE("Strip width", 1, "Compact", "Original", "Wide"),
        SPEED("Animation speed", 1, "Slow", "Normal", "Fast"),
        MOTION("Animate artwork", "Move static covers and reveal the detail strip.", true),
        VIDEO("Video covers", "Play a selected album loop silently. Hold a cover to change it.", true),
        TITLE("Album title", "Show the title alongside the artwork detail.", false),
        BADGES("Metadata chips", "Show release type, year and other available tags.", true),
        CREDITS("Artist and details", "Show the artist, date and track information.", true),
        SOURCE("Music and Library", "Jump to the track list or your library.", true),
        DOCK("Floating navigation", "Place the glass controls above the mini-player.", true),
        SCROLL("Scrolling titles", "Move long text across the mini-player and the new player.", true),
        PLAYER("Now Playing", "Use the Joi transport and lyrics layout in portrait.", true),
        SHARED("Use album artwork", "Carry your chosen photo or video into Now Playing and the mini-player.", true),
        FORMAT("Audio details", "Show the actual sample rate and codec when available.", true),
        OUTPUT("Audio output", "Show the output or Cast control in the bottom bar.", true),
        HEART("Favourite and add", "Show a star and playlist button next to the song.", true),
        MODES("Shuffle and repeat", "Show playback modes alongside the transport.", true),
        LYRICS("Lyrics size", 1, "Compact", "Original", "Large"),
        TYPE("Typeface", 0, "Rounded", "System", "Monospace", "Serif"),
        COLOUR("Colour palette", 0, "Match cover", "Ocean", "Scarlet", "Lemon", "Midnight", "Orchid"),
        GLASS("Glass opacity", 1, "Light", "Original", "Strong"),
        CONTRAST("High contrast", "Deepen the background and strengthen labels.", false),
        HAPTIC("Touch feedback", "Follow the system haptics setting for new controls.", true);

        public final String title, note;
        public final String[] labels;
        final int initial;
        Option(String title, String note, boolean on) {
            this.title = title;
            this.note = note;
            initial = on ? 1 : 0;
            labels = null;
        }
        Option(String title, int initial, String... labels) {
            this.title = title;
            this.labels = labels;
            this.initial = initial;
            note = null;
        }
        String key() { return "joi_" + name().toLowerCase(Locale.ROOT); }
        public int value(Context c) {
            int n = MeeTune.prefs(c).getInt(key(), initial);
            return n < 0 || n >= (labels == null ? 2 : labels.length) ? initial : n;
        }
        public boolean on(Context c) { return value(c) != 0; }
        void set(Context c, int value) { MeeTune.prefs(c).edit().putInt(key(), value).apply(); }
    }

    public static boolean enabled(Context c, Option feature) {
        return Option.ENABLE.on(c) && feature.on(c);
    }

    static void reset(Context c) {
        SharedPreferences.Editor editor = MeeTune.prefs(c).edit();
        for (Option o : Option.values()) editor.remove(o.key());
        editor.apply();
    }

    static String look(Context c) {
        StringBuilder key = new StringBuilder("|joi");
        for (Option o : Option.values()) key.append(o.value(c));
        return key.append('/').append(MeeTune.prefs(c).getLong("joi_revision", 0)).toString();
    }

    private static String page(Context c, String videoId) {
        if (!enabled(c, Option.PLAYER) || !Option.SHARED.on(c) || videoId == null) return null;
        MusicApi.Item item = MeeTune.known(videoId);
        return item == null ? null : item.artworkPage != null ? item.artworkPage : item.albumId;
    }

    public static String cover(Context c, String videoId) {
        String id = page(c, videoId);
        return id == null ? null : MeeTune.prefs(c).getString("joi_cover:" + id, null);
    }

    public static MeeTuneCanvas.Clip loop(Context c, String videoId) {
        String id = page(c, videoId);
        String uri = cover(c, videoId);
        return uri != null && Option.VIDEO.on(c) && MeeTune.prefs(c).getBoolean("joi_video:" + id, false)
                ? new MeeTuneCanvas.Clip(uri, 0, 0) : null;
    }

    public static boolean animate(Context c) {
        return Option.MOTION.on(c) && (android.os.Build.VERSION.SDK_INT < 26
                || android.animation.ValueAnimator.areAnimatorsEnabled());
    }

    public static int dp(Context c, float units) {
        return Math.round(units * c.getResources().getDisplayMetrics().density);
    }

    public static int alpha(int colour, int a) {
        return (colour & 0xffffff) | (a << 24);
    }

    public static final class Palette {
        public final int base, ink, detail, accent, glass, line, selected;
        public Palette(Context c, int sample) {
            int[] fixed = {0, 0xff0b55b8, 0xffa3020b, 0xfff8fa48, 0xff10152a, 0xff532a91};
            int theme = Option.COLOUR.value(c);
            float[] hue = new float[3];
            Color.colorToHSV(sample, hue);
            // Cyan skies need a deeper blue wash for white controls to remain readable.
            if (hue[0] >= 183 && hue[0] < 212) hue[0] = 212;
            boolean light = hue[0] > 41 && hue[0] < 76;
            int auto = hue[1] < .16f ? fixed[4] : Color.HSVToColor(new float[]{
                    hue[0], light ? .69f : .93f, light ? .99f : hue[0] < 15 || hue[0] > 340 ? .65f : .70f});
            int tone = theme == 0 ? auto : fixed[theme];
            boolean contrast = Option.CONTRAST.on(c);
            if (contrast) tone = ColorUtils.blendARGB(tone, Color.BLACK, .58f);
            else if (Option.COVER.value(c) == 1) tone = ColorUtils.blendARGB(tone, 0xff090d19, .57f);
            base = tone;
            boolean bright = ColorUtils.calculateContrast(Color.WHITE, base) < 4.5;
            ink = !bright ? Color.WHITE :
                    ColorUtils.calculateContrast(0xff07192d, base) >= 4.5 ? 0xff07192d : Color.BLACK;
            int secondary = ColorUtils.blendARGB(ink, base, contrast ? .04f : .21f);
            detail = ColorUtils.calculateContrast(secondary, base) >= 4.5 ? secondary : ink;
            accent = bright ? 0xff06355b : contrast ? ink : ColorUtils.blendARGB(ink, sample, .19f);
            int strength = new int[]{23, 44, 84}[Option.GLASS.value(c)];
            glass = alpha(Color.WHITE, strength);
            line = alpha(ink, contrast ? 138 : 61);
            selected = alpha(ink, bright ? 39 : 63);
        }
        public GradientDrawable pill(Context c, boolean active) {
            int colour = active ? ink : glass;
            GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{active ? ink : alpha(Color.WHITE, Math.min(255, Color.alpha(glass) + 13)), colour});
            shape.setCornerRadius(dp(c, 64));
            shape.setStroke(Math.max(1, dp(c, .65f)), line);
            return shape;
        }
    }

    public static TextView label(Context c, float size, boolean bold) {
        TextView t = new TextView(c);
        String[] fonts = {"sans-serif-medium", "sans-serif", "monospace", "serif"};
        t.setTypeface(Typeface.create(fonts[Option.TYPE.value(c)], bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setTextSize(size);
        t.setIncludeFontPadding(false);
        t.setMaxLines(1);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    public static void marquee(TextView text) {
        boolean on = Option.SCROLL.on(text.getContext()) && animate(text.getContext());
        text.setSingleLine(true);
        text.setEllipsize(on ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
        text.setMarqueeRepeatLimit(-1);
        text.setSelected(on);
    }

    public static void feedback(View view) {
        if (Option.HAPTIC.on(view.getContext())) com.newtube.mobile.ui.common.Haptics.click(view);
        if (animate(view.getContext())) com.newtube.mobile.ui.common.Motion.pop(view);
    }

    public static void repeat(Context c) {
        int current = MeeTune.playMode(c);
        int[] modes = MeeTune.PLAY_MODES;
        MeeTune.prefs(c).edit().putInt("play_mode", current == modes[2] ? modes[3]
                : current == modes[3] ? modes[0] : modes[2]).apply();
    }

    public static void add(android.app.Activity activity, com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video) {
        if (video != null) MeeTuneLibrary.addSheet(activity, MeeTune.item(video));
    }
}
