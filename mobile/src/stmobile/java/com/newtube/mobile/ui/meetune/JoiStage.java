package com.newtube.mobile.ui.meetune;

import com.newtube.mobile.stems.StemPanel;
import android.app.Activity;
import android.content.Context;
import com.newtube.mobile.ui.aurora.ArtworkWash;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;

import static com.newtube.mobile.ui.meetune.Joi.Option;
import static com.newtube.mobile.ui.meetune.JoiButton.Icon;

/** Album-style starting page for any song. The player below owns the cover, video and session. */
public final class JoiStage extends FrameLayout {
    static final String HOME = "joi:home", LIBRARY = "joi:library", EXPLORE = "joi:explore",
            SEARCH = "joi:search", CUSTOMIZE = "joi:settings";

    static int lastDestination = MeeTuneActivity.HOME;

    public interface Actions {
        void minimize();
        void expand();
        void lyrics();
        void queue();
        void more();
        void favourite();
        void add();
        void playPause();
        void previous();
        void next();
    }

    private final Actions actions;
    private final JoiArtwork.Detail strip;
    private final TextView title, credits, info, artist, song, monogram, music, library;
    private final TextView[] tags = new TextView[3];
    private final LinearLayout chips, source;
    private final JoiButton star, add, play, shuffle, miniPlay, next, menu, back;
    private final ImageView thumb;
    private final View mini, divider, progress, hable, stem;
    private final JoiDock dock;
    private final boolean card, showProgress;
    private final int washStyle, tap;
    private final float fraction;
    private final Paint paint = new Paint(Paint.DITHER_FLAG);
    private Joi.Palette palette;
    private int fadeStart, fadeEnd, gradientStart = -1, gradientEnd = -1;
    private int topInset, bottomInset;
    private boolean favourite, shuffled, saved;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener libraryChange =
            (prefs,key) -> { if (MeeTuneLibrary.KEY.equals(key)) checkSaved(); };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        MeeTune.prefs(getContext()).registerOnSharedPreferenceChangeListener(libraryChange);
        checkSaved();
    }

    @Override protected void onDetachedFromWindow() {
        MeeTune.prefs(getContext()).unregisterOnSharedPreferenceChangeListener(libraryChange);
        super.onDetachedFromWindow();
    }

    private void checkSaved() {
        if (id == null || !isAttachedToWindow() || add.getVisibility() == GONE) return;
        String track = id;
        MeeTuneLibrary.checkMembership(getContext(),track,found -> {
            if (isAttachedToWindow() && track.equals(id)) saved(found);
        });
    }

    private void saved(boolean found) {
        saved = found;
        add.icon(found ? Icon.CHECK : Icon.ADD);
        add.style(palette,found,true);
    }

    public boolean isSaved() { return saved; }
    private String metadata, length;
    private String id;
    private JoiStyle design = new JoiStyle();
    private int sampleColor = 0xff1867ce;
    private float downX, downY;
    private boolean miniHeld, scrolling;

    public JoiStage(Context c, View glassSource, Actions commands) {
        super(c);
        setWillNotDraw(false);
        actions = commands;
        card = Joi.card(c);
        showProgress = Option.MINI_PROGRESS.on(c);
        tap = Option.ART_TAP.value(c);
        washStyle = Option.WASH.value(c);
        fraction = new float[]{.56f, .82f, 1f}[Option.SIZE.value(c)];
        strip = new JoiArtwork.Detail(c);
        strip.enablePlayerSource();
        addView(strip);
        strip.setOnClickListener(v -> actions.expand());
        strip.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        strip.setContentDescription("Open full controls");
        strip.setOnLongClickListener(v -> { route(CUSTOMIZE); return true; });
        title = label(18, true);
        title.setVisibility(Option.TITLE.on(c) || strip.getVisibility() == GONE ? VISIBLE : GONE);
        chips = new LinearLayout(c);
        addView(chips);
        for (int i = 0; i < tags.length; i++) {
            TextView chip = Joi.label(c, 10, false);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(7), 0, dp(7), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
            lp.rightMargin = dp(5);
            chips.addView(chip, lp);
            tags[i] = chip;
        }
        tags[2].setVisibility(GONE);
        if (!Option.BADGES.on(c)) chips.setVisibility(GONE);
        credits = label(13, true);
        info = label(11, false);
        monogram = label(10, true);
        monogram.setGravity(Gravity.CENTER);
        if (!Option.CREDITS.on(c)) credits.setVisibility(GONE);
        if (!Option.AVATAR.on(c) || !Option.CREDITS.on(c)) monogram.setVisibility(GONE);
        if (!Option.CREDITS.on(c)) info.setVisibility(GONE);
        source = new JoiRail(c);
        source.setPadding(dp(2),dp(2),dp(2),dp(2));
        addView(source);
        music = tab("♫ Music", actions::expand);
        library = tab(c.getString(R.string.meetune_library), () -> route(LIBRARY));
        if (!Option.SOURCE.on(c)) source.setVisibility(GONE);
        star = button(Icon.STAR, 20, actions::favourite);
        add = button(Icon.ADD, 21, actions::add);
        if (!Option.HEART.on(c)) { star.setVisibility(GONE); add.setVisibility(GONE); }
        shuffle = button(Icon.SHUFFLE, 20, () -> {
            MeeTune.setShuffle(c, !MeeTune.shuffle(c));
            shuffleState();
        });
        if (!Option.MODES.on(c)) shuffle.setVisibility(GONE);
        play = button(Icon.PLAY, 26, actions::playPause);
        addView(divider = new View(c));
        dock = new JoiDock(c, glassSource, actions::minimize, v -> actions.more(), () -> route(HOME),
                () -> route(LIBRARY), () -> route(SEARCH), () -> route(EXPLORE));
        addView(dock);
        menu = button(Icon.MORE, 20, actions::more);
        back = button(Icon.DOWN, 19, actions::minimize);
        if (Option.DOCK.on(c)) { menu.setVisibility(GONE); back.setVisibility(GONE); }
        else dock.setVisibility(GONE);
        hable = c instanceof Activity activity ? com.newtube.mobile.ui.hable.Hable.shortcut(activity) : null;
        if (hable != null) addView(hable);
        stem = c instanceof android.app.Activity host ? StemPanel.button(host, StemPanel.TUNE) : null;
        if (stem != null) addView(stem);
        mixShortcut(com.newtube.mobile.ui.meetune.MeeTune.playerButton(c, "stemfusion"));
        mini = new View(c);
        addView(mini);
        mini.setContentDescription("Open Now Playing");
        mini.setOnClickListener(v -> actions.expand());
        mini.setOnLongClickListener(v -> { miniHeld = true; actions.queue(); return true; });
        if (Option.MINI_SWIPE.on(c)) mini.setOnTouchListener(this::swipe);
        thumb = new ImageView(c);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable rounded = new GradientDrawable();
        rounded.setColor(0xff1b2345);
        rounded.setCornerRadius(dp(9));
        thumb.setBackground(rounded);
        thumb.setClipToOutline(true);
        addView(thumb);
        song = label(14, true);
        artist = label(11, false);
        for (TextView text : new TextView[]{song, artist, credits, info, title}) Joi.marquee(text);
        miniPlay = button(Icon.PLAY, 21, actions::playPause);
        next = button(Icon.NEXT, 23, actions::next);
        addView(progress = new View(c));
        progress.setPivotX(0f);
        progress.setScaleX(0f);
        progress.setVisibility(showProgress ? VISIBLE : GONE);
        colour(0xff1867ce);
    }

    private boolean swipe(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                miniHeld = scrolling = false;
                downX = event.getX();
                downY = event.getY();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                miniHeld = true;
                v.cancelLongPress();
                v.setPressed(false);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(event.getX()-downX) > dp(12) && Math.abs(event.getX()-downX) > Math.abs(event.getY()-downY)) {
                    scrolling = true;
                    v.cancelLongPress();
                    v.setPressed(false);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (miniHeld) return false;
                float dx = event.getX() - downX;
                if (Math.abs(dx) > dp(38) && Math.abs(dx) > 1.5f * Math.abs(event.getY()-downY)) {
                    v.cancelLongPress();
                    v.setPressed(false);
                    if (dx < 0) actions.next(); else actions.previous();
                    return true;
                }
                if (scrolling) return true;
                break;
        }
        return false;
    }

    private void route(String page) {
        if (!(getContext() instanceof Activity)) return;
        MeeTune.openOnReturn(page);
        actions.minimize();
        MeeTuneSongMenu.showMeeTune((Activity)getContext());
    }

    public boolean tapCover() {
        if (tap == 0) actions.expand();
        else if (tap == 1) actions.lyrics();
        else if (tap == 2) actions.queue();
        else return false;
        return true;
    }

    private int dp(float units) { return Joi.dp(getContext(), units); }
    private TextView label(int size, boolean bold) {
        TextView label = Joi.label(getContext(), size, bold);
        addView(label);
        return label;
    }
    private JoiButton button(Icon icon, int size, Runnable action) {
        JoiButton b = new JoiButton(getContext(), icon, size, action);
        addView(b);
        return b;
    }
    private TextView tab(String text, Runnable action) {
        TextView label = Joi.label(getContext(), 11, true);
        label.setGravity(Gravity.CENTER);
        label.setText(text);
        label.setOnClickListener(v -> { Joi.feedback(v); action.run(); });
        source.addView(label, new LinearLayout.LayoutParams(0,-1,1));
        return label;
    }

    private static String first(String a, String b) { return TextUtils.isEmpty(a) ? b : a; }
    private static void text(TextView label, String value) {
        String safe = value == null ? "" : value;
        if (!TextUtils.equals(label.getText(), safe)) label.setText(safe);
    }

    public void bind(Video video) {
        MusicApi.Item item = MeeTune.item(video);
        String name = first(video.getTitle(), first(item.title, getContext().getString(R.string.meetune_name)));
        String by = first(video.getAuthor(), first(item.artist, item.subtitle));
        if (!TextUtils.equals(id, video.videoId)) {
            id = video.videoId;
            saved(false);
            checkSaved();
            poster(null);
            strip.custom(Joi.page(getContext(), id));
            design = JoiStyle.playing(getContext(),id);
            colour(sampleColor);
            length = null;
        }
        text(song, name);
        text(artist, by);
        text(credits, first(by, name));
        String credit = first(by, name).trim();
        text(monogram, credit.isEmpty() ? "♪" : credit.substring(0, credit.offsetByCodePoints(0,1)).toUpperCase(java.util.Locale.ROOT));
        text(title, first(design.string("title"), first(item.album, name)));
        boolean playlist = item.artworkPage != null && !item.artworkPage.startsWith("MPRE");
        String kind = video.isLive ? "Live" : playlist ? "Playlist" : !TextUtils.isEmpty(item.album)
                || item.artworkPage != null ? "Album" : "Song";
        text(tags[0], kind);
        text(tags[1], first(item.album, item.number > 0 ? "Track " + item.number
                : video.localUri != null ? "On this device" : "MeeTune"));
        metadata = first(item.album, name);
        if (!TextUtils.isEmpty(item.duration)) length = item.duration;
        details();
        thumb.setContentDescription(name);
    }

    private void details() {
        text(info, TextUtils.isEmpty(length) ? metadata : metadata + "  ·  " + length);
    }

    public Drawable fallback(String name) {
        int size = 400;
        android.graphics.Bitmap art = android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(art);
        MeeTuneCover backing = new MeeTuneCover(name);
        backing.setBounds(0,0,size,size);
        backing.draw(canvas);
        Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
        glyph.setColor(0x99ffffff);
        glyph.setTextSize(102);
        glyph.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("♫",size/2f,221,glyph);
        return new BitmapDrawable(getResources(),art);
    }

    public void videoSource(View surface, boolean playing) {
        strip.player(surface,playing);
    }

    public void poster(Drawable image) {
        // Never install the player's actual drawable into a second ImageView. Its callback and
        // bounds belong to the large cover. Drop our references before Glide recycles the bitmap.
        if (image instanceof BitmapDrawable) {
            android.graphics.Bitmap bitmap = ((BitmapDrawable) image).getBitmap();
            thumb.setImageBitmap(bitmap);
            strip.bitmap(bitmap);
        } else {
            thumb.setImageDrawable(new MeeTuneCover(id));
            strip.bitmap(null);
        }
    }

    /** Keep the icon and TalkBack action current even between display frames. */
    public void showTransport(boolean playing) {
        miniPlay.icon(playing ? Icon.PAUSE : Icon.PLAY);
        play.icon(playing ? Icon.PAUSE : Icon.PLAY);
    }

    public void update(boolean playing, boolean liked, long position, long duration, CharSequence codec) {
        showTransport(playing);
        if (liked != favourite) {
            favourite = liked;
            star.icon(liked ? Icon.STARRED : Icon.STAR);
            star.style(palette, liked, true);
        }
        if (shuffled != MeeTune.shuffle(getContext())) shuffleState();
        if (showProgress) progress.setScaleX(duration > 0 ? Math.max(0,Math.min(1f, position/(float)duration)) : 0f);
        if (duration > 0 && length == null) {
            length = android.text.format.DateUtils.formatElapsedTime(duration/1000);
            details();
        }
        if (!TextUtils.equals(tags[2].getText(), codec)) text(tags[2], codec == null ? "" : codec.toString());
        tags[2].setVisibility(TextUtils.isEmpty(codec) ? GONE : VISIBLE);
    }

    private void shuffleState() {
        shuffled = MeeTune.shuffle(getContext());
        shuffle.style(palette, shuffled, false);
    }

    private final ArtworkWash transition = new ArtworkWash();

    public void rememberWash() {
        if (palette != null && isShown()) transition.remember(paint, palette.ink);
    }

    public void colour(int sample) {
        Context c = getContext();
        sampleColor = sample;
        palette = new Joi.Palette(c, sample, card, design);
        for (TextView label : new TextView[]{song, credits, title, library}) label.setTextColor(palette.ink);
        for (TextView label : new TextView[]{artist, info}) label.setTextColor(palette.detail);
        for (TextView label : tags) {
            label.setTextColor(palette.ink);
            label.setBackground(palette.pill(c, false));
        }
        title.setVisibility(design.showTitle(c,strip.getVisibility()==GONE) ? VISIBLE : GONE);
        title.setTextSize(19+design.range("size",-6,21));
        title.setTextColor(design.color(0,palette.ink));
        design.type(title,0);
        design.type(song,1);
        design.type(artist,2);
        monogram.setTextColor(palette.base);
        monogram.setBackground(palette.pill(c, true));
        music.setTextColor(palette.base);
        ((JoiRail)source).select(music, palette.ink);
        source.setBackground(palette.pill(c, false));
        mini.setBackground(palette.pill(c, false));
        for (JoiButton b : new JoiButton[]{miniPlay, next}) b.tint(palette.ink);
        for (JoiButton b : new JoiButton[]{add,menu,back}) b.style(palette, false, true);
        star.style(palette, favourite, true);
        add.style(palette, saved, true);
        shuffleState();
        play.style(palette, true, true);
        divider.setBackgroundColor(palette.line);
        progress.setBackgroundColor(Joi.alpha(palette.ink, 168));
        updateDestination();
        gradientStart = -1;
        requestLayout();
        invalidate();
    }

    public void mixShortcut(boolean show) {
        if (stem != null) stem.setVisibility(show ? VISIBLE : GONE);
    }

    public void updateDestination() {
        dock.select(lastDestination, false);
        dock.colour(palette);
    }

    public void insets(int top, int bottom) {
        if (top == topInset && bottom == bottomInset) return;
        topInset = top;
        bottomInset = bottom;
        requestLayout();
    }

    private void at(View child, int x, int y, int w, int h) {
        LayoutParams lp = (LayoutParams)child.getLayoutParams();
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.width = Math.max(1, w);
        lp.height = Math.max(1, h);
    }

    public int coverFoot() { return fadeEnd; }
    public int videoFoot() { return strip.getVisibility()==VISIBLE && strip.getTop()>0 ? strip.getTop()-dp(6) : fadeEnd; }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        int edge = Math.min(dp(20),w/18), right = w-edge, span = w-2*edge;
        int room = Math.max(1,h-bottomInset-topInset);
        int miniH = Math.min(dp(64),room/9);
        int y = h-bottomInset-miniH-dp(8);
        int side = Math.min(dp(44),Math.min(w/8,miniH-dp(8)));
        int cy = y+miniH/2;
        at(mini, edge, y, span, miniH);
        int cover = Math.min(dp(44),miniH-dp(12));
        at(thumb, edge+dp(14),cy-cover/2,cover,cover);
        int x = edge+dp(23)+cover;
        int labelWidth = right-2*side-dp(13)-x;
        at(song,x,cy-dp(20),labelWidth,dp(21));
        at(artist,x,cy+dp(1),labelWidth,dp(16));
        at(progress,x,y+miniH-dp(6),labelWidth,Math.max(1,dp(1.5f)));
        at(next,right-side-dp(8),cy-side/2,side,side);
        at(miniPlay,right-2*side-dp(8),cy-side/2,side,side);
        if (dock.getVisibility() == VISIBLE) {
            y -= dp(55);
            at(dock,edge,y,span,dp(48));
        }
        at(divider,edge,y-dp(6),span,Math.max(1,dp(.65f)));
        at(menu,right-dp(44),topInset+dp(6),dp(44),dp(44));
        if (hable != null) at(hable, right-dp(menu.getVisibility()==VISIBLE ? 98 : 48),
                topInset+dp(4), dp(48), dp(48));
        at(back,edge,topInset+dp(6),dp(44),dp(44));
        if (stem != null) at(stem,edge+(back.getVisibility()==VISIBLE ? dp(50) : 0),
                topInset+dp(4),dp(48),dp(48));
        int size = Math.min(dp(48), w/7);
        y -= size+dp(12);
        cy = y + size/2;
        at(play,right-size,y,size,size);
        int step = Math.min(dp(44),span/8);
        int small = Math.min(dp(36),step-dp(1));
        at(shuffle,right-size-step-dp(6),cy-step/2,step,step);
        int tabs = Math.min(dp(134),span-size-3*step-dp(15));
        at(source,edge,cy-small/2,tabs,small);
        x = edge + (source.getVisibility() == VISIBLE ? tabs+dp(7) : 0);
        at(star,x,cy-small/2,small,small);
        at(add,x+step,cy-small/2,small,small);
        if (credits.getVisibility() == VISIBLE) {
            y -= dp(57);
            int offset = monogram.getVisibility()==VISIBLE ? dp(24) : 0;
            at(monogram,edge,y+dp(2),dp(18),dp(18));
            at(credits,edge+offset,y,span-offset,dp(22));
            at(info,edge,y+dp(24),span,dp(21));
        }
        if (chips.getVisibility() == VISIBLE) {
            y -= dp(32);
            if (tags[1].getMaxWidth()!=span/2) tags[1].setMaxWidth(span/2);
            if (tags[2].getMaxWidth()!=span/4) tags[2].setMaxWidth(span/4);
            at(chips,edge,y,span,dp(20));
        }
        if (title.getVisibility() == VISIBLE) {
            int titleHeight=Math.min(Math.max(dp(27),title.getLineHeight()+dp(2)),Math.max(dp(27),y-topInset));
            y -= titleHeight+dp(5);
            at(title,edge,y,span,titleHeight);
        }
        int band = Math.min(dp(102), Math.min(room/8, Math.max(1,(y-topInset)/3)));
        at(strip,edge,y-band-dp(9),Math.round(span*fraction),band);
        fadeEnd = y - dp(3);
        int fade = washStyle == 2 ? dp(55) : washStyle == 1 ? dp(134) : dp(86);
        fadeStart = Math.max(0,fadeEnd-band-fade);
        if (gradientStart != fadeStart || gradientEnd != fadeEnd) {
            gradientStart = fadeStart;
            gradientEnd = fadeEnd;
            paint.setShader(new LinearGradient(0,fadeStart,0,Math.max(fadeStart+1,fadeEnd),
                    new int[]{Joi.alpha(palette.base,0), Joi.alpha(palette.base,42),
                            Joi.alpha(palette.base,189),palette.base},
                    new float[]{0f,.33f,.74f,1f}, Shader.TileMode.CLAMP));
        }
        super.onMeasure(ws,hs);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawRect(0,fadeStart,getWidth(),getHeight(),paint);
        transition.draw(canvas, this, fadeStart, palette.ink);
    }
}
