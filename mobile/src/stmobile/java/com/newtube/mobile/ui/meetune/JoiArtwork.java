package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.BitmapImageViewTarget;
import com.newtube.mobile.ui.playback.MeeTunePlayerSkin;
import java.util.function.IntConsumer;

import static com.newtube.mobile.ui.meetune.Joi.Option;

/** Cover chosen through Android's document picker, or the album's own image.
 * A loop never takes audio focus. It is released on scroll, window changes and pause. */
final class JoiArtwork extends FrameLayout implements DefaultLifecycleObserver {
    private final ImageView image;
    private final Matrix matrix = new Matrix();
    private final float focus;
    private static final long[] PERIODS = {24000, 15500, 9500};
    private static final float[] SATURATION = {1f, 0f, 1.52f, .7f, .42f};
    private boolean moves, spatial, fit;
    private float pan = .5f, vertical, zoom = 1f, degrees;
    private float saturation = 1f;
    private int exposure, warmth, contrast;
    private int requestId;
    private long cycle;
    private final long start = SystemClock.uptimeMillis();
    private PlayerView surface;
    private Uri video;
    private ExoPlayer loop;
    private final Runnable openVideo = this::startVisibleVideo;
    private boolean resumed, failed;
    private String fallback;
    private final Detail detail;
    private final IntConsumer colour;
    private final Lifecycle lifecycle;

    JoiArtwork(Context c, String title, Detail detail, IntConsumer colour) {
        super(c);
        this.detail = detail;
        this.colour = colour;
        lifecycle = c instanceof LifecycleOwner ? ((LifecycleOwner)c).getLifecycle() : null;
        focus = .5f * Option.CROP.value(c);
        vertical = focus;
        moves = Joi.animate(c);
        cycle = PERIODS[Option.SPEED.value(c)];
        image = new ImageView(c);
        image.setContentDescription(title);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setImageDrawable(new MeeTuneCover(title));
        addView(image, new LayoutParams(-1, -1));
    }

    void design(JoiStyle style) {
        int motion = style.range("motion",0,3);
        boolean animate = motion != 1 && Joi.animate(getContext());
        boolean restart = moves != animate;
        moves = animate;
        cycle = motion < 2 ? PERIODS[Option.SPEED.value(getContext())] : motion == 2 ? 18000 : 9000;
        // Freeze style values for the frame callback. The editor mutates the same
        // JSONObject while dragging, but commits a preview at most once per frame.
        spatial = style.get("spatial") == 1;
        fit = style.get("crop") == 2;
        zoom = 1f + style.range("zoom",0,65)*.01f;
        degrees = style.range("tilt",-15,15);
        pan = .5f + style.range("pan",-50,50)*.01f;
        vertical = style.get("focus") == 0 ? focus : (style.range("focus",1,3)-1)*.5f;
        filter(style);
        frame();
        if (restart) {
            removeCallbacks(tick);
            if (moves && resumed && isAttachedToWindow() && isShown() && hasWindowFocus() && loop == null)
                postOnAnimation(tick);
        }
    }

    private void filter(JoiStyle style) {
        int mode = style.range("filter",0,4);
        float sat = SATURATION[mode] * (1f + style.range("saturation",-100,100)*.01f);
        int light = style.range("light",-60,60);
        int warm = (mode == 3 ? 22 : mode == 4 ? -22 : 0) + style.range("warmth",-40,40);
        int amount = style.range("contrast",-40,50);
        if (sat == saturation && light == exposure && warm == warmth && amount == contrast) return;
        saturation = sat;
        exposure = light;
        warmth = warm;
        contrast = amount;
        if (sat == 1f && light == 0 && warm == 0 && amount == 0) {
            image.clearColorFilter();
            return;
        }
        android.graphics.ColorMatrix matrix = new android.graphics.ColorMatrix();
        matrix.setSaturation(sat);
        float k = 1 + amount*.01f;
        float bias = light + (1-k)*128;
        matrix.postConcat(new android.graphics.ColorMatrix(new float[]{
            k,0,0,0,bias+warm, 0,k,0,0,bias, 0,0,k,0,bias-warm, 0,0,0,1,0}));
        image.setColorFilter(new android.graphics.ColorMatrixColorFilter(matrix));
    }

    void load(String url, String picked, boolean isVideo) {
        fallback = url;
        Uri local = picked != null ? Uri.parse(picked) : null;
        Uri next = isVideo && Option.VIDEO.on(getContext()) ? local : null;
        if (!java.util.Objects.equals(video, next)) {
            release();
            video = next;
            failed = false;
        }
        poster(local == null ? url : local, local != null);
        sync();
    }

    private void poster(Object model, boolean custom) {
        int request = ++requestId;
        Glide.with(image).asBitmap().load(model).override(1152, 1152).disallowHardwareConfig()
                .placeholder(image.getDrawable()).dontAnimate().into(new BitmapImageViewTarget(image) {
                    @Override protected void setResource(Bitmap bitmap) {
                        super.setResource(bitmap);
                        detail.bitmap(bitmap);
                        if (bitmap != null) {
                            colour.accept(MeeTunePlayerSkin.accent(new BitmapDrawable(getResources(), bitmap)));
                            frame();
                        }
                    }
                    @Override public void onLoadFailed(android.graphics.drawable.Drawable error) {
                        super.onLoadFailed(error);
                        if (custom) image.post(() -> {
                            if (request == requestId && isAttachedToWindow()) poster(fallback, false);
                        });
                    }
                });
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!resumed || !isShown() || !hasWindowFocus() || !moves || loop != null) return;
            frame();
            postOnAnimation(this);
        }
    };

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) sync();
        else {
            removeCallbacks(tick);
            removeCallbacks(openVideo);
            if (loop != null) loop.pause();
        }
    }

    private void frame() {
        if (image.getDrawable() == null) return;
        float w = getWidth(), h = getHeight();
        int iw = image.getDrawable().getIntrinsicWidth(), ih = image.getDrawable().getIntrinsicHeight();
        if (iw <= 0 || ih <= 0 || w <= 0 || h <= 0) return;
        double t = (SystemClock.uptimeMillis() - start) * Math.PI * 2 / cycle;
        if (spatial && moves) t += getY()*.001f;
        float drift = moves ? (float)(1.035 - .035 * Math.cos(t)) : 1;
        float scale = (fit ? Math.min(w / iw, h / ih) : Math.max(w / iw, h / ih)) * drift * zoom;
        // Rotate around the image center, expanding enough to keep corners covered.
        if (degrees != 0 && !fit) {
            double radians = Math.toRadians(Math.abs(degrees));
            scale *= Math.cos(radians) + Math.sin(radians) * Math.max(w/h,h/w);
        }
        float wave = moves ? (float)Math.sin(t) : 0;
        float horizontal = degrees == 0 ? pan + .13f * wave : .5f;
        matrix.setScale(scale, scale);
        matrix.postTranslate((w - iw * scale) * Math.min(1,Math.max(0,horizontal)),
                (h - ih * scale) * (degrees == 0 ? vertical : .5f)
                + (spatial ? wave*h*.012f : 0));
        if (degrees != 0) matrix.postRotate(degrees,w/2,h/2);
        image.setImageMatrix(matrix);
    }

    private final Path softwareClip = new Path();
    @Override protected void dispatchDraw(Canvas canvas) {
        if (!canvas.isHardwareAccelerated() && getClipToOutline()) {
            int pass = canvas.save();
            canvas.clipPath(softwareClip);
            super.dispatchDraw(canvas);
            canvas.restoreToCount(pass);
        } else super.dispatchDraw(canvas);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        softwareClip.rewind();
        float r = Joi.dp(getContext(), 16);
        softwareClip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
        frame();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (lifecycle != null) lifecycle.addObserver(this);
        sync();
    }

    @Override protected void onDetachedFromWindow() {
        if (lifecycle != null) lifecycle.removeObserver(this);
        resumed = false;
        release();
        super.onDetachedFromWindow();
    }

    @Override public void onResume(LifecycleOwner owner) { resumed = true; sync(); }
    @Override public void onPause(LifecycleOwner owner) { resumed = false; release(); }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (image == null) return;
        if (visible) sync();
        else release();
    }

    private void release() {
        removeCallbacks(openVideo);
        removeCallbacks(tick);
        if (surface != null) {
            surface.setPlayer(null);
            surface.setVisibility(GONE);
        }
        if (loop != null) {
            loop.release();
            loop = null;
        }
    }

    private void sync() {
        removeCallbacks(openVideo);
        removeCallbacks(tick);
        if (!resumed || !isAttachedToWindow() || getWindowVisibility() != VISIBLE || !isShown()) {
            release();
            return;
        }
        if (video == null || failed || !MeeTuneCanvas.mayMove(getContext())) {
            if (loop != null) release();
            if (moves && hasWindowFocus()) postOnAnimation(tick);
            return;
        }
        if (!hasWindowFocus()) return;
        if (loop != null) {
            if (!loop.getPlayWhenReady()) loop.play();
            return;
        }
        // A recycled header may leave the screen immediately. Let its poster
        // paint first and avoid creating and tearing down a decoder on a fling.
        postDelayed(openVideo,160);
    }

    private void startVisibleVideo() {
        if (!resumed || !isAttachedToWindow() || getWindowVisibility() != VISIBLE || !isShown()
                || !hasWindowFocus() || video == null || failed || loop != null) return;
        if (!MeeTuneCanvas.mayMove(getContext())) {
            sync();
            return;
        }
        try {
            if (surface == null) {
                surface = (PlayerView) inflate(getContext(), com.liskovsoft.smartyoutubetv2.tv.R.layout.joi_loop, null);
                surface.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
                addView(surface, new LayoutParams(-1, -1));
            }
            ExoPlayer player = new ExoPlayer.Builder(getContext()).build();
            loop = player;
            player.setVolume(0f);
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build());
            player.setRepeatMode(Player.REPEAT_MODE_ONE);
            player.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (loop == player) surface.setAlpha(1f);
                }
                @Override public void onPlayerError(PlaybackException error) {
                    post(() -> { if (loop == player) fallback(); });
                }
            });
            surface.setAlpha(0f);
            surface.setVisibility(VISIBLE);
            surface.setPlayer(player);
            com.newtube.mobile.ui.vision.Vision.bind(surface);
            player.setMediaItem(MediaItem.fromUri(video));
            player.prepare();
            player.play();
        } catch (RuntimeException e) {
            fallback();
        }
    }

    private void fallback() {
        failed = true;
        release();
        sync();
    }

    /** Reveal successive crops through a moving outline. The artwork stays owned by Glide. */
    static final class Detail extends FrameLayout {
        private final JoiStripLoop clip;
        private final JoiCutIn scene;
        private JoiPortrait portrait;

        void enablePlayerSource() {
            if (effect == 4 && style != 3 && motion && Option.CONTENT.value(getContext()) != 2)
                portrait = new JoiPortrait(this);
        }

        void player(View surface,boolean playing) {
            if (playing != (pausedAt == 0)) {
                long now = SystemClock.uptimeMillis();
                if (playing) started += now - pausedAt;
                pausedAt = playing ? 0 : now;
                invalidate();
            }
            if(portrait!=null)portrait.source(surface,playing);
        }

        private void syncPortrait() {
            if (portrait != null) portrait.visible(customUri == null && isAttachedToWindow()
                    && hasWindowFocus() && getWindowVisibility() == VISIBLE && isShown());
        }
        private final int tone;
        private final boolean sound;
        private long lastTap;
        private final Path shape = new Path(), shard = new Path(), flash = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final int style, period, effect;
        private final Paint streak = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix translation = new Matrix();
        private android.graphics.Shader glow;
        private final boolean motion;
        private long started = SystemClock.uptimeMillis(), pausedAt;
        private Bitmap cover, custom;
        private String customUri;
        private final com.bumptech.glide.request.target.CustomTarget<Bitmap> target =
                new com.bumptech.glide.request.target.CustomTarget<Bitmap>(1024,512) {
                    @Override public void onResourceReady(Bitmap bitmap,
                            com.bumptech.glide.request.transition.Transition<? super Bitmap> transition) {
                        custom = bitmap;
                        invalidate();
                    }
                    @Override public void onLoadCleared(android.graphics.drawable.Drawable image) {
                        custom = null;
                        invalidate();
                    }
                };

        void custom(String id) {
            String key = Joi.stripKey(getContext(),id);
            String uri = style == 3 ? null : MeeTune.prefs(getContext()).getString("joi_strip:" + key,null);
            boolean loop = uri != null && uri.startsWith("content://") && motion && Option.STRIP_LOOP.on(getContext())
                    && MeeTune.prefs(getContext()).getBoolean("joi_strip_video:" + key,false);
            clip.source(loop ? uri : null);
            if (android.text.TextUtils.equals(customUri, uri)) return;
            if (customUri != null) Glide.with(getContext().getApplicationContext()).clear(target);
            customUri = uri;
            syncPortrait();
            loadStrip();
        }

        private void loadStrip() {
            if (customUri != null && isAttachedToWindow()) {
                Glide.with(getContext().getApplicationContext()).asBitmap().load(customUri)
                        .disallowHardwareConfig().into(target);
            }
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            clip.attach();
            syncPortrait();
            loadStrip();
        }

        @Override public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            if (clip != null) clip.visible(visible);
            if (!visible && portrait!=null) portrait.visible(false);
            else syncPortrait();
            if (visible) invalidate();
        }
        @Override protected void onDetachedFromWindow() {
            clip.detach();
            if (portrait!=null) portrait.visible(false);
            if (customUri != null) Glide.with(getContext().getApplicationContext()).clear(target);
            super.onDetachedFromWindow();
        }

        Detail(Context c) {
            super(c);
            style = Option.RIBBON.value(c);
            effect = Option.EFFECT.value(c);
            scene = effect < 4 || style == 3 ? null :
                    new JoiCutIn(effect,style,Option.FRAGMENTS.value(c),Option.PORTRAITS.on(c));
            clip = new JoiStripLoop(this);
            sound = Option.SFX.on(c);
            tone = Option.TONE.value(c);
            setSoundEffectsEnabled(sound);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setFocusable(true);
            setContentDescription("Open player controls");
            period = new int[]{4500, 2800, 1650}[Option.SPEED.value(c)];
            motion = Joi.animate(c) && !com.newtube.mobile.cinema.Cinema.conserve(c);
            edge.setColor(0xdfffffff);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, Joi.dp(c, 1)));
            if (style == 3) setVisibility(GONE);
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            if (w == 0 || h == 0 || scene != null || style == 3) return;
            // The strip silhouette and glint depend only on its size. Translate
            // the shard at draw time without rebuilding the three paths.
            shape.rewind();
            if (style == 1) {
                box.set(0, .18f*h, w, .86f*h);
                shape.addRoundRect(box, 5, 5, Path.Direction.CW);
            } else if (style == 2) {
                shape.moveTo(0, .69f*h); shape.lineTo(.14f*w, .53f*h);
                shape.lineTo(.11f*w, .49f*h); shape.lineTo(.74f*w, .16f*h);
                shape.lineTo(.68f*w, .06f*h); shape.lineTo(w, .12f*h);
                shape.lineTo(.87f*w, .43f*h); shape.lineTo(.94f*w, .49f*h);
                shape.lineTo(.63f*w, .72f*h); shape.lineTo(.68f*w, .63f*h);
                shape.lineTo(.09f*w, .94f*h); shape.close();
            } else {
                shape.moveTo(0, h*.16f); shape.quadTo(w*.35f,h*.35f,w*.68f,h*.17f);
                shape.lineTo(w*.78f, h*.02f); shape.lineTo(w*.74f,h*.19f);
                shape.lineTo(w*.95f,h*.07f); shape.lineTo(w*.90f,h*.23f);
                shape.lineTo(w,h*.17f); shape.lineTo(w,h*.90f);
                shape.lineTo(w*.83f,h*.85f); shape.lineTo(w*.77f,h*.98f);
                shape.lineTo(w*.79f,h*.85f); shape.quadTo(w*.4f,h*.8f,0,h*.91f); shape.close();
            }
            if (style != 1) {
                shard.rewind();
                shard.moveTo(0, h); shard.lineTo(h*.54f, 0);
                shard.lineTo(h*.79f, 0); shard.lineTo(h*.25f,h);
                shard.close();
                flash.rewind();
                flash.moveTo(.6f*w,.48f*h); flash.lineTo(.81f*w,.04f*h);
                flash.lineTo(.75f*w,.43f*h); flash.lineTo(.89f*w,.29f*h);
                flash.lineTo(.74f*w,.94f*h);
            }
            if (effect == 3) return;
            glow = effect == 2
                ? new android.graphics.RadialGradient(0, h*.48f, w*.34f,
                    new int[]{0xbaffffff,0x6099eaff,0x40e4aaff,0}, null, android.graphics.Shader.TileMode.CLAMP)
                : new android.graphics.LinearGradient(-w*.23f, 0, w*.18f, h*.32f,
                    new int[]{0,0x345fdcff,0xb5ffffff,0x48ffa9ec,0}, new float[]{0,.4f,.49f,.56f,1},
                    android.graphics.Shader.TileMode.CLAMP);
        }

        // Local coordinates keep all shader and path storage out of the frame loop.
        private void overlay(Canvas canvas, int w, int h, float phase) {
            if (glow == null || !motion) return;
            float x = w * (phase * 1.86f - .43f);
            translation.setTranslate(x,0);
            glow.setLocalMatrix(translation);
            streak.setShader(glow);
            canvas.drawRect(0,0,w,h,streak);
            streak.setShader(null);
            if (effect == 2) return;
            for (int i = 0; i < (effect == 1 ? 15 : 6); i++) {
                float t = (phase * (effect == 1 ? 2 : 1) + i * .382f) % 1f;
                float y = h * (.09f + ((i*29)%83) * .01f);
                float end = (t*1.6f-.26f)*w;
                streak.setColor(i%3 == 0 ? 0x9affffff : 0x748de9ff);
                streak.setStrokeWidth(Math.max(1f, h * (i%3 == 0 ? .023f : .012f)));
                float length = w * (effect == 1 ? .25f : .038f) * (.65f + i%4*.13f);
                canvas.drawLine(end-length,y+h*.05f,end,y,streak);
                if (effect == 0) canvas.drawLine(end,y-h*.046f,end,y+h*.046f,streak);
            }
        }

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            syncPortrait();
            if (focused && motion) postInvalidateOnAnimation();
        }

        void bitmap(Bitmap b) {
            cover = b;
            if (portrait!=null) portrait.cover(b);
            invalidate();
        }

        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) { return true; }

        @Override public boolean performClick() {
            if (!sound || tone == 0) return super.performClick();
            long now = SystemClock.uptimeMillis();
            if (lastTap == 0 || now-lastTap >= 160) {
                lastTap = now;
                com.newtube.mobile.ui.common.RefreshFeedback.sound(getContext(),tone == 1
                        ? com.liskovsoft.smartyoutubetv2.tv.R.raw.refresh_pop
                        : com.liskovsoft.smartyoutubetv2.tv.R.raw.bell_ding,.34f);
            }
            setSoundEffectsEnabled(false);
            try { return super.performClick(); }
            finally { setSoundEffectsEnabled(true); }
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            Bitmap cover = custom == null ? this.cover : custom;
            if (style == 3 || getWidth() < 1 || getHeight() < 1) return;
            boolean paused = pausedAt != 0 && customUri == null;
            if (scene != null) {
                long elapsed = motion ? (paused ? pausedAt : SystemClock.uptimeMillis()) - started + period/8 : period/5;
                int pass = canvas.save();
                scene.begin(canvas,cover,customUri != null,getWidth(),getHeight(),elapsed,period,motion,
                        customUri == null ? portrait : null);
                super.dispatchDraw(canvas);
                scene.finish(canvas,getWidth(),getHeight(),motion);
                canvas.restoreToCount(pass);
                if (motion && !paused && isShown() && getWindowVisibility() == VISIBLE && hasWindowFocus())
                    postInvalidateOnAnimation();
                return;
            }
            if (cover == null || cover.isRecycled()) {
                super.dispatchDraw(canvas);
                return;
            }
            int w = getWidth(), h = getHeight();
            long time = motion ? (paused ? pausedAt : SystemClock.uptimeMillis()) - started : period / 2;
            float phase = (time % period) / (float) period;
            float f = Math.min(1f, Math.min(phase, 1 - phase) * 5);
            float reveal = .014f + .986f * f * f * (3 - 2 * f);
            float y = .52f * h;
            int shot = (int)((time / period) % 3);
            canvas.save();
            canvas.scale(1f, reveal, w / 2f, y);
            canvas.save();
            canvas.clipPath(shape);
            float scale = Math.max(w * (custom == null ? 1.72f : 1.1f) / cover.getWidth(), h / (float)cover.getHeight());
            float left = (w - cover.getWidth()*scale) * (.23f + phase*.54f);
            float top = (h - cover.getHeight()*scale) * (custom != null ? .5f : .235f + shot*.19f);
            box.set(left, top, left + scale*cover.getWidth(), top + scale*cover.getHeight());
            canvas.drawBitmap(cover, null, box, paint);
            if (style != 1) {
                canvas.save();
                float cut = w*(.52f + .25f*phase);
                canvas.translate(cut,0);
                canvas.clipPath(shard);
                canvas.translate(-cut,0);
                box.offset(-w*.1f, h*.06f);
                canvas.drawBitmap(cover, null, box, paint);
                canvas.restore();
            }
            super.dispatchDraw(canvas);
            overlay(canvas, w, h, phase);
            canvas.restore();
            if (style != 1) {
                canvas.drawPath(flash, edge);
            }
            canvas.restore();
            if (motion && !paused && isShown() && getWindowVisibility() == VISIBLE && hasWindowFocus()) postInvalidateOnAnimation();
        }
    }
}
