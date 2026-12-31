package com.newtube.mobile.ui.aurora;

import android.animation.ValueAnimator;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.Choreographer;
import android.view.View;
import android.widget.ImageView;
import com.newtube.mobile.ui.meetune.MeeTuneEq;

import java.util.Objects;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import static com.newtube.mobile.ui.aurora.ArtworkScene.*;

/** One attachment-scoped overlay per active cover. Never holds a Glide bitmap or an audio player. */
public final class AuroraArtwork implements View.OnAttachStateChangeListener, ComponentCallbacks2,
        Choreographer.FrameCallback, SharedPreferences.OnSharedPreferenceChangeListener {
    private final ImageView view;
    private final Runnable reload;
    private final ArtworkOptions options;
    private final ArtworkStore store;
    private final Clock clock = new Clock();
    private final float[] bands = new float[MeeTuneEq.BANDS];
    private final LruCache<Long, ArtworkScene> scenes = new LruCache<>(16);
    private final PowerManager power;
    private final Context app;
    private ArtworkRenderer renderer;
    private ArtworkScene scene;
    private Tier tier = Tier.STATIC;
    private String track;
    private int requestId;
    private Future<?> loading;
    private boolean eligible, playing, attached, scheduled, video, allowMovie;
    private long nextCheck, trimUntil, downgradeUntil, previousFrame, interval;
    private int pressure, delayed;
    private float refresh;
    private final Paint fade = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF destination = new RectF();
    private Bitmap previous;
    private long started;

    public AuroraArtwork(ImageView view, Runnable onSourceChanged) {
        this.view = view;
        reload = onSourceChanged;
        app = view.getContext().getApplicationContext();
        options = new ArtworkOptions(app);
        store = new ArtworkStore(app, options.prefs);
        power = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        view.addOnAttachStateChangeListener(this);
        if (view.isAttachedToWindow()) onViewAttachedToWindow(view);
    }

    public boolean enabled() { return options.enabled; }
    public int shade() { return enabled() && scene != null ? scene.shade : 0; }
    public boolean volume() { return enabled() && options.volume; }

    public boolean blends() {
        return enabled() && (tier == Tier.BALANCED || tier == Tier.ULTRA)
                && view.isShown() && view.hasWindowFocus() && view.getWindowVisibility() == View.VISIBLE;
    }

    /** The caller supplies a bounded copy independent of Glide. Drop it even if the next load fails. */
    public void transition(Drawable cover) {
        previous = cover instanceof BitmapDrawable image ? image.getBitmap() : null;
        started = SystemClock.uptimeMillis();
        view.invalidate();
    }

    public boolean allowsVideo() { return allowMovie; }
    public boolean runVideo(boolean playing) { return allowMovie && (playing || !options.pause); }

    @Override public void onViewAttachedToWindow(View v) {
        if (attached) return;
        attached = true;
        options.prefs.registerOnSharedPreferenceChangeListener(this);
        app.registerComponentCallbacks(this);
        onSharedPreferenceChanged(options.prefs, null);
    }

    @Override public void onViewDetachedFromWindow(View v) {
        if (!attached) return;
        attached = false;
        options.prefs.unregisterOnSharedPreferenceChangeListener(this);
        app.unregisterComponentCallbacks(this);
        cancelClip();
        stop();
        scenes.evictAll();
        renderer = null;
        scene = null;
    }

    @Override public void onTrimMemory(int level) {
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            stop();
            scenes.evictAll();
        } else if (level >= TRIM_MEMORY_RUNNING_MODERATE) {
            pressure = level >= TRIM_MEMORY_RUNNING_CRITICAL ? 2 : 1;
            trimUntil = SystemClock.uptimeMillis() + 30_000;
            nextCheck = 0;
            if (pressure == 2) {
                stop();
                scenes.evictAll();
            }
        }
    }

    @Override public void onLowMemory() { onTrimMemory(TRIM_MEMORY_RUNNING_CRITICAL); }
    @Override public void onConfigurationChanged(Configuration c) { nextCheck = 0; }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (!attached) return;
        boolean wasEnabled = enabled();
        boolean wasMovie = allowMovie;
        String old = options.digest;
        options.read(track);
        if (options.enabled && scene == null) cover(view.getDrawable());
        nextCheck = 0;
        budget(false);
        if (wasEnabled != enabled() || wasMovie != allowMovie || !Objects.equals(old, options.digest)) {
            if (track != null) reload.run();
        }
        schedule();
        view.invalidate();
    }

    public void track(String id) {
        cancelClip();
        stop();
        track = ArtworkOptions.trackKey(id);
        options.read(track);
        clock.reset();
        scene = null;
        nextCheck = 0;
        budget(false);
    }

    public void cancelClip() {
        requestId++;
        if (loading != null) loading.cancel(true);
        loading = null;
    }

    /** Only the current track may consume an asynchronous resolution. */
    public void clip(Consumer<Uri> ready) {
        cancelClip();
        if (!allowMovie || options.digest == null) {
            ready.accept(null);
            return;
        }
        int seq = requestId;
        loading = store.find(options.digest, uri -> {
            if (attached && requestId == seq && allowMovie) {
                loading = null;
                ready.accept(uri);
            }
        });
    }

    public void cover(Drawable drawable) {
        scene = null;
        if (!enabled() || !(drawable instanceof BitmapDrawable photo)) return;
        Bitmap bitmap = photo.getBitmap();
        if (bitmap == null || bitmap.isRecycled()
                || (Build.VERSION.SDK_INT >= 26 && bitmap.getConfig() == Bitmap.Config.HARDWARE)) return;
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        if (w == 0 || h == 0) return;
        float ratio = view.getHeight() == 0 ? 1 : view.getWidth() / (float)view.getHeight();
        long key = ((long) bitmap.getGenerationId() << 32) | Float.floatToIntBits(ratio) & 0xffffffffL;
        scene = scenes.get(key);
        if (scene == null) {
            float cw = Math.min(w, h * ratio), ch = Math.min(h, w / Math.max(.01f, ratio));
            int[] rgb = new int[COLS * ROWS];
            for (int j = 0; j < ROWS; j++) {
                int y = Math.min(h - 1, (int)((h - ch) * .5f + ch * (j + .5f) / ROWS));
                for (int i = 0; i < COLS; i++) {
                    int x = Math.min(w - 1, (int)((w - cw) * .5f + cw * (i + .5f) / COLS));
                    rgb[j * COLS + i] = bitmap.getPixel(x, y);
                }
            }
            scene = new ArtworkScene(rgb);
            scenes.put(key, scene);
        }
        if (renderer == null) renderer = new ArtworkRenderer();
        renderer.prepare(scene, track == null ? 0 : track.hashCode());
        schedule();
    }

    /** Called with the existing playback clock. Slow system queries never run in the drawing loop. */
    public void update(boolean eligible, boolean playing, boolean video) {
        if (!enabled() || !attached) return;
        this.eligible = eligible;
        this.playing = playing;
        this.video = video;
        budget(true);
        schedule();
    }

    private void budget(boolean changed) {
        long now = SystemClock.uptimeMillis();
        if (nextCheck > now) return;
        nextCheck = now + 1500;
        boolean allowed = options.motion() && systemMotion(app);
        int thermal = allowed && power != null && Build.VERSION.SDK_INT >= 29 ? power.getCurrentThermalStatus() : 0;
        boolean saver = options.save || (allowed && power != null && power.isPowerSaveMode());
        Tier before = tier;
        tier = tier(allowed, saver, thermal, now < trimUntil ? pressure : 0, now < downgradeUntil
                || com.newtube.mobile.MediaWorkload.busy(), options.rate);
        refresh = view.getDisplay() == null ? 60f : view.getDisplay().getRefreshRate();
        interval = intervalNanos(tier, refresh);
        boolean previous = allowMovie;
        allowMovie = options.video() && (tier == Tier.ULTRA || tier == Tier.BALANCED);
        if (changed && previous != allowMovie) reload.run();
        if (before != tier) view.invalidate();
    }

    static boolean systemMotion(Context c) {
        return Build.VERSION.SDK_INT >= 26 ? ValueAnimator.areAnimatorsEnabled() :
                android.provider.Settings.Global.getFloat(c.getContentResolver(),
                        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0;
    }

    private boolean visible() {
        return attached && eligible && view.getWindowVisibility() == View.VISIBLE
                && view.isShown() && view.hasWindowFocus() && view.getAlpha() > 0 && view.getImageAlpha() > 0;
    }

    public void stop() {
        previous = null;
        eligible = false;
        suspend();
    }

    private void suspend() {
        if (scheduled) Choreographer.getInstance().removeFrameCallback(this);
        scheduled = false;
        clock.suspend();
        previousFrame = 0;
        delayed = 0;
    }

    private void schedule() {
        if (tier == Tier.STATIC || !enabled() || video || scene == null || options.intensity == 0
                || (!options.front && !options.back) || (!playing && options.pause) || !visible()) {
            suspend();
        } else if (!scheduled) {
            scheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    @Override public void doFrame(long frameTimeNanos) {
        scheduled = false;
        schedule();
        if (!scheduled) return;
        if (tier != Tier.EFFICIENT && previousFrame > 0 && refresh > 1) {
            if (frameTimeNanos - previousFrame > 1_750_000_000d / refresh) delayed += 3;
            else if (delayed > 0) delayed--;
            if (delayed >= 12) {
                downgradeUntil = SystemClock.uptimeMillis() + 15_000;
                nextCheck = 0;
                delayed = 0;
            }
        }
        previousFrame = frameTimeNanos;
        if (clock.advance(frameTimeNanos, interval)) view.invalidate();
    }

    public void draw(Canvas canvas) {
        if (tier == Tier.STATIC || video || view.getImageAlpha() < 255) {
            previous = null;
            return;
        }
        if (scene != null && eligible) drawScene(canvas);
        if (previous == null) return;
        int alpha = ArtworkWash.remaining(started, 300);
        if (alpha <= 0 || !blends() || previous.isRecycled()) {
            previous = null;
            return;
        }
        float scale = Math.max(view.getWidth() / (float)previous.getWidth(),
                view.getHeight() / (float)previous.getHeight());
        float x = (view.getWidth() - previous.getWidth() * scale) / 2;
        float y = (view.getHeight() - previous.getHeight() * scale) / 2;
        destination.set(x, y, view.getWidth() - x, view.getHeight() - y);
        fade.setAlpha(alpha);
        canvas.drawBitmap(previous, null, destination, fade);
        view.postInvalidateOnAnimation();
    }

    private void drawScene(Canvas canvas) {
        float bass = 0;
        if (playing && options.reactive) {
            MeeTuneEq.bands(bands);
            bass = (bands[0] + bands[1] + bands[2]) / 3f;
        }
        renderer.draw(canvas, view.getWidth(), view.getHeight(), options, tier, clock.phase(), bass);
    }
}
