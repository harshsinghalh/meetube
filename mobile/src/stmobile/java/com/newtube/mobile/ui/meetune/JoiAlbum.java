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
    private final boolean card;
    private final String id;
    private final MeeTuneAdapter.Row row;
    private final MeeTuneAdapter.Host host;
    private final int edge;
    private Joi.Palette palette;
    private boolean playing;
    private int lastFade;

    JoiAlbum(Context c, MeeTuneAdapter.Host host, MeeTuneAdapter.Row row, String albumId, Actions actions) {
        super(c);
        this.actions = actions;
        this.id = albumId;
        this.row = row;
        this.host = host;
        edge = dp(20);
        card = Option.COVER.value(c) != 0;
        MusicApi.Item item = row.item;
        strip = new JoiArtwork.Detail(c);
        strip.custom(id);
        strip.setOnClickListener(v -> actions.tracks());
        strip.setContentDescription("Show tracks");
        strip.setOnLongClickListener(v -> { actions.artwork(); return true; });
        art = new JoiArtwork(c, item.title, strip, this::colour);
        addView(art);
        if (card) {
            GradientDrawable rounded = new GradientDrawable();
            rounded.setColor(0xff161623);
            rounded.setCornerRadius(dp(16));
            art.setBackground(rounded);
            art.setClipToOutline(true);
        }
        art.setOnLongClickListener(v -> { actions.artwork(); return true; });
        art.setOnClickListener(v -> actions.tracks());
        art.setContentDescription(item.title + ". Show tracks. Hold to choose artwork.");
        addView(fade = new View(c));
        addView(strip);
        title = label(19, true, item.title);
        title.setVisibility(Option.TITLE.on(c) || strip.getVisibility() == GONE ? VISIBLE : GONE);
        Joi.marquee(title);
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
        source = new LinearLayout(c);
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
        colour(0xff1867ce);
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
        boolean pinned = MeeTuneLibrary.isPinned(getContext(), id);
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

    private void colour(int sample) {
        Context c = getContext();
        palette = new Joi.Palette(c, sample);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{androidx.core.graphics.ColorUtils.blendARGB(palette.base, sample, .26f), palette.base}));
        if (!card) {
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Joi.alpha(palette.base, 0), Joi.alpha(palette.base, 40), palette.base}));
        }
        // Draw the solid foot over the background to meet the bottom of the cover exactly.
        lastFade = palette.base;
        setWillNotDraw(false);
        title.setTextColor(palette.ink);
        artist.setTextColor(palette.ink);
        info.setTextColor(palette.detail);
        for (int i = 0; i < chips.getChildCount(); i++) {
            TextView t = (TextView) chips.getChildAt(i);
            t.setTextColor(palette.ink);
            t.setBackground(palette.pill(c, false));
        }
        source.setBackground(palette.pill(c, false));
        library.setBackground(palette.pill(c, true));
        library.setTextColor(palette.base);
        music.setTextColor(palette.ink);
        showPin();
        save.setColorFilter(palette.ink);
        save.setBackground(palette.pill(c, false));
        shuffle.style(palette, false, false);
        more.style(palette, false, true);
        play.style(palette, true, true);
        divider.setBackgroundColor(palette.line);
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
        if (title.getVisibility() == VISIBLE) {
            line -= dp(30);
            at(title, edge, line, w-edge*2, dp(26));
        }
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
            int base = line - dp(2);
            at(art, 0, 0, w, base);
            at(fade, 0, base - band - dp(60), w, band + dp(60));
        }
        at(more, w-edge-dp(44), dp(42), dp(44), dp(44));
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }
}
