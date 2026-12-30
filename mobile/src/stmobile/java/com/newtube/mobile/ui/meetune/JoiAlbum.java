package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.newtube.mobile.ui.meetune.Joi.Option;
import static com.newtube.mobile.ui.meetune.JoiButton.Icon;

/** The first, scrollable row of an album. The dock stays above the list. */
final class JoiAlbum extends FrameLayout {
    interface Actions {
        int height();
        int bottom();
        void theme(JoiAlbum album, Joi.Palette palette);
        void tracks();
        void library();
        void artwork();
        void more(View view);
    }

    private final Actions actions;
    private final JoiArtwork art;
    private final JoiArtwork.Detail strip;
    private final TextView title, artist, info, music, library;
    private final LinearLayout chips, source;
    private final JoiButton star, play, shuffle, more;
    private final ImageView save;
    private final View fade, divider;
    private boolean card;
    private JoiStyle design;
    private int sampleColor = 0xff1867ce;
    private final ImageView logo;
    private String loadedLogo;
    private final GradientDrawable rounded = new GradientDrawable();

    private final String id;
    private final MeeTuneAdapter.Row row;
    private final MeeTuneAdapter.Host host;
    private final int edge;
    private Joi.Palette palette;
    private boolean playing, pinned;
    private TextView editor;
    private int lastFade;

    JoiAlbum(Context c, MeeTuneAdapter.Host host, MeeTuneAdapter.Row row, String albumId, Actions actions) {
        super(c);
        this.actions = actions;
        this.id = albumId;
        this.row = row;
        this.host = host;
        edge = dp(20);
        pinned = MeeTuneLibrary.isPinned(c, id);
        design = JoiStyle.read(c,id);
        MusicApi.Item item = row.item;
        strip = new JoiArtwork.Detail(c);
        strip.custom(id);
        strip.setOnClickListener(v -> actions.tracks());
        strip.setContentDescription("Show tracks");
        strip.setOnLongClickListener(v -> { actions.artwork(); return true; });
        art = new JoiArtwork(c, item.title, strip, this::colour);
        addView(art);
        rounded.setCornerRadius(dp(16));
        rounded.setColor(0xff161623);
        art.setOnLongClickListener(v -> { actions.artwork(); return true; });
        art.setOnClickListener(v -> actions.tracks());
        art.setContentDescription(item.title + ". Show tracks. Hold to choose artwork.");
        addView(fade = new View(c));
        addView(strip);
        title = label(19, true, item.title);
        title.setVisibility(Option.TITLE.on(c) || strip.getVisibility() == GONE ? VISIBLE : GONE);
        logo = new ImageView(c);
        logo.setScaleType(ImageView.ScaleType.FIT_START);
        addView(logo);
        chips = new LinearLayout(c);
        addView(chips);
        String meta = item.meta == null ? "" : item.meta;
        String[] parts = meta.split("\\s*[•·]\\s*");
        tag(parts.length > 0 && parts[0].length() > 0 && parts[0].length() < 21 ? parts[0]
                : albumId.startsWith("MPRE") ? "Album" : "Playlist");
        List<String> details = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            String part = parts[i].trim();
            if (part.isEmpty()) continue;
            if (Character.isDigit(part.charAt(0)) || chips.getChildCount() >= 3) details.add(part);
            else tag(part);
        }
        if (chips.getChildCount() == 1) tag(row.siblings.size() + (row.siblings.size() == 1 ? " track" : " tracks"));
        if (!Option.BADGES.on(c)) chips.setVisibility(GONE);
        String credit = item.artist != null ? item.artist : item.subtitle;
        artist = label(13, true, credit == null ? item.title : credit);
        Joi.marquee(artist);
        if (details.isEmpty() || !Option.BADGES.on(c)) {
            info = label(11, false, meta.isEmpty() ? item.title : meta);
        } else {
            if (details.size() == 1 && details.get(0).matches("[0-9]{4}")) {
                details.add(row.siblings.size() + (row.siblings.size() == 1 ? " track" : " tracks"));
            }
            info = label(11, false, android.text.TextUtils.join("  ·  ", details));
        }
        if (!Option.CREDITS.on(c)) {
            artist.setVisibility(GONE);
            info.setVisibility(GONE);
        }
        source = new JoiRail(c);
        source.setPadding(dp(2), dp(2), dp(2), dp(2));
        addView(source);
        music = tab("♫ Music", actions::tracks);
        library = tab("Library", actions::library);
        if (!Option.SOURCE.on(c)) source.setVisibility(GONE);
        star = button(Icon.STAR, 20, this::pin);
        save = new ImageView(c);
        save.setPadding(dp(7), dp(7), dp(7), dp(7));
        save.setImageResource(item.saved ? R.drawable.ic_mobile_check : R.drawable.ic_mobile_add);
        save.setContentDescription("Save or remove from library");
        save.setVisibility(item.saveId != null || item.phoneSave ? VISIBLE : GONE);
        save.setOnClickListener(v -> { Joi.feedback(v); host.save(item, save); });
        addView(save);
        shuffle = button(Icon.SHUFFLE, 20, () -> {
            List<MusicApi.Item> songs = new ArrayList<>(row.siblings);
            Collections.shuffle(songs);
            host.playAll(songs);
        });
        play = button(Icon.PLAY, 27, this::play);
        more = button(Icon.MORE, 19, this::menu);
        if (Option.DOCK.on(c)) more.setVisibility(GONE);
        addView(divider = new View(c));
        design(design);
    }

    /** Shared by the full-bleed header and the compact toolbar on classic pages. */
    static TextView editorButton(Context c, Runnable open) {
        TextView label = Joi.label(c, 13, true);
        label.setText("Joi editor");
        label.setTextColor(0xfffafafa);
        label.setGravity(Gravity.CENTER);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(0xbd17171a);
        surface.setCornerRadius(Joi.dp(c, 26));
        surface.setStroke(Math.max(1, Joi.dp(c, .8f)), 0x52ffffff);
        label.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44ffffff), surface, null));
        label.setOnClickListener(v -> { Joi.feedback(v); open.run(); });
        return label;
    }

    void onEdit(Runnable open) {
        editor = editorButton(getContext(), open);
        addView(editor);
    }

    // A slider mutates the existing draft. Only the relevant surface should be
    // updated on that frame. A new draft (undo, compare or restore) needs a full bind.
    void adjust(JoiStyle style, String key) {
        if (key == null || design != style) {
            design(style);
            return;
        }
        switch (key) {
            case "light": case "contrast": case "warmth": case "saturation":
            case "pan": case "tilt": case "zoom": case "focus":
            case "filter": case "motion": case "spatial":
                art.design(style);
                break;
            case "fade":
                requestLayout();
                break;
            case "c3": case "f3": // Lyrics are a separate overlay in the editor.
                break;
            case "c0":
                titleVisibility(style);
                titleInk();
                break;
            case "c1": case "c2": case "c4":
                colour(sampleColor);
                break;
            case "blend": case "spacing": case "lines": case "shadow":
                logo.setAlpha(1f-style.range("blend",0,75)*.01f);
                titleVisibility(style);
                style.type(title,0);
                break;
            default:
                design(style);
        }
    }

    private void titleVisibility(JoiStyle style) {
        boolean visible=style.showTitle(getContext(),strip.getVisibility()==GONE);
        boolean mark=visible && style.get("useLogo")==1 && style.string("logo").startsWith("content://");
        logo.setVisibility(mark ? VISIBLE : GONE);
        title.setVisibility(!mark && visible ? VISIBLE : GONE);
    }

    void design(JoiStyle style) {
        design=style;
        int crop=style.range("crop",0,4);
        card = crop == 1 || crop == 2 || (crop == 0 && Option.COVER.value(getContext()) != 0);
        art.setBackground(card ? rounded : null);
        art.setClipToOutline(card);
        art.design(style);
        String url=style.string("logo");
        if (!url.equals(loadedLogo)) {
            loadedLogo=url;
            if (url.startsWith("content://")) {
                com.bumptech.glide.Glide.with(logo).load(android.net.Uri.parse(url)).fitCenter().into(logo);
            } else logo.setImageDrawable(null);
        }
        titleVisibility(style);
        logo.setAlpha(1f-style.range("blend",0,75)*.01f);
        logo.setScaleType(new android.widget.ImageView.ScaleType[]{
                android.widget.ImageView.ScaleType.FIT_START,android.widget.ImageView.ScaleType.FIT_CENTER,
                android.widget.ImageView.ScaleType.FIT_END}[style.range("align",0,2)]);
        logo.setContentDescription(row.item.title);
        String name=style.string("title");
        if (name.isEmpty()) name=row.item.title;
        if (!android.text.TextUtils.equals(name,title.getText())) title.setText(name);
        title.setTextSize(19+style.range("size",-6,21));
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setSingleLine(style.get("wrap")!=1);
        title.setMaxLines(style.get("wrap")==1 ? 2 : 1);
        style.type(title,0);
        style.type(artist,1);
        style.type(info,2);
        // A different crop or wash can change the background without changing its colors.
        palette = null;
        colour(sampleColor);
        requestLayout();
    }

    void load(String picked, boolean video) { art.load(row.item.art, picked, video); }

    private void menu() { actions.more(more); }

    private TextView tab(String name, Runnable action) {
        TextView t = Joi.label(getContext(), 11, true);
        t.setText(name);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> { Joi.feedback(v); action.run(); });
        source.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
        return t;
    }

    private void tag(String value) {
        TextView t = Joi.label(getContext(), 10, false);
        t.setGravity(Gravity.CENTER);
        t.setText(value);
        t.setPadding(dp(6), 0, dp(6), 0);
        t.setMaxWidth(dp(127));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
        lp.rightMargin = dp(5);
        chips.addView(t, lp);
    }

    private TextView label(float size, boolean bold, CharSequence name) {
        TextView t = Joi.label(getContext(), size, bold);
        t.setText(name);
        addView(t);
        return t;
    }

    private JoiButton button(Icon icon, int size, Runnable action) {
        JoiButton b = new JoiButton(getContext(), icon, size, action);
        addView(b);
        return b;
    }

    private void pin() {
        Context c = getContext();
        if (!MeeTuneLibrary.isPlaylist(id) && !MeeTuneLibrary.isSaved(c, id)) {
            MeeTuneLibrary.setSaved(c, id, row.item, true);
            if (row.item.phoneSave) {
                row.item.saved = true;
                save.setImageResource(R.drawable.ic_mobile_check);
            }
        }
        MeeTuneLibrary.setPinned(c, id, !MeeTuneLibrary.isPinned(c, id));
        showPin();
    }

    ImageView saveIcon() { return save; }

    void showPin() {
        pinned = MeeTuneLibrary.isPinned(getContext(), id);
        paintPin();
    }

    private void paintPin() {
        star.icon(pinned ? Icon.STARRED : Icon.STAR);
        star.setContentDescription(pinned ? "Unpin from phone library" : "Pin in phone library");
        star.style(palette, pinned, true);
    }

    private boolean currentTrack() {
        var current = MiniPlayerBridge.getVideo();
        if (current == null || current.videoId == null || !MeeTune.isMusic(current)) return false;
        for (MusicApi.Item item : row.siblings) if (current.videoId.equals(item.videoId)) return true;
        return false;
    }

    private void play() {
        var player = MiniPlayerBridge.getPlayer();
        if (player != null && currentTrack()) {
            player.setPlayWhenReady(!player.getPlayWhenReady());
            syncPlay();
        } else host.playAll(row.siblings);
    }

    void syncPlay() {
        var player = MiniPlayerBridge.getPlayer();
        playing = player != null && player.getPlayWhenReady() && currentTrack();
        play.icon(playing ? Icon.PAUSE : Icon.PLAY);
    }

    private void titleInk() {
        int ink = design.color(0,palette.ink);
        if (ink != title.getCurrentTextColor()) {
            title.setTextColor(ink);
            if (design.get("glow")==1) {
                float radius = design.range("shadow",0,3)*dp(2);
                title.setShadowLayer(radius,0,radius*.25f,ink);
            }
        }
    }

    private void colour(int sample) {
        Context c = getContext();
        Joi.Palette old = palette;
        boolean sampleChanged = sample != sampleColor;
        sampleColor = sample;
        palette = new Joi.Palette(c, sample,card,design);
        boolean baseChanged = old == null || old.base != palette.base;
        if (baseChanged || sampleChanged) {
            setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{androidx.core.graphics.ColorUtils.blendARGB(palette.base, sample, design.get("flat")==1 ? 0 : .26f), palette.base}));
            if (!card) {
                fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Joi.alpha(palette.base, 0), Joi.alpha(palette.base, 40), palette.base}));
            }
            lastFade = palette.base;
            setWillNotDraw(false);
        }
        titleInk();
        int artistInk = design.color(1,palette.ink);
        if (artistInk != artist.getCurrentTextColor()) artist.setTextColor(artistInk);
        if (info.getCurrentTextColor() != palette.detail) info.setTextColor(palette.detail);
        if (old == null || baseChanged || old.ink != palette.ink || old.line != palette.line ||
                old.glass != palette.glass || old.accent != palette.accent) {
            for (int i = 0; i < chips.getChildCount(); i++) {
                TextView t = (TextView) chips.getChildAt(i);
                t.setTextColor(palette.ink);
                t.setBackground(palette.pill(c, false));
            }
            source.setBackground(palette.pill(c, false));
            ((JoiRail)source).select(library, palette.ink);
            library.setTextColor(palette.base);
            music.setTextColor(palette.ink);
            paintPin();
            save.setColorFilter(palette.ink);
            save.setBackground(palette.pill(c, false));
            shuffle.style(palette, false, false);
            more.style(palette, false, true);
            play.style(palette, true, true);
            divider.setBackgroundColor(palette.line);
        }
        actions.theme(this, palette);
    }

    private final android.graphics.Paint foot = new android.graphics.Paint();

    @Override protected void onDraw(android.graphics.Canvas canvas) {
        foot.setColor(lastFade);
        canvas.drawRect(0, art.getBottom(), getWidth(), getHeight(), foot);
    }

    private int dp(float value) { return Joi.dp(getContext(), value); }
    private void at(View child, int x, int y, int w, int h) {
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.width = Math.max(1, w);
        lp.height = Math.max(1, h);
        lp.leftMargin = x;
        lp.topMargin = y;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = Math.max(dp(375) + actions.bottom(), actions.height());
        int size = Math.min(dp(48), Math.round(w * .13f));
        int y = h - actions.bottom() - dp(12) - size;
        at(play, w-edge-size, y, size, size);
        int cy = y + size/2;
        int step = Math.min(dp(42), Math.round(w * .112f));
        int diameter = Math.min(dp(36), step - dp(2));
        at(shuffle, w-edge-size-step-dp(6), cy-step/2, step, step);
        int tabs = Math.min(dp(132), w - edge*2 - size - 3*step - dp(16));
        at(source, edge, cy-diameter/2, tabs, diameter);
        int x = edge + (source.getVisibility() == VISIBLE ? tabs + dp(8) : 0);
        at(star, x, cy-diameter/2, diameter, diameter);
        at(save, x + step, cy-diameter/2, diameter, diameter);
        at(divider, edge, y + size + dp(7), w - 2*edge, 1);
        int line = y - dp(33);
        at(info, edge, line, w-2*edge, dp(20));
        at(artist, edge, line - dp(25), w-2*edge, dp(23));
        if (artist.getVisibility() == VISIBLE) line -= dp(35);
        int chipTop = line - dp(35);
        at(chips, edge, chipTop, w-2*edge, dp(20));
        if (chips.getVisibility() == VISIBLE) line = chipTop;
        int band = Math.min(dp(102), Math.round(h*.119f));
        if (logo.getVisibility() == VISIBLE) {
            int height = dp(82 + design.range("size",-6,21)*2);
            line -= height + dp(4);
            at(logo,edge,line,w-edge*2,height);
        } else if (title.getVisibility() == VISIBLE) {
            int height = Math.min(Math.max(dp(32),line-dp(38)),
                    Math.max(dp(26),title.getLineHeight()+dp(2)) * title.getMaxLines());
            line -= height + dp(4);
            at(title, edge, line, w-edge*2, height);
        }
        band = Math.max(1,Math.min(band,line - dp(16)));
        int bandWidth = Math.round((w - 2*edge) * new float[]{.56f, .82f, 1f}[Option.SIZE.value(getContext())]);
        int top = line - band - dp(10);
        at(strip, edge, top, bandWidth, band);
        int floor = strip.getVisibility() == GONE ? line - dp(8) : top;
        if (card) {
            int side = Math.min(w - dp(32), floor - dp(52));
            int offset = Math.max(dp(42), floor - side - dp(10));
            if (strip.getVisibility() == VISIBLE) offset = Math.min(offset, dp(60));
            at(art, (w-side)/2, offset, side, side);
            at(fade, 0, 0, 1, 1);
        } else {
            int base = Math.max(dp(48),line - dp(2));
            if (design.get("crop")==3) base = Math.min(base,w);
            if (design.get("crop")==4) base = Math.min(base,w*4/3);
            at(art, 0, 0, w, base);
            int feather=band+dp(60+design.range("fade",-50,80));
            at(fade, 0, base - feather, w, feather);
        }
        at(more, w-edge-dp(44), dp(42), dp(44), dp(44));
        if (editor != null) {
            int end = w - edge - (more.getVisibility() == VISIBLE ? dp(52) : 0);
            at(editor, end-dp(100), dp(42), dp(100), dp(48));
        }
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }
}
