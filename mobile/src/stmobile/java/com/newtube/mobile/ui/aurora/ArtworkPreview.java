package com.newtube.mobile.ui.aurora;

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.PowerManager;
import android.view.View;
import android.view.Choreographer;
import android.view.ViewTreeObserver;
import java.util.Random;
import static com.newtube.mobile.ui.aurora.ArtworkScene.*;

/** Original sample illustrations. The same renderer draws the preview and the actual album cover. */
final class ArtworkPreview extends View implements Choreographer.FrameCallback, ViewTreeObserver.OnScrollChangedListener {
    private final ArtworkRenderer renderer = new ArtworkRenderer();
    private final ArtworkOptions options;
    private final Clock clock = new Clock();
    private final Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect destination = new Rect();
    private final Rect visible = new Rect();
    private final PowerManager power;
    private Bitmap sample;
    private final Bitmap[] previews = new Bitmap[2];
    private boolean scheduled;
    private boolean ocean, paused;
    private long nextCheck, interval;
    private Tier tier = Tier.STATIC;

    ArtworkPreview(Context context, ArtworkOptions options) {
        super(context);
        this.options = options;
        power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        setOnClickListener(v -> {
            paused = !paused;
            refresh();
        });
        refresh();
    }

    void refresh() {
        boolean sea = options.effect == Effect.OCEAN;
        if (sample == null || ocean != sea) {
            ocean = sea;
            int slot = ocean ? 1 : 0;
            if (previews[slot] == null) previews[slot] = illustration(ocean);
            sample = previews[slot];
            int[] rgb = new int[COLS * ROWS];
            for (int i = 0; i < rgb.length; i++) {
                rgb[i] = sample.getPixel((i % COLS) * sample.getWidth() / COLS, (i / COLS) * sample.getHeight() / ROWS);
            }
            renderer.prepare(new ArtworkScene(rgb), 742);
            clock.reset();
        }
        boolean play = options.motion() && options.intensity > 0 && (options.back || options.front);
        setClickable(play);
        setFocusable(play);
        setContentDescription((sea ? "Ocean" : "Autumn") + " illustration"
                + (!play ? "" : paused ? ". Resume animation" : ". Pause animation"));
        nextCheck = 0;
        invalidate();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) invalidate();
        else stop();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(this);
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        getViewTreeObserver().removeOnScrollChangedListener(this);
        super.onDetachedFromWindow();
    }

    private void stop() {
        if (scheduled) Choreographer.getInstance().removeFrameCallback(this);
        scheduled = false;
        clock.suspend();
    }

    @Override public void onScrollChanged() {
        if (!scheduled && getLocalVisibleRect(visible)) invalidate();
    }

    @Override public void doFrame(long frameTimeNanos) {
        scheduled = false;
        if (!shouldDraw()) {
            clock.suspend();
            return;
        }
        if (clock.advance(frameTimeNanos, interval)) invalidate();
        requestFrame();
    }

    private boolean shouldDraw() {
        return isClickable() && tier != Tier.STATIC && !paused && hasWindowFocus()
                && getWindowVisibility() == VISIBLE && isShown() && getLocalVisibleRect(visible);
    }

    private void requestFrame() {
        if (scheduled) return;
        scheduled = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override protected void onDraw(Canvas c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (nextCheck <= now) {
            boolean reduced = !AuroraArtwork.systemMotion(getContext());
            tier = tier(options.motion() && !reduced, options.save || (power != null && power.isPowerSaveMode()),
                    Build.VERSION.SDK_INT >= 29 && power != null ? power.getCurrentThermalStatus() : 0, 0, false, options.rate);
            interval = intervalNanos(tier, getDisplay() == null ? 60 : getDisplay().getRefreshRate());
            nextCheck = now + 1500;
        }
        if (shouldDraw()) requestFrame(); else stop();
        render(c, getWidth(), getHeight(), tier, clock.phase());
    }

    /** Independent timeline position for repeatable rendering on a software Canvas. */
    void render(Canvas c, int w, int h, Tier tier, float phase) {
        destination.set(0, 0, w, h);
        c.drawBitmap(sample, null, destination, filter);
        renderer.draw(c, w, h, options, tier, phase, 0f);
    }

    static Bitmap illustration(boolean ocean) {
        Bitmap art = Bitmap.createBitmap(960, 600, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(art);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, 600,
                ocean ? new int[]{0xff143858,0xff70b0c9,0xff4695b3,0xff12365a,0xff05142d}
                        : new int[]{0xff923427,0xffe78246,0xffffc676,0xffbc4123,0xff32152a},
                new float[]{0,.31f,.4f,.71f,1}, Shader.TileMode.CLAMP));
        canvas.drawPaint(p);
        float x = ocean ? 386 : 582;
        p.setShader(new RadialGradient(x, 171, 224,
                ocean ? 0x72d2fbff : 0xb4ffd266, 0x00ffdd90, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, 171, 224, p);
        p.setShader(null);
        p.setColor(ocean ? 0xffc5e8eb : 0xffffe3a5);
        canvas.drawCircle(x, 171, ocean ? 43 : 88, p);
        Random r = new Random(103);
        for (int i = 0; i < 42; i++) {
            p.setColor(ocean ? 0x16cedcff : 0x18ffe1a6);
            float y = r.nextFloat() * 220, start = r.nextFloat() * 1120 - 180;
            canvas.drawOval(start, y, start + 260 * r.nextFloat(), y + r.nextFloat() * 8, p);
        }
        if (ocean) sea(canvas, p, r);
        else valley(canvas, p, r);
        return art;
    }

    private static void sea(Canvas c, Paint p, Random r) {
        for (int i = 0; i < 600; i++) {
            float x = r.nextFloat() * 1040 - 40, y = 222 + r.nextFloat() * 385;
            p.setColor(Math.abs(x - 366) < 26 + r.nextFloat() * 53 ? 0x76c2f9ff :
                    r.nextBoolean() ? 0x2b84bdda : 0x30122f55);
            c.drawOval(x, y, x + 56 * r.nextFloat() + 8, y + (y - 122) * .013f, p);
        }
        Path sail = new Path();
        sail.moveTo(497, 161);
        sail.lineTo(497, 336);
        sail.lineTo(405, 343);
        sail.quadTo(412, 263, 497, 161);
        sail.close();
        p.setColor(0xfff3e5cb);
        c.drawPath(sail, p);
        sail.rewind();
        sail.moveTo(506, 214);
        sail.lineTo(570, 336);
        sail.lineTo(506, 338);
        sail.close();
        p.setColor(0xffc6c0b6);
        c.drawPath(sail, p);
        p.setColor(0xff111a29);
        c.drawRect(499, 154, 503, 357, p);
        sail.rewind();
        sail.moveTo(397, 352);
        sail.lineTo(578, 349);
        sail.lineTo(556, 367);
        sail.quadTo(418, 380, 397, 352);
        c.drawPath(sail, p);
        for (int i = 0; i < 20; i++) {
            float y = 372 + r.nextFloat() * 64;
            p.setColor(0x48080d1a);
            c.drawOval(432 + r.nextFloat() * 72, y, 539 + r.nextFloat() * 17, y + 4, p);
        }
    }

    private static void valley(Canvas c, Paint p, Random r) {
        int[] colours = {0xffce6640,0xffb14e31,0xff8c352e,0xff64212c,0xff391524,0xff23121e};
        for (int i = 0; i < colours.length; i++) {
            p.setColor(colours[i]);
            float phase = i * 2.85f;
            Path ridge = new Path();
            ridge.moveTo(0, 600);
            for (int x = 0; x <= 960; x += 8) {
                float y = 210 + 68 * i + (float)(66 * Math.sin(phase + x * .006)
                        + 14 * Math.sin(phase + x * .017)) - .1f * Math.abs(x - 480) + r.nextFloat() * 5;
                ridge.lineTo(x, y);
                if (i > 1 && r.nextFloat() > .42f) {
                    float h = 4 + r.nextFloat() * i * 6;
                    pine(c, p, x, y, h);
                }
            }
            ridge.lineTo(960, 600);
            c.drawPath(ridge, p);
        }
        p.setColor(0xff1e0e1b);
        pine(c, p, 183, 600, 395);
        pine(c, p, 112, 600, 287);
        pine(c, p, 789, 600, 237);
        pine(c, p, 869, 600, 342);
    }

    private static void pine(Canvas c, Paint p, float x, float y, float h) {
        Path shape = new Path();
        for (int j = 0; j < 5; j++) {
            float width = h * (.055f + j * .028f);
            float top = y - h + h * j * .146f;
            shape.moveTo(x, top);
            shape.lineTo(x - width, top + .31f * h);
            shape.lineTo(x, top + .27f * h);
            shape.lineTo(x + width, top + .31f * h);
            shape.close();
        }
        c.drawPath(shape, p);
        c.drawRect(x - .019f * h, y - .63f * h, x + .019f * h, y + h * .2f, p);
    }
}
