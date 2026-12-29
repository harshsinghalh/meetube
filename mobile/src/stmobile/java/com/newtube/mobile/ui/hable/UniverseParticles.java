package com.newtube.mobile.ui.hable;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static java.lang.Math.*;

/**
 * Compact mobile data from the supplied Cosmos Orb. Keep the original random
 * stream, including decisions that consume a different number of samples.
 * Each star keeps its identity, color and phase through all four morphs.
 */
final class UniverseParticles {
    static final int COUNT = 48_000;
    static final int STRIDE = 48;
    static final double RADIUS = 2.35;
    private static final double TAU = 2 * PI;

    // A prefix samples the full distribution even on the smallest screens.
    // Slot j holds source star (29663 * j) mod COUNT, close to the golden
    // angle. The inverse maps the generator's sequential IDs to VBO slots.
    private static final int INVERSE_STEP = 13727;

    // Generate on the GL thread once, then share the immutable source across
    // EGL context recreation and concurrent assistant windows.
    private static final class Store {
        static final ByteBuffer STARS = new UniverseParticles().generate();
    }

    static ByteBuffer data() {
        return Store.STARS.asReadOnlyBuffer().order(ByteOrder.nativeOrder());
    }

    private final ByteBuffer buffer = ByteBuffer.allocateDirect(COUNT * STRIDE).order(ByteOrder.nativeOrder());
    private int seed = 421977;
    private int offset;
    private double speed;

    private UniverseParticles() {}

    private ByteBuffer generate() {
        for (int i = 0; i < COUNT; i++) {
            offset = ((i * INVERSE_STEP) % COUNT) * STRIDE;
            double u = (double) i / COUNT;
            spiral(i, u);
            sagittarius(u);
            collision(i, u);
            supernova(u);
            double size = rand() < .04 ? 2.8 + rand() * 2.4 : .75 + rand() * 1.65;
            // Four vec4 positions, phase data in w, then four RGBA8 colors.
            buffer.putShort(offset + 6, normalized(size / 5.2));
            buffer.putShort(offset + 14, normalized(rand()));
            buffer.putShort(offset + 22, normalized(speed));
        }
        return buffer;
    }

    private double rand() {
        seed = seed * 1664525 + 1013904223;
        return (seed & 0xffffffffL) / 4294967296.0;
    }

    private double gaussian() {
        double u, v;
        do { u = rand(); } while (u == 0);
        do { v = rand(); } while (v == 0);
        return sqrt(-2 * log(u)) * cos(TAU * v);
    }

    private static short normalized(double x) {
        return (short) round(max(-1, min(1, x)) * 32767);
    }

    private void point(int state, double x, double y, double z) {
        int at = offset + state * 8;
        buffer.putShort(at, normalized(x * .25));
        buffer.putShort(at + 2, normalized(y * .25));
        buffer.putShort(at + 4, normalized(z * .25));
    }

    private void sphere(int state, double theta, double phi, double r) {
        double equator = r * sin(phi);
        point(state, equator * cos(theta), r * cos(phi), equator * sin(theta));
    }

    // THREE.Color interpolates the source palette in linear RGB.
    private static final double[] WHITE = linear(0xf8fafc), BLUE = linear(0x60a5fa),
            CYAN = linear(0x06b6d4), VIOLET = linear(0x7928ca), MAGENTA = linear(0xec4899),
            GOLD = linear(0xffd166), ORANGE = linear(0xff7315);

    private static double[] linear(int rgb) {
        double[] channels = new double[3];
        for (int i = 0; i < 3; i++) {
            double x = ((rgb >>> (16 - 8 * i)) & 255) / 255.0;
            channels[i] = 255 * (x <= .04045 ? x / 12.92 : pow((x + .055) / 1.055, 2.4));
        }
        return channels;
    }

    private void color(int state, double[] a, double[] b, double t) {
        int at = offset + 32 + 4 * state;
        for (int i = 0; i < 3; i++) {
            buffer.put(at + i, (byte) round(a[i] + t * (b[i] - a[i])));
        }
    }

    private void spiral(int i, double u) {
        if (u < .56) {
            double n = pow(rand(), 1.35), r = n * RADIUS * .88;
            double a = (i % 4) * PI * .5 + r * 2.45;
            double scatter = (.12 + n * .34) * gaussian() * .45;
            double y = (.06 + (1 - n) * .24) * gaussian();
            double x = cos(a) * r + cos(a + 1.57) * scatter;
            double z = sin(a) * r + sin(a + 1.57) * scatter;
            point(0, x, y * .88 + z * .28, z * .88 - y * .28);
            if (n < .16) color(0, WHITE, GOLD, rand() * .55);
            else if (n < .55) color(0, BLUE, CYAN, rand() * .6);
            else color(0, VIOLET, MAGENTA, rand() * .65);
            speed = .22 / (.25 + n);
        } else if (u < .80) {
            double theta = rand() * TAU, phi = acos(2 * rand() - 1);
            double r = (.35 + pow(rand(), .7) * .6) * RADIUS;
            double warp = sin(theta * 3) * .22 + cos(phi * 4) * .18;
            double equator = (r + warp) * sin(phi);
            point(0, equator * cos(theta), (r - warp * .6) * cos(phi), equator * sin(theta));
            double pick = rand();
            if (pick < .4) color(0, VIOLET, BLUE, rand() * .4);
            else if (pick < .75) color(0, MAGENTA, ORANGE, rand() * .25);
            else color(0, CYAN, WHITE, rand() * .3);
            speed = .06 + rand() * .08;
        } else {
            sphere(0, rand() * TAU, acos(2 * rand() - 1), pow(rand(), .35) * RADIUS * .99);
            double pick = rand();
            double[] star = pick < .35 ? WHITE : pick < .7 ? BLUE : GOLD;
            color(0, star, star, 0);
            speed = .03;
        }
    }

    private void sagittarius(double u) {
        if (u < .68) {
            double n = pow(rand(), 1.5), r = .56 + n * RADIUS * .74, a = rand() * TAU;
            point(1, cos(a) * r, (.02 + n * .09) * gaussian(), sin(a) * r);
            if (n < .14) color(1, WHITE, GOLD, .35);
            else if (n < .52) color(1, ORANGE, GOLD, rand() * .65);
            else color(1, ORANGE, MAGENTA, rand() * .45);
        } else if (u < .86) {
            double a = rand() * TAU, r = .54 + abs(gaussian()) * .24;
            point(1, cos(a) * r, sin(a) * r, (rand() - .5) * .25 * r);
            color(1, GOLD, WHITE, rand() * .5);
        } else {
            sphere(1, rand() * TAU, acos(2 * rand() - 1), (.72 + rand() * .27) * RADIUS);
            color(1, BLUE, WHITE, rand());
        }
    }

    private void collision(int i, double u) {
        if (u < .84) {
            boolean first = (i & 1) == 0;
            double n = pow(rand(), 1.25), r = n * 1.15;
            double a = r * 2.8 + (first ? 0 : PI + 1.1);
            double tail = max(0, n - .55) * 1.9;
            double x = cos(a) * (r + tail * .55), z = sin(a) * (r + tail * .35);
            double y = gaussian() * (.08 + n * .14) + sin(a) * tail * .45;
            point(2, x + (first ? -.62 : .62), y + (first ? .24 : -.24), z + (first ? .18 : -.18));
            if (n < .18) color(2, WHITE, GOLD, .4);
            else if (first) color(2, CYAN, BLUE, rand());
            else color(2, MAGENTA, ORANGE, rand() * .6);
        } else {
            double t = (rand() - .5) * 2, spread = (1 - abs(t)) * .22;
            point(2, t * .75 + gaussian() * spread, -t * .28 + sin(t * 3.14) * .25
                    + gaussian() * spread, -t * .2 + gaussian() * spread);
            color(2, WHITE, CYAN, rand() * .7);
        }
    }

    private void supernova(double u) {
        double theta = rand() * TAU, phi = acos(2 * rand() - 1);
        if (u < .62) {
            double clump = sin(theta * 5) * cos(phi * 5) * .16;
            sphere(3, theta, phi, (.64 + clump + gaussian() * .055) * RADIUS);
            double pick = rand();
            if (pick < .45) color(3, ORANGE, GOLD, rand() * .5);
            else if (pick < .8) color(3, MAGENTA, VIOLET, rand());
            else color(3, CYAN, WHITE, .4);
        } else if (u < .90) {
            double r = pow(rand(), .75) * RADIUS * .82;
            sphere(3, theta, phi, r);
            color(3, GOLD, WHITE, 1 - r / (RADIUS * .85));
        } else {
            sphere(3, theta, phi, pow(rand(), 2.2) * .36);
            color(3, WHITE, BLUE, rand() * .35);
        }
    }
}
