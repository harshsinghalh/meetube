package com.newtube.mobile.ui.aurora;

import java.util.Random;
import static java.lang.Math.*;

/** CPU decisions shared by the player, preview, and deterministic renderer tests. */
final class ArtworkScene {
    enum Effect { AUTO, AMBIENT, AUTUMN, OCEAN, STILL }
    enum Tier { STATIC, EFFICIENT, BALANCED, ULTRA }

    static final int COLS = 24, ROWS = 24;
    static final long LOOP_MS = 16_000L;
    static final float TAU = (float) (PI * 2);

    final int sky, shade;
    final Effect scene;
    private final boolean[] water;

    /** Sample a small normalized grid once, never the display or a GPU surface. */
    ArtworkScene(int[] rgb) {
        if (rgb.length != COLS * ROWS) throw new IllegalArgumentException("Unexpected grid");
        int blue = 0, amber = 0, dark = 0, warm = 0, usable = 0, cool = 0;
        int red = 0, green = 0, indigo = 0;
        water = new boolean[rgb.length];
        for (int i = 0; i < rgb.length; i++) {
            int color = rgb[i];
            if ((color >>> 24) < 192) continue;
            int r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255;
            if (b > r + 27 && g > r + 10 && b >= g - 12) {
                blue++;
                if (i > COLS * ROWS / 2) cool++;
                water[i] = true;
            }
            if (r > g + 28 && g > b + 8 && r < 245) {
                amber++;
                if (i < COLS * ROWS / 2) warm++;
            }
            if (r + g + b < 210) dark++;
            usable++;
            red += r;
            green += g;
            indigo += b;
        }
        int n = max(1, usable);
        // Restrict automatic selection to broad colour families with evidence in both halves.
        if (usable < rgb.length / 2) scene = Effect.AMBIENT;
        else if (blue > n * .56 && cool > n * .19 && dark > n * .05) scene = Effect.OCEAN;
        else if (amber > n * .34 && warm > n * .15 && warm < amber * .95) scene = Effect.AUTUMN;
        else scene = Effect.AMBIENT;
        sky = 0xff000000 | (red / n << 16) | (green / n << 8) | indigo / n;
        shade = mix(0xff060817, sky, .38f);
    }

    /** Require surrounding blue pixels. Protect the subject and never displace artwork pixels. */
    boolean reflective(float x, float y) {
        int col = (int)(x * COLS), row = (int)(y * ROWS);
        if (col < 1 || col >= COLS - 1 || row < 1 || row >= ROWS - 1) return false;
        if (abs(x - .5f) < .15f && y > .28f && y < .7f) return false;
        int i = col + row * COLS;
        return water[i] && water[i - 1] && water[i + 1] && water[i - COLS] && water[i + COLS];
    }

    static int mix(int a, int b, float t) {
        int r = (a >> 16) & 255, g = (a >> 8) & 255, v = a & 255;
        return 0xff000000 | (round(r + (((b >> 16) & 255) - r) * t) << 16)
                | (round(g + (((b >> 8) & 255) - g) * t) << 8)
                | round(v + ((b & 255) - v) * t);
    }

    static Tier tier(boolean motion, boolean saver, int thermal, int pressure,
                     boolean constrained, int preference) {
        // PowerManager severity is ordered NONE=0 through SHUTDOWN=6.
        if (!motion || thermal >= 3 || pressure >= 2) return Tier.STATIC;
        if (saver || thermal >= 2 || pressure > 0 || constrained || preference == 1) return Tier.EFFICIENT;
        return preference == 2 ? Tier.ULTRA : Tier.BALANCED;
    }

    /** Use integer multiples of display frames to avoid alternating fast/slow intervals. */
    static long intervalNanos(Tier tier, float hz) {
        if (tier == Tier.STATIC) return Long.MAX_VALUE;
        if (!(hz >= 24 && hz <= 300)) hz = 60;
        int target = tier == Tier.EFFICIENT ? 30 : tier == Tier.ULTRA ? 120 : 60;
        int frames = Math.max(1, (int) Math.ceil(hz / target - .025f));
        return (long)(1e9 * frames / hz);
    }

    static final class Clock {
        private long last, elapsed;
        void suspend() { last = 0; }
        void reset() { elapsed = last = 0; }
        float phase() { return (elapsed / (LOOP_MS * 1_000_000f)) * TAU; }
        boolean advance(long ns, long interval) {
            if (last > 0) {
                long delta = ns - last;
                if (delta < interval - 1_000_000) return false;
                elapsed = (elapsed + min(80_000_000, delta)) % (LOOP_MS * 1_000_000);
            }
            last = ns;
            return true;
        }
    }

    /** Immutable spawn parameters with reusable per-frame state. All harmonics wrap at TAU. */
    static final class Leaf {
        final float offset, origin, drift, wind, depth, twist, size;
        final int turns, falls;
        float x, y, alpha, angle, width;

        Leaf(Random random, int i) {
            offset = random.nextFloat();
            depth = i % 4 == 0 ? .74f + random.nextFloat() * .26f : random.nextFloat() * .63f;
            origin = random.nextFloat() * 1.25f - .125f;
            drift = random.nextFloat() * .3f - .03f;
            wind = (.015f + random.nextFloat() * .055f) * (1 + depth);
            twist = TAU * random.nextFloat();
            size = .006f + depth * depth * .042f;
            turns = 1 + random.nextInt(3);
            falls = 1 + round(depth * 2);
        }

        void sample(float phase) {
            float t = phase * falls / TAU + offset;
            t -= floor(t);
            y = -.1f + 1.17f * t;
            x = origin + drift * t + wind * (float) sin(phase * turns + twist)
                    + .018f * (float) cos(phase * 7 + twist);
            angle = 360 * t * turns + 52 * (float) sin(phase * 4 + twist);
            width = .23f + .77f * abs((float) cos(t * TAU * turns + twist));
            alpha = min(1f, min(t, 1 - t) * 8f);
            float dx = (x - .5f) * 3.2f, dy = (y - .46f) * 2.9f;
            alpha *= min(1, .08f + dx * dx + dy * dy);
        }
    }
}
