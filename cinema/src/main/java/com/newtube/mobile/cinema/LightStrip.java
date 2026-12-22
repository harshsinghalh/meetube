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
    private final Supplier<TextureView> texture;
    private Bitmap textureFrame;
    private Surface pendingSurface, fallbackSurface;
    private long retryCopyAt, nextBlackCheck;
    private final Handler main = new Handler(Looper.getMainLooper());
    // On older Android versions PixelCopy.request can block the caller until the GPU finishes.
    private final ExecutorService reader = Executors.newSingleThreadExecutor(r -> new Thread(r, "Cinema capture"));
    private final SharedPreferences prefs;
    private final EdgeColours colours;
    private final float[] rgb = new float[EdgeColours.WIDTH * EdgeColours.HEIGHT * 3];
    private final int[] input = new int[EdgeColours.WIDTH * EdgeColours.HEIGHT];
    private final int[] position = new int[2], origin = new int[2];
    private final Rect destination = new Rect();
    private final Paint flat = new Paint(0);
    private final boolean multicolour, segmented;
    private final int[] stops = new int[2 * EdgeColours.ZONES];
    private final long[] wideStops = new long[2 * EdgeColours.ZONES];
    private final float[] positions = new float[2 * EdgeColours.ZONES];
    private final Shader[] ramps = new Shader[2];
    private final Paint trim = new Paint(0);
    private final int falloff;
    private final Paint[] shade = {new Paint(Paint.DITHER_FLAG), new Paint(Paint.DITHER_FLAG)};
    private final int[] shadeWidth = new int[2];
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean left, right, corners, sparkle, animate;
    private Bitmap capture;
    private ShortBuffer samples;
    private boolean wide, stopped, ready, saving;
    private int interval, failures;
    private long lastDraw, nextCheck;

    public static LightStrip attach(FrameLayout area, View frame, Supplier<Surface> source, BooleanSupplier playing) {
        return attach(area, frame, source, () -> null, playing);
    }

    public static LightStrip attach(FrameLayout area, View frame, Supplier<Surface> source,
                                    Supplier<TextureView> texture, BooleanSupplier playing) {
        SharedPreferences p = Cinema.prefs(area.getContext());
        if (frame == null || !Cinema.enabled(p, "edges")
                || !(p.getBoolean("left", true) || p.getBoolean("right", true))) return null;
        LightStrip strip = new LightStrip(area.getContext(), frame, source, texture, playing);
        area.addView(strip, 0, new FrameLayout.LayoutParams(-1, -1));
        strip.post(strip);
        return strip;
    }

    private LightStrip(Context c, View picture, Supplier<Surface> source,
                       Supplier<TextureView> texture, BooleanSupplier playing) {
        super(c);
        this.picture = picture;
        this.source = source;
        this.texture = texture;
        this.playing = playing;
        prefs = Cinema.prefs(c);
        left = prefs.getBoolean("left", true);
        right = prefs.getBoolean("right", true);
        corners = prefs.getBoolean("corners", true);
        animate = Cinema.animations(c);
        sparkle = prefs.getBoolean("sparkle", false) && animate;
        multicolour = prefs.getBoolean("gradient", true);
        segmented = prefs.getBoolean("segments", false);
        falloff = Math.max(0, Math.min(3, prefs.getInt("falloff", 2)));
        trim.setColor(falloff == 0 ? 0x16000000 : 0x0a000000);
        colours = new EdgeColours(multicolour, prefs.getBoolean("cuts", true),
                prefs.getBoolean("brightness", true), prefs.getInt("colour", 2),
                prefs.getInt("strength", 3), prefs.getInt("smooth", 1));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wide = Build.VERSION.SDK_INT >= 26 && prefs.getInt("precision", 0) == 0 &&
                Cinema.display(c).isWideColorGamut() && !Cinema.lowMemory(c);
        star.setStrokeCap(Paint.Cap.ROUND);
    }

    private void allocate() {
        Bitmap.Config config = wide ? Bitmap.Config.RGBA_F16 : Bitmap.Config.ARGB_8888;
        capture = Bitmap.createBitmap(EdgeColours.WIDTH, EdgeColours.HEIGHT, config);
        if (wide) samples = buffer(capture);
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
        long now = SystemClock.uptimeMillis();
        tune(now);
        Surface s = activeSurface();
        if (s == null || !s.isValid() || (s == fallbackSurface && now < retryCopyAt)) {
            if (!copyTexture()) failed();
            return;
        }
        if (capture == null) allocate();
        Bitmap buffer = capture;
        pendingSurface = s;
        reader.execute(() -> {
            try {
                PixelCopy.request(s, buffer, this, main);
            } catch (IllegalArgumentException | IllegalStateException released) {
                main.post(() -> onPixelCopyFinished(PixelCopy.ERROR_SOURCE_INVALID));
            }
        });
    }

    private Surface activeSurface() {
        try {
            return source.get();
        } catch (IllegalArgumentException | IllegalStateException detached) {
            return null;
        }
    }

    // TextureView.getBitmap must run on the UI thread and can wait for the GPU. Only
    // use it when the decoder surface cannot supply frames. Reuse one small bitmap.
    private boolean copyTexture() {
        TextureView view = texture.get();
        if (view == null || !view.isAvailable() || !view.isShown() || view.getAlpha() <= 0f) return false;
        if (textureFrame == null) {
            textureFrame = Bitmap.createBitmap(EdgeColours.WIDTH, EdgeColours.HEIGHT, Bitmap.Config.ARGB_8888);
        }
        try {
            textureFrame.eraseColor(Color.TRANSPARENT);
            if (view.getBitmap(textureFrame) == null) return false;
        } catch (IllegalArgumentException | IllegalStateException detached) {
            return false;
        }
        readEdges(textureFrame, false);
        displaySample(Math.max(interval, 100));
        return true;
    }

    private void failed() {
        if (stopped) return;
        if (++failures >= 3) {
            ready = false;
            invalidate();
        }
        postDelayed(this, failures < 3 ? 125 : 500);
    }

    @Override public void onPixelCopyFinished(int result) {
        if (stopped) return;
        Surface requested = pendingSurface;
        pendingSurface = null;
        if (requested != null && requested != activeSurface()) {
            // A handoff or HDR switch completed while this copy was in flight.
            postDelayed(this, 16);
            return;
        }
        if (result != PixelCopy.SUCCESS) {
            if (wide) {
                wide = false;
                capture = null;
                samples = null;
                postDelayed(this, 16);
                return;
            }
            if (copyTexture()) {
                fallbackSurface = requested;
                retryCopyAt = SystemClock.uptimeMillis() + 3000;
            } else {
                failed();
            }
            return;
        }
        fallbackSurface = null;
        boolean colour = readEdges(capture, wide);
        // Some drivers report SUCCESS with an empty buffer. Check against the displayed
        // texture at most once per second. A genuine black scene must stay black.
        long now = SystemClock.uptimeMillis();
        if (!colour && now >= nextBlackCheck) {
            nextBlackCheck = now + 1000;
            if (copyTexture()) {
                if (hasLight()) {
                    fallbackSurface = requested;
                    retryCopyAt = now + 3000;
                }
                return;
            }
        }
        displaySample(interval);
    }

    private void displaySample(int delay) {
        failures = 0;
        colours.sample(rgb, delay);
        ready = true;
        postInvalidateOnAnimation();
        postDelayed(this, delay);
    }

    private boolean hasLight() {
        for (float channel : rgb) if (channel > .01f) return true;
        return false;
    }

    private boolean readEdges(Bitmap frame, boolean halfFloat) {
        if (halfFloat) {
            samples.clear();
            frame.copyPixelsToBuffer(samples);
        } else {
            frame.getPixels(input, 0, frame.getWidth(), 0, 0, frame.getWidth(), frame.getHeight());
        }
        for (int y = 0; y < EdgeColours.HEIGHT; y++) {
            for (int x = 0; x < 8; x++) {
                int i = y * EdgeColours.WIDTH + (x < 4 ? x : EdgeColours.WIDTH - 8 + x);
                for (int c = 0; c < 3; c++) {
                    rgb[3 * i + c] = halfFloat ? Half.toFloat(samples.get(4 * i + c))
                            : ((input[i] >>> (16 - 8 * c)) & 255) / 255f;
                }
            }
        }
        return hasLight();
    }

    private static int channel(float f) { return Math.min(255, Math.round(255 * f)); }

    private void ink(float r, float g, float b) {
        if (wide && Build.VERSION.SDK_INT >= 29) {
            flat.setColor(Color.pack(r, g, b, 1f, ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB)));
        } else {
            flat.setColor(Color.rgb(channel(r), channel(g), channel(b)));
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!ready || !margins()) return;
        long now = SystemClock.uptimeMillis();
        boolean blending = colours.tick(animate ? Math.max(1, Math.min(32, now - lastDraw)) : 1000);
        lastDraw = now;
        if (blending) ramps[0] = ramps[1] = null;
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

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        ramps[0] = ramps[1] = null;
        shadeWidth[0] = shadeWidth[1] = 0;
    }

    // One vertical colour ramp for each side. No bitmap stretching, cross-edge sampling,
    // or blur. The shader copies the stops, so the buffers can be reused.
    private Shader ramp(int side, int h) {
        if (ramps[side] != null) return ramps[side];
        int count = EdgeColours.ZONES;
        float[] v = colours.visible;
        float before = .5f;
        for (int z = 0; z < count; z++) {
            int j = (side * count + z) * 3;
            // Preserve cuts such as a skyline. Only interpolate the gradual colour changes.
            float after = .5f;
            if (z + 1 < count) {
                float change = Math.max(Math.abs(v[j]-v[j+3]),
                        Math.max(Math.abs(v[j+1]-v[j+4]), Math.abs(v[j+2]-v[j+5])));
                after = .5f * Math.min(1, Math.max(.01f, (change - .09f) / .26f));
            }
            int i = z * 2;
            positions[i] = (z + .5f - before) / count;
            positions[i+1] = (z + .5f + after) / count;
            before = after;
            if (wide && Build.VERSION.SDK_INT >= 29) {
                wideStops[i] = wideStops[i+1] = Color.pack(v[j],v[j+1],v[j+2],1f,
                        ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB));
            } else {
                stops[i] = stops[i+1] = Color.rgb(channel(v[j]),channel(v[j+1]),channel(v[j+2]));
            }
        }
        if (wide && Build.VERSION.SDK_INT >= 29) {
            ramps[side] = new LinearGradient(0, 0, 0, h, wideStops, positions, Shader.TileMode.CLAMP);
        } else {
            ramps[side] = new LinearGradient(0, 0, 0, h, stops, positions, Shader.TileMode.CLAMP);
        }
        return ramps[side];
    }

    // Local x increases towards the picture on both sides. The outermost pixel has
    // distance 1 and the source pixel has distance 0, even for unequal margins.
    private Paint falloffPaint(int side, int width, int height) {
        Paint paint = shade[side];
        if (shadeWidth[side] == width) return paint;
        // On the black player background, drawing black at 1 - opacity gives exactly
        // the same result as fading the light to opacity. No extra layer or blur pass.
        float rate = falloff == 1 ? .9f : falloff == 2 ? 1.5f : 2.5f;
        int[] alpha = new int[33];
        for (int i = 0; i < alpha.length; i++) {
            float distance = rate * i / (alpha.length - 1);
            float opacity = 1f / (1f + distance * distance);
            alpha[i] = Color.argb(Math.round(255 * (1f - opacity)), 0, 0, 0);
        }
        Shader mask = new LinearGradient(width - .5f, 0, .5f, 0, alpha, null, Shader.TileMode.CLAMP);
        if (corners && multicolour && Build.VERSION.SDK_INT >= 28) {
            // Ease off the shade at the ends without any change to the source colour.
            // Older hardware canvases cannot compose two shaders of the same type.
            Shader ends = new LinearGradient(0, 0, 0, height,
                    new int[]{0xcc000000, Color.BLACK, Color.BLACK, 0xcc000000},
                    new float[]{0, .09f, .91f, 1}, Shader.TileMode.CLAMP);
            mask = new ComposeShader(mask, ends, PorterDuff.Mode.DST_IN);
        }
        paint.setShader(mask);
        shadeWidth[side] = width;
        return paint;
    }

    private void drawSide(Canvas canvas, int width, int side, boolean enabled, boolean glints, long now) {
        int height = getHeight();
        if (width <= 0) return;
        flat.setShader(null);
        if (!enabled) {
            flat.setColor(Color.BLACK);
            canvas.drawRect(0, 0, width, height, flat);
            return;
        }
        destination.set(0, 0, width, height);
        if (multicolour && !segmented) {
            flat.setShader(ramp(side, height));
            canvas.drawRect(destination, flat);
            flat.setShader(null);
        } else {
            int count = multicolour ? EdgeColours.ZONES : 1;
            float[] v = colours.visible;
            for (int z = 0; z < count; z++) {
                int j = (side * EdgeColours.ZONES + z) * 3;
                ink(v[j], v[j+1], v[j+2]);
                canvas.drawRect(0, height * z / count, width, height * (z + 1) / count, flat);
            }
        }
        if (multicolour && width >= 4 && (falloff == 0 || (corners && Build.VERSION.SDK_INT < 28))) {
            // A precise narrow rail along the picture. Its ends extend into the corners.
            int rail = Math.max(1, width / 12);
            int cap = corners ? height / EdgeColours.ZONES : 0;
            canvas.drawRect(0, cap, width - rail, height - cap, trim);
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
        if (falloff != 0 && width > 1) {
            canvas.drawRect(destination, falloffPaint(side, width, height));
        }
    }
}
