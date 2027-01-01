package com.newtube.mobile.ui.playback;

import com.newtube.mobile.stems.StemPanel;
import android.content.Context;
import com.newtube.mobile.ui.aurora.ArtworkWash;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.newtube.mobile.ui.meetune.Joi;
import com.newtube.mobile.ui.meetune.JoiButton;
import com.newtube.mobile.ui.meetune.MeeTune;

import java.util.Locale;

import static com.newtube.mobile.ui.meetune.Joi.Option;
import static com.newtube.mobile.ui.meetune.JoiButton.Icon;

/** Artwork, lyrics and queue controls for the existing MeeTune session. The source artwork, gestures, lyrics,
 * player callbacks and clock remain owned by MeeTunePlayerSkin. */
final class JoiDeck extends FrameLayout {
    private final MeeTunePlayerSkin.Controls controls;
    private final TextView title, artist, elapsed, format, remaining, output;
    private final JoiButton star, add, shuffle, previous, play, next, repeat, cast, lyrics, queue, more, down;
    private final Timeline bar;
    private boolean cinematic, showVolume;
    private int shade;
    SeekBar volume;
    private android.widget.ImageView quiet, loud;

    boolean artwork(boolean active, int tone, boolean slider) {
        if (cinematic == active && shade == tone && showVolume == slider) return false;
        cinematic = active;
        shade = tone;
        showVolume = slider;
        return true;
    }

    SeekBar addVolume() {
        volume = new Timeline(getContext());
        volume.setContentDescription("Media volume");
        addView(volume);
        quiet = speaker(com.liskovsoft.smartyoutubetv2.tv.R.drawable.ic_player_volume_down);
        loud = speaker(com.liskovsoft.smartyoutubetv2.tv.R.drawable.ic_player_volume_up);
        return volume;
    }

    private android.widget.ImageView speaker(int image) {
        android.widget.ImageView v = new android.widget.ImageView(getContext());
        v.setImageResource(image);
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(v);
        return v;
    }

    boolean volumeVisible() { return volume != null && volume.isShown(); }

    private final View hable, stem;
    private boolean mixVisible;
    private final Paint wash = new Paint(Paint.DITHER_FLAG);
    private boolean beside;
    private final boolean actions, modes, outputEnabled;
    private Joi.Palette palette;
    private boolean words, queueOpen, simpleClose, scrubbing, total;
    private final int washStyle;
    private int bottom, top, lastMode = -1, fadeFrom, fadeTo;
    private int oldStart = -1, oldEnd = -1;
    private Boolean wasLiked;
    private boolean saved;
    private long duration;
    private int lastRate = -1;
    private String lastCodec;

    JoiDeck(Context c, MeeTunePlayerSkin.Controls controls, Runnable back, Runnable forward,
            Runnable like, Runnable save, Runnable showWords, Runnable showQueue) {
        super(c);
        this.controls = controls;
        setWillNotDraw(false);
        actions = Option.HEART.on(c);
        modes = Option.MODES.on(c);
        outputEnabled = Option.OUTPUT.on(c);
        total = MeeTune.totalTime(c);
        title = text(21, true);
        artist = text(15, false);
        Joi.marquee(title);
        Joi.marquee(artist);
        star = key(Icon.STAR, 21, like);
        add = key(Icon.ADD, 22, save);
        down = key(Icon.DOWN, 22, controls::minimize);
        hable = c instanceof android.app.Activity activity
                ? com.newtube.mobile.ui.hable.Hable.shortcut(activity) : null;
        if (hable != null) addView(hable);
        stem = c instanceof android.app.Activity host ? StemPanel.button(host, StemPanel.TUNE) : null;
        if (stem != null) addView(stem);
        mixShortcut(com.newtube.mobile.ui.meetune.MeeTune.playerButton(c, "stemfusion"));
        shuffle = key(Icon.SHUFFLE, 25, () -> {
            MeeTune.setShuffle(c, !MeeTune.shuffle(c));
            modes();
        });
        washStyle = Option.WASH.value(c);
        int transport = new int[]{38,48,56}[Option.TRANSPORT.value(c)];
        previous = key(Icon.PREV, transport, back);
        play = key(Icon.PLAY, transport-2, () -> {
            controls.playPause();
            playState();
        });
        next = key(Icon.NEXT, transport, forward);
        repeat = key(Icon.REPEAT, 24, () -> { Joi.repeat(c); modes(); });
        elapsed = text(11, false);
        format = text(10, false);
        format.setGravity(Gravity.CENTER);
        if (!Option.FORMAT.on(c)) format.setVisibility(GONE);
        remaining = text(11, false);
        remaining.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        remaining.setOnClickListener(v -> {
            total = !total;
            times(controls.position(), controls.live());
        });
        bar = new Timeline(c);
        addView(bar);
        bar.setContentDescription("Playback position");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { scrubbing = true; }
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                bar.invalidate(); // Custom timeline has no progress drawable.
                if (!fromUser || duration <= 0) return;
                long target = duration * value / bar.getMax();
                times(target, controls.live());
                if (!scrubbing) controls.seek(target); // keyboard and accessibility
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                scrubbing = false;
                if (!controls.live() && duration > 0) controls.seek(duration * bar.getProgress() / bar.getMax());
            }
        });
        cast = key(Icon.ROUTE, 23, controls::cast);
        output = text(12, false);
        output.setOnClickListener(v -> controls.cast());
        if (!outputEnabled) {
            cast.setVisibility(GONE);
            output.setVisibility(GONE);
        }
        lyrics = key(Icon.LYRICS, 23, showWords);
        queue = key(Icon.QUEUE, 23, showQueue);
        more = key(Icon.MORE, 23, controls::more);
        shuffle.setVisibility(modes ? VISIBLE : GONE);
        repeat.setVisibility(modes ? VISIBLE : GONE);
        star.setVisibility(actions ? VISIBLE : GONE);
        add.setVisibility(actions ? VISIBLE : GONE);
        colour(0xff1867ce);
    }

    private int dp(float units) { return Joi.dp(getContext(), units); }
    private TextView text(int size, boolean bold) {
        TextView label = Joi.label(getContext(), size, bold);
        addView(label);
        return label;
    }
    private JoiButton key(Icon icon, int size, Runnable command) {
        JoiButton button = new JoiButton(getContext(), icon, size, command);
        addView(button);
        return button;
    }

    void insets(int top, int bottom) {
        if (this.top == top && this.bottom == bottom) return;
        this.top = top;
        this.bottom = bottom;
        requestLayout();
    }

    private com.newtube.mobile.ui.meetune.JoiStyle design = com.newtube.mobile.ui.meetune.JoiStyle.playing(getContext(),null);
    void design(String id) { design = com.newtube.mobile.ui.meetune.JoiStyle.playing(getContext(), id); }
    int lyricsInk() { return design.lyricsInk(); }
    void lyricsOptions(Runnable show) {
        lyrics.setOnLongClickListener(v -> { show.run(); return true; });
        if (android.os.Build.VERSION.SDK_INT >= 26) lyrics.setTooltipText("Hold for lyrics options");
    }
    void styleLyrics(TextView line) { design.type(line,3); }

    private final ArtworkWash transition = new ArtworkWash();

    public void rememberWash() {
        if (palette != null && isShown()) transition.remember(wash, palette.ink);
    }

    void colour(int colour) {
        palette = new Joi.Palette(getContext(), colour, Joi.card(getContext()), design, shade);
        if (volume != null) {
            ((Timeline) volume).colour(palette.ink);
            quiet.setColorFilter(palette.detail);
            loud.setColorFilter(palette.detail);
        }
        design.type(title,1);
        design.type(artist,2);
        for (JoiButton b : new JoiButton[]{previous, next, play, queue, more, cast}) b.style(palette, false, false);
        lyrics.style(palette, words, false);
        queue.style(palette, queueOpen, false);
        add.style(palette, saved, true);
        star.style(palette, Boolean.TRUE.equals(wasLiked), true);
        down.tint(Color.WHITE);
        android.graphics.drawable.GradientDrawable shade = new android.graphics.drawable.GradientDrawable();
        shade.setColor(0x44000000);
        shade.setCornerRadius(dp(28));
        down.setBackground(shade);
        title.setTextColor(palette.ink);
        artist.setTextColor(palette.detail);
        for (TextView label : new TextView[]{elapsed,remaining,format,output}) label.setTextColor(palette.detail);
        bar.colour(palette.accent);
        lastMode = -1;
        modes();
        oldStart = -1;
        requestLayout();
        invalidate();
    }

    int lyricsColour() {
        return androidx.core.graphics.ColorUtils.calculateContrast(Color.WHITE, palette.base) >= 4.5
                ? palette.base : androidx.core.graphics.ColorUtils.blendARGB(palette.base, Color.BLACK, .61f);
    }

    void collapse(Runnable run) {
        down.setContentDescription("Show artwork");
        down.setOnClickListener(v -> run.run());
        down.setOnLongClickListener(v -> { controls.minimize(); return true; });
    }

    void lyrics(boolean showing) { page(showing,false,true); }

    void page(boolean showing, boolean upcoming, boolean minimize) {
        if (showing == words && upcoming == queueOpen && minimize == simpleClose) return;
        words = showing;
        queueOpen = upcoming;
        simpleClose = minimize;
        boolean compact = words || upcoming;
        lyrics.style(palette, words, false);
        queue.style(palette, upcoming, false);
        down.setVisibility(upcoming ? GONE : VISIBLE);
        syncShortcut();
        down.setContentDescription(minimize ? "Minimize player" : words ? "Close lyrics" : "Show artwork");
        for (View v : new View[]{title, artist}) v.setVisibility(compact ? GONE : VISIBLE);
        star.setVisibility(!compact && actions ? VISIBLE : GONE);
        add.setVisibility(!compact && actions ? VISIBLE : GONE);
        requestLayout();
        invalidate();
    }

    private void modes() {
        Context c = getContext();
        int mode = MeeTune.playMode(c);
        if (mode == lastMode) return;
        lastMode = mode;
        shuffle.style(palette, MeeTune.shuffle(c), false);
        boolean one = mode == MeeTune.PLAY_MODES[2], stop = mode == MeeTune.PLAY_MODES[3];
        repeat.icon(one ? Icon.ONE : stop ? Icon.STOP : Icon.REPEAT);
        repeat.style(palette, one || stop, false);
    }

    void saved(boolean found) {
        if (found == saved) return;
        saved = found;
        add.icon(found ? Icon.CHECK : Icon.ADD);
        add.style(palette,found,true);
    }

    private void playState() { play.icon(controls.playing() ? Icon.PAUSE : Icon.PLAY); }

    void names(CharSequence track, CharSequence by) {
        if (!TextUtils.equals(title.getText(), track)) title.setText(track);
        if (!TextUtils.equals(artist.getText(), by)) artist.setText(by);
    }

    void update(boolean liked, CharSequence device, CharSequence codec, int rate) {
        update(liked, device, codec, rate, controls.position(), controls.duration(), controls.playing(), controls.live());
    }

    // Use the same clock sample as the stage and lyrics, even during rapid tracks or seeks.
    void update(boolean liked, CharSequence device, CharSequence codec, int rate,
                long position, long length, boolean playing, boolean live) {
        if (wasLiked == null || wasLiked != liked) {
            star.icon(liked ? Icon.STARRED : Icon.STAR);
            star.style(palette, liked, true);
            wasLiked = liked;
        }
        if (!TextUtils.equals(output.getText(), device)) output.setText(device);
        if (lastRate != rate || !TextUtils.equals(lastCodec, codec)) {
            lastRate = rate;
            lastCodec = codec == null ? null : codec.toString();
            String spec = rate > 0 ? (rate % 1000 == 0 ? String.valueOf(rate/1000) : String.valueOf(rate/100 / 10f))
                    + " kHz" : "";
            if (!TextUtils.isEmpty(codec)) spec += (spec.isEmpty() ? "" : " · ") + codec;
            if (!TextUtils.equals(format.getText(), spec)) format.setText(spec);
        }
        duration = length;
        bar.setEnabled(duration > 0 && !live);
        if (!scrubbing) {
            long time = Math.max(0, position);
            bar.setProgress(live ? bar.getMax() : duration > 0
                    ? (int) Math.min(bar.getMax(), time * bar.getMax() / duration) : 0);
            times(time, live);
        }
        modes();
        play.icon(playing ? Icon.PAUSE : Icon.PLAY);
    }

    private long elapsedSecond = -1, remainingSecond = -1;
    private boolean lastTotal, lastLive;

    private void times(long time, boolean live) {
        long elapsedNow = Math.max(0,time/1000);
        long restNow = duration <= 0 ? -1 : Math.max(0,(total ? duration : duration-time)/1000);
        if (elapsedNow == elapsedSecond && restNow == remainingSecond
                && lastTotal == total && lastLive == live) return;
        elapsedSecond = elapsedNow;
        remainingSecond = restNow;
        lastTotal = total;
        lastLive = live;
        String now = live ? "LIVE" : clock(time);
        String rest = live || duration <= 0 ? "" : total ? clock(duration) : "−" + clock(duration - time);
        if (!TextUtils.equals(elapsed.getText(), now)) elapsed.setText(now);
        if (!TextUtils.equals(remaining.getText(), rest)) remaining.setText(rest);
    }

    private static String clock(long millis) {
        long s = Math.max(0, millis / 1000);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private void at(View v, int x, int y, int width, int height) {
        LayoutParams lp = (LayoutParams) v.getLayoutParams();
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.width = Math.max(1, width);
        lp.height = Math.max(1, height);
    }

    void mixShortcut(boolean show) {
        mixVisible = show;
        syncShortcut();
    }

    private void syncShortcut() {
        // In portrait, lyrics and queue use their own header, above the scrolling page.
        boolean show = beside || !(words || queueOpen);
        if (hable != null) hable.setVisibility(show ? VISIBLE : GONE);
        if (stem != null) stem.setVisibility(show && mixVisible ? VISIBLE : GONE);
    }

    void beside(boolean value) {
        if (value == beside) return;
        beside = value;
        syncShortcut();
        requestLayout();
        invalidate();
    }

    int coverFoot() { return fadeTo; }

    int lyricsFoot() { return Math.max(0, fadeTo - dp(6)); }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        if (beside) {
            int inset = ((LayoutParams)getLayoutParams()).rightMargin;
            w = Math.max(1,(w-inset)/2);
        }
        ws = MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY);
        int usable = h - bottom;
        boolean compact = words || queueOpen;
        boolean shortScreen = usable-top < dp(480);
        int edge = Math.min(dp(21), w / 17);
        int right = w - edge;
        int foot = usable - Math.max(dp(25),Math.min(dp(60), usable / 13));
        int side = Math.min(dp(44), w / 7);
        int gap = Math.min(dp(57), w / 7);
        at(more, right-side, foot-side/2, side, side);
        at(queue, right-side-gap, foot-side/2, side, side);
        at(lyrics, right-side-2*gap, foot-side/2, side, side);
        at(cast, edge-dp(10), foot-side/2, side, side);
        at(output, edge+side-dp(8), foot-side/2, right-edge-side*2-2*gap, side);
        int progress = foot - Math.max(dp(39),Math.min(dp(54), usable / 15));
        boolean immersive = cinematic && !compact && !beside && usable - top >= dp(610) && w >= dp(300);
        int volumeY = progress;
        if (volume != null) {
            int show = immersive && showVolume ? VISIBLE : GONE;
            volume.setVisibility(show);
            quiet.setVisibility(show);
            loud.setVisibility(show);
            at(volume, edge+dp(30), volumeY-dp(24), w-2*edge-dp(60), dp(48));
            at(quiet, edge, volumeY-dp(10), dp(20), dp(20));
            at(loud, right-dp(20), volumeY-dp(10), dp(20), dp(20));
        }
        if (immersive) progress = Math.min((int)(usable*.66f), foot-dp(166));
        int barHeight = immersive ? dp(48) : dp(36);
        at(bar, edge, progress-barHeight/2, w-2*edge, barHeight);
        int labels = progress + (immersive ? dp(22) : -dp(24));
        at(elapsed, edge, labels-dp(12), dp(65), dp(24));
        at(remaining, right-dp(65), labels-dp(12), dp(65), dp(24));
        at(format, edge+dp(66), labels-dp(12), w-2*edge-dp(132), dp(24));
        int center = compact || shortScreen ? labels - dp(47) : labels - Math.min(dp(101), usable/9);
        if (immersive) center = (progress + volumeY)/2 + dp(5);
        int pad = Math.min(dp(immersive ? 48 : 44), w / 8);
        int stride = (w - edge*2 - pad) / 4;
        int size = Math.min(compact || shortScreen ? dp(42) : dp(60), stride);
        at(shuffle, edge, center-pad/2, pad, pad);
        at(repeat, right-pad, center-pad/2, pad, pad);
        at(previous, w/2-stride-size/2, center-size/2, size, size);
        at(play, (w-size)/2, center-size/2, size, size);
        at(next, w/2+stride-size/2, center-size/2, size, size);
        int mid = center - Math.max(dp(56),Math.min(dp(110), usable/8));
        if (immersive) mid = progress - dp(59);
        int badge = Math.min(dp(immersive ? 44 : 36), w/(immersive ? 8 : 10));
        // On short landscape windows the two header rows would collide. Keep the actions
        // together and let the title marquee between the collapse and assistant targets.
        boolean singleRow = !compact && hable != null && mid-top < dp(80);
        int textStart = singleRow ? edge+dp(44) : edge;
        boolean showMix = stem != null && stem.getVisibility() == VISIBLE;
        int textEnd = singleRow ? right-dp(showMix ? 104 : 52) : right;
        int labelW = textEnd-textStart-(actions ? 2*badge+dp(18) : 0);
        if (singleRow) mid = Math.max(mid, top+dp(28));
        at(title, textStart, mid-dp(28), labelW, dp(31));
        at(artist, textStart, mid+dp(3), labelW, dp(25));
        at(add, textEnd-badge, mid-badge/2, badge, badge);
        at(star, textEnd-2*badge-dp(8), mid-badge/2, badge, badge);
        at(down, singleRow ? edge : (w-dp(40))/2, top+dp(3), dp(40), dp(32));
        if (hable != null) at(hable, right-dp(48), top+dp(3), dp(48), dp(48));
        if (showMix) at(stem, singleRow ? right-dp(100) : edge, top+dp(3), dp(48), dp(48));
        int fade = washStyle == 2 ? dp(66) : washStyle == 1 ? dp(145) : dp(107);
        fadeFrom = compact ? center - dp(56) : mid - Math.min(fade, usable/6);
        fadeTo = compact ? center - dp(24) : mid + dp(42);
        if (oldStart != fadeFrom || oldEnd != fadeTo) {
            oldStart = fadeFrom;
            oldEnd = fadeTo;
            if (immersive && shade != 0 && palette.base == shade) {
                int field = Color.rgb(Color.red(shade) * 5 / 8, Color.green(shade) * 5 / 8, Color.blue(shade) * 5 / 8);
                float stop = Math.min(.86f, (fadeTo - fadeFrom) / (float)Math.max(1, h - fadeFrom));
                wash.setShader(new LinearGradient(0, fadeFrom, 0, h, new int[]{
                        Joi.alpha(shade, 0), Joi.alpha(shade, 95), Joi.alpha(shade, 230), shade, field},
                        new float[]{0, .37f*stop, .69f*stop, stop, 1}, Shader.TileMode.CLAMP));
            } else {
                wash.setShader(new LinearGradient(0, fadeFrom, 0, fadeTo, new int[]{
                        Joi.alpha(palette.base,0), Joi.alpha(palette.base, 70),
                        Joi.alpha(palette.base, 220), palette.base}, new float[]{0, .38f, .68f, 1}, Shader.TileMode.CLAMP));
            }
        }
        super.onMeasure(ws, hs);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (beside) {
            canvas.drawColor(palette.base);
        } else {
            canvas.drawRect(0, fadeFrom, getWidth(), getHeight(), wash);
            transition.draw(canvas, this, fadeFrom, palette.ink);
        }
    }

    @Override public boolean onTouchEvent(android.view.MotionEvent event) {
        // The lyrics scroll underneath this gradient. Only the visible lines should accept taps.
        return ((words || queueOpen) && event.getY() >= fadeTo) || super.onTouchEvent(event);
    }

    private static final class Timeline extends SeekBar {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int ink;
        Timeline(Context context) {
            super(context);
            setMax(10000);
            setThumb(null);
            setProgressDrawable(null);
            setBackground(null);
            setPadding(0,0,0,0);
            setLayoutDirection(LAYOUT_DIRECTION_LTR);
        }
        void colour(int colour) { ink = colour; invalidate(); }
        @Override protected synchronized void onDraw(Canvas canvas) {
            float y = getHeight()/2f, r = Joi.dp(getContext(), 2);
            float x = r + (getWidth() - 2*r) * getProgress() / (float)Math.max(1, getMax());
            pen.setColor(Joi.alpha(ink, 75));
            canvas.drawRoundRect(0, y-r, getWidth(), y+r, r,r,pen);
            pen.setColor(ink);
            canvas.drawRoundRect(0, y-r, x, y+r, r,r,pen);
            float radius = isPressed() ? r*2.3f : r*1.5f;
            canvas.drawRoundRect(Math.max(0,x-radius), y-radius*2.4f, Math.min(getWidth(),x+radius),
                    y+radius*2.4f, radius, radius, pen);
        }
    }
}
