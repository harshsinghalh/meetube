package com.newtube.mobile.cinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Half;
import android.view.*;
import android.widget.FrameLayout;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Draws behind Media3. One outstanding async read, no full-size bitmap or decoder change. */
public final class LightStrip extends View implements Runnable, PixelCopy.OnPixelCopyFinishedListener {
    private final View picture;
    private final Supplier<Surface> source;
    private final BooleanSupplier playing;
    private final Handler main = new Handler(Looper.getMainLooper());
    // On older Android versions PixelCopy.request can block the caller until the GPU finishes.
    private final ExecutorService reader = Executors.newSingleThreadExecutor(r -> new Thread(r, "Cinema capture"));
    private final SharedPreferences prefs;
    private final EdgeColours colours;
    private final float[] rgb = new float[EdgeColours.WIDTH * EdgeColours.HEIGHT * 3];
    private final int[] input = new int[EdgeColours.WIDTH * EdgeColours.HEIGHT];
    private final int[] output = new int[EdgeColours.COUNT];
    private final int[] position = new int[2], origin = new int[2];
    private final Rect destination = new Rect();
    private final Rect row = new Rect();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shade = new Paint(Paint.DITHER_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean left, right, corners, sparkle, animate;
    private Bitmap capture, palette;
    private ShortBuffer samples, pixels;
    private boolean wide, stopped, ready, saving;
    private int interval, failures, lastHeight;
    private final int[] widths = new int[2];
    private final Shader[] fades = new Shader[2];
    private long lastDraw, nextCheck;
    private Shader ends;

    public static LightStrip attach(FrameLayout area, View frame, Supplier<Surface> source, BooleanSupplier playing) {
        SharedPreferences p = Cinema.prefs(area.getContext());
        if (frame == null || !Cinema.enabled(p, "edges")
                || !(p.getBoolean("left", true) || p.getBoolean("right", true))) return null;
        LightStrip strip = new LightStrip(area.getContext(), frame, source, playing);
        area.addView(strip, 0, new FrameLayout.LayoutParams(-1, -1));
        strip.post(strip);
        return strip;
    }

    private LightStrip(Context c, View picture, Supplier<Surface> source, BooleanSupplier playing) {
        super(c);
        this.picture = picture;
        this.source = source;
        this.playing = playing;
        prefs = Cinema.prefs(c);
        left = prefs.getBoolean("left", true);
        right = prefs.getBoolean("right", true);
        corners = prefs.getBoolean("corners", true);
        animate = Cinema.animations(c);
        sparkle = prefs.getBoolean("sparkle", false) && animate;
        colours = new EdgeColours(prefs.getBoolean("gradient", true), prefs.getBoolean("cuts", true),
                prefs.getBoolean("brightness", true), prefs.getInt("colour", 2),
                prefs.getInt("strength", 2), prefs.getInt("smooth", 1));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wide = Build.VERSION.SDK_INT >= 26 && prefs.getInt("precision", 0) == 0 &&
                Cinema.display(c).isWideColorGamut() && !Cinema.lowMemory(c);
        star.setStrokeCap(Paint.Cap.ROUND);
    }

    private void allocate() {
        Bitmap.Config config = wide ? Bitmap.Config.RGBA_F16 : Bitmap.Config.ARGB_8888;
        capture = Bitmap.createBitmap(EdgeColours.WIDTH, EdgeColours.HEIGHT, config);
        palette = Bitmap.createBitmap(2, EdgeColours.ZONES, config);
        if (wide) {
            samples = buffer(capture);
            pixels = buffer(palette);
        }
    }

    private static ShortBuffer buffer(Bitmap bitmap) {
        return ByteBuffer.allocateDirect(bitmap.getByteCount()).order(ByteOrder.nativeOrder()).asShortBuffer();
    }

    public void close() {
        stopped = true;
        reader.shutdown();
        removeCallbacks(this);
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }

    private boolean margins() {
        return getWidth() > getHeight() && picture.isShown() && picture.getWidth() > 0
                && picture.getWidth() < getWidth() - 2 && picture.getMatrix().isIdentity();
    }

    private void tune(long now) {
        if (now < nextCheck) return;
        nextCheck = now + 2000;
        saving = Cinema.conserve(getContext()) || Cinema.lowMemory(getContext());
        int mode = prefs.getInt("performance", 0);
        interval = saving || mode == 1 ? 160 : mode == 2 ? 83 : mode == 3 ? 33 :
                mode == 4 ? 17 : getDisplay() != null && getDisplay().getRefreshRate() >= 90 ? 33 : 50;
    }

    @Override public void run() {
        if (stopped) return;
        if (!isShown() || !margins() || !playing.getAsBoolean()) {
            postDelayed(this, 240);
            return;
        }
        tune(SystemClock.uptimeMillis());
        Surface s;
        try {
            s = source.get();
        } catch (IllegalArgumentException | IllegalStateException detached) {
            failed();
            return;
        }
        if (s == null || !s.isValid()) {
            failed();
            return;
        }
        try {
            if (capture == null) allocate();
            Bitmap buffer = capture;
            reader.execute(() -> {
                try {
                    PixelCopy.request(s, buffer, this, main);
                } catch (IllegalArgumentException | IllegalStateException released) {
                    main.post(this::failed);
                }
            });
        } catch (IllegalArgumentException | IllegalStateException e) {
            failed();
        }
    }

    private void failed() {
        if (stopped) return;
        if (++failures >= 3) {
            if (wide) {
                wide = false;
                capture = null;
            }
            ready = false;
            invalidate();
        }
        postDelayed(this, failures < 3 ? 125 : 1000);
    }

    @Override public void onPixelCopyFinished(int result) {
        if (stopped) return;
        if (result != PixelCopy.SUCCESS) {
            failed();
            return;
        }
        failures = 0;
        if (wide) {
            samples.clear();
            capture.copyPixelsToBuffer(samples);
        } else {
            capture.getPixels(input, 0, capture.getWidth(), 0, 0, capture.getWidth(), capture.getHeight());
        }
        for (int y = 0; y < EdgeColours.HEIGHT; y++) {
            for (int x = 0; x < 8; x++) {
                int i = y * EdgeColours.WIDTH + (x < 4 ? x : EdgeColours.WIDTH - 8 + x);
                for (int c = 0; c < 3; c++) {
                    rgb[3 * i + c] = wide ? Half.toFloat(samples.get(4 * i + c))
                            : ((input[i] >>> (16 - 8 * c)) & 255) / 255f;
                }
            }
        }
        colours.sample(rgb, interval);
        ready = true;
        postInvalidateOnAnimation();
        postDelayed(this, interval);
    }

    private static int channel(float f) { return Math.min(255, Math.round(255 * f)); }

    private void upload() {
        float[] v = colours.visible;
        if (wide) pixels.clear();
        for (int i = 0; i < EdgeColours.COUNT; i++) {
            int j = 3 * (i / 2 + i % 2 * EdgeColours.ZONES);
            if (wide) {
                pixels.put(Half.toHalf(v[j])).put(Half.toHalf(v[j + 1])).put(Half.toHalf(v[j + 2])).put(Half.toHalf(1f));
            } else {
                output[i] = Color.rgb(channel(v[j]), channel(v[j + 1]), channel(v[j + 2]));
            }
        }
        if (wide) {
            pixels.flip();
            palette.copyPixelsFromBuffer(pixels);
        } else palette.setPixels(output, 0, 2, 0, 0, 2, EdgeColours.ZONES);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!ready || !margins()) return;
        long now = SystemClock.uptimeMillis();
        boolean blending = colours.tick(animate ? Math.max(1, Math.min(32, now - lastDraw)) : 1000);
        lastDraw = now;
        if (blending) upload();
        getLocationInWindow(origin);
        picture.getLocationInWindow(position);
        int l = Math.max(0, Math.min(getWidth(), position[0] - origin[0]));
        int r = Math.max(0, getWidth() - l - picture.getWidth());
        boolean glints = sparkle && !saving && playing.getAsBoolean();
        drawSide(canvas, l, 0, left, glints, now);
        canvas.save();
        canvas.scale(-1, 1, getWidth() / 2f, 0);
        drawSide(canvas, r, 1, right, glints, now);
        canvas.restore();
        if (blending || glints) postInvalidateOnAnimation();
    }

    private void drawSide(Canvas canvas, int width, int side, boolean enabled, boolean glints, long now) {
        int height = getHeight();
        if (width <= 0) return;
        if (!enabled) {
            shade.setShader(null);
            shade.setColor(Color.BLACK);
            canvas.drawRect(0, 0, width, height, shade);
            return;
        }
        row.set(side, 0, side + 1, EdgeColours.ZONES);
        destination.set(0, 0, width, height);
        canvas.drawBitmap(palette, row, destination, paint);
        if (widths[side] != width) {
            widths[side] = width;
            fades[side] = new LinearGradient(0, 0, width, 0, new int[]{0xee000000, 0x9a000000, 0x24000000},
                    null, Shader.TileMode.CLAMP);
        }
        if (lastHeight != height) {
            lastHeight = height;
            ends = new LinearGradient(0, 0, 0, height, new int[]{0, 0x22000000, 0x22000000, 0},
                    new float[]{0, .22f, .78f, 1}, Shader.TileMode.CLAMP);
        }
        shade.setShader(fades[side]);
        canvas.drawRect(destination, shade);
        if (corners) {
            shade.setShader(ends);
            canvas.drawRect(destination, shade);
        }
        if (glints) {
            canvas.save();
            canvas.clipRect(destination);
            for (int n = 0; n < 7; n++) {
                double phase = now * .0017 + n * 2.39 + side;
                int zone = (5 * n + side) % EdgeColours.ZONES;
                int base = (side * EdgeColours.ZONES + zone) * 3;
                float[] v = colours.visible;
                float value = Math.max(v[base], Math.max(v[base + 1], v[base + 2]));
                float lit = value * (float) Math.pow(Math.max(0, Math.sin(phase)), 6);
                float x = width * (.6f + .32f * (float) Math.cos(n * 3.6));
                float y = (zone + .5f) * height / EdgeColours.ZONES;
                float radius = getResources().getDisplayMetrics().density * 6 * lit;
                star.setColor(Color.argb(Math.min(210, (int) (180 * lit)), 255, 255, 255));
                star.setStrokeWidth(Math.max(1, radius * .22f));
                canvas.drawLine(x - radius, y, x + radius, y, star);
                canvas.drawLine(x, y - radius * 1.4f, x, y + radius * 1.4f, star);
            }
            canvas.restore();
        }
    }
}
