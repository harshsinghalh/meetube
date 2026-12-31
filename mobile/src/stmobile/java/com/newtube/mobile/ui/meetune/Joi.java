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
        SYNC("High refresh rate", "Request the fastest display mode, including 120 Hz, outside Battery Saver.", true),
        EFFECT("Strip effects", 4, "Prism", "Speed lines", "Halo", "Off", "Cinematic", "Ink portraits", "Split panels"),
        CONTENT("Cinematic source", 0, "Playing video, then cover", "Cover only", "Original ink sequence"),
        SUBJECT("Subject cutout", 0, "People and illustrations", "People only", "Scenery only"),
        BACKDROP("Behind the subject",0,"Moving scene colors","Layered scene","Midnight"),
        FRAMING("Subject framing",0,"Eyes and face","Portrait","Upper body"),
        SAMPLING("Video sampling",1,"Eco · up to 5 fps","Balanced · up to 10 fps","Fast · up to 16 fps"),
        OUTLINE("Character rim light", "Trace the cutout with light sampled from this scene.", true),
        PORTRAITS("Illustrated eyes", "Include the original drawings in Ink portraits and the original ink sequence.", true),
        FRAGMENTS("Flying fragments", 1, "Light", "Original", "Intense"),
        SFX("Strip sound", "Play a short sound when the artwork strip is tapped.", true),
        TONE("Strip tap sound", 1, "Android touch", "Soft pop", "Bell"),
        STRIP_LOOP("Strip video", "Loop a selected local video silently inside the artwork strip.", true),
        TIMING("Panel transitions", 1, "Quick", "Balanced", "Relaxed", "Instant"),
        HOLD("Hold Home", 0, "Home, Library and Search", "Explore"),
        VIDEO("Video covers", "Play a selected album loop silently. Hold a cover to change it.", true),
        TITLE("Album title", "Show the title alongside the artwork detail.", false),
        BADGES("Metadata chips", "Show release type, year and other available tags.", true),
        CREDITS("Artist and details", "Show the artist, date and track information.", true),
        SOURCE("Music and Library", "Jump to the track list or your library.", true),
        DOCK("Floating navigation", "Place the glass controls above the mini-player.", true),
        BROWSE("Glass navigation across MeeTune", "Use the artwork dock on Home, Explore, Library and Search.", true),
        SCROLL("Scrolling titles", "Move long text across the mini-player and the new player.", true),
        PLAYER("Now Playing", "Use Joi when playing songs from anywhere in MeeTune.", true),
        START("Open songs in", 0, "Artwork and mini-player", "Full controls"),
        MINI_PROGRESS("Mini-player progress", "Show a slim playback line beneath the song.", true),
        MINI_SWIPE("Swipe between tracks", "Swipe left or right on the mini-player to change tracks.", true),
        ART_TAP("Tap artwork", 0, "Open full controls", "Show lyrics", "Show queue", "Do nothing"),
        ART_STYLE("Player artwork", 0, "Match album setting", "Edge to edge", "Rounded card"),
        AVATAR("Artist initials", "Show a monogram beside the artist credit.", true),
        WASH("Colour fade", 0, "Soft", "Deep", "Short"),
        TRANSPORT("Transport size", 1, "Compact", "Original", "Large"),
        SHARED("Use album artwork", "Carry your chosen photo or video into Now Playing and the mini-player.", true),
        FORMAT("Audio details", "Show the actual sample rate and codec when available.", true),
        OUTPUT("Audio output", "Show the output or Cast control in the bottom bar.", true),
        HEART("Favourite and add", "Show a star and playlist button next to the song.", true),
        MODES("Shuffle and repeat", "Show playback modes alongside the transport.", true),
        LETTERS("Lyrics typeface", 0, "Pixel", "MeeTune lyrics font", "Rounded", "Monospace"),
        VERSE("Space between lines", 1, "Close", "Original", "Wide"),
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
        // Artwork and transport views read these keys during animation frames.
        private final String preference = "joi_" + name().toLowerCase(Locale.ROOT);
        String key() { return preference; }
        public int value(Context c) {
            int n = MeeTune.prefs(c).getInt(key(), initial);
            return n < 0 || n >= (labels == null ? 2 : labels.length) ? initial : n;
        }
        public boolean on(Context c) { return value(c) != 0; }
        void set(Context c, int value) { MeeTune.prefs(c).edit().putInt(key(), value).apply(); }
    }

    /** Aurora opens on the timeline unless the listener already chose a Joi start page. */
    public static boolean startWithControls(Context c, boolean aurora) {
        return aurora && !MeeTune.prefs(c).contains(Option.START.key()) || Option.START.on(c);
    }

    public static boolean enabled(Context c, Option feature) {
        return Option.ENABLE.on(c) && feature.on(c);
    }

    /** Selecting a player explicitly takes precedence over a previously disabled master switch. */
    static void player(Context c, int layout) {
        SharedPreferences.Editor edit = MeeTune.prefs(c).edit().putInt(Option.PLAYER.key(), layout == 2 ? 0 : 1);
        if (layout != 2) edit.putInt(Option.ENABLE.key(), 1).putInt(Option.START.key(), layout);
        edit.apply();
    }

    public static boolean card(Context c) {
        int style = Option.ART_STYLE.value(c);
        return style == 0 ? Option.COVER.value(c) == 1 : style == 2;
    }

    /** The five cover looks. Preserve motion, contrast, text size and custom documents. */
    static void preset(Context c, int index) {
        int[] tones = {1, 3, 2, 1, 2};
        int[] strips = {0, 1, 2, 0, 2};
        if (index < 0 || index >= tones.length) return;
        SharedPreferences.Editor edit = MeeTune.prefs(c).edit();
        for (Option o : new Option[]{Option.ENABLE, Option.PLAYER, Option.ALBUM, Option.DOCK,
                Option.SOURCE, Option.CREDITS, Option.BADGES, Option.HEART, Option.MODES}) {
            edit.putInt(o.key(), 1);
        }
        edit.putInt(Option.START.key(), 0).putInt(Option.COVER.key(), index >= 3 ? 1 : 0)
                .putInt(Option.ART_STYLE.key(), 0).putInt(Option.RIBBON.key(), strips[index])
                .putInt(Option.COLOUR.key(), tones[index]).putInt(Option.SIZE.key(), index >= 3 ? 0 : 1)
                .apply();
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

    static final String GLOBAL_STRIP = "@default";

    static String stripKey(Context c, String page) {
        return page != null && MeeTune.prefs(c).contains("joi_strip:"+page) ? page : GLOBAL_STRIP;
    }

    static String page(Context c, String videoId) {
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

    public static void refresh(Context c, boolean active) {
        if (c instanceof android.app.Activity) {
            com.newtube.mobile.ui.common.HighRefresh.apply((android.app.Activity)c,
                    active && enabled(c, Option.SYNC) && animate(c));
        }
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
            this(c, sample, Option.COVER.value(c) == 1);
        }
        public Palette(Context c, int sample, boolean card) {
            this(c,sample,card,new JoiStyle());
        }
        public Palette(Context c, int sample, boolean card, JoiStyle style) {
            this(c, sample, card, style, 0);
        }
        public Palette(Context c, int sample, boolean card, JoiStyle style, int artworkShade) {
            int[] fixed = {0, 0xff0b55b8, 0xffa3020b, 0xfff8fa48, 0xff10152a, 0xff532a91};
            int theme = style.get("autoTone")==1 ? 0 : Option.COLOUR.value(c);
            float[] hue = new float[3];
            Color.colorToHSV(sample, hue);
            // Cyan skies need a deeper blue wash for white controls to remain readable.
            if (hue[0] >= 183 && hue[0] < 212) hue[0] = 212;
            boolean light = hue[0] > 41 && hue[0] < 76;
            int auto = hue[1] < .16f ? fixed[4] : Color.HSVToColor(new float[]{
                    hue[0], light ? .69f : .93f, light ? .99f : hue[0] < 15 || hue[0] > 340 ? .65f : .70f});
            int tone = theme == 0 ? (artworkShade == 0 ? auto : artworkShade) : fixed[theme];
            boolean contrast = Option.CONTRAST.on(c);
            if (contrast) tone = ColorUtils.blendARGB(tone, Color.BLACK, .58f);
            else if (card) tone = ColorUtils.blendARGB(tone, 0xff090d19, .57f);
            base = style.color(4,tone);
            boolean bright = ColorUtils.calculateContrast(Color.WHITE, base) < 4.5;
            ink = style.color(2,!bright ? Color.WHITE :
                    ColorUtils.calculateContrast(0xff07192d, base) >= 4.5 ? 0xff07192d : Color.BLACK);
            int secondary = ColorUtils.blendARGB(ink, base, contrast ? .04f : .21f);
            detail = style.color(1,ColorUtils.calculateContrast(secondary, base) >= 4.5 ? secondary : ink);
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
        if (!animate(view.getContext())) return;
        // A new press takes over from the current scale, including mid-rebound.
        view.animate().cancel();
        view.setScaleX(.92f);
        view.setScaleY(.92f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(190)
                .setInterpolator(com.newtube.mobile.ui.common.Motion.EMPHASIZED_DECELERATE).start();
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
