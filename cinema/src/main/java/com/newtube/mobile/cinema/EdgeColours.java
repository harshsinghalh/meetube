package com.newtube.mobile.cinema;

/** One 32x32 copy, four columns at each edge, two scanlines per zone. No per-frame objects. */
final class EdgeColours {
    static final int WIDTH = 32, HEIGHT = 32, ZONES = HEIGHT / 2;
    static final int COUNT = 2 * ZONES;
    private final float[] previous = new float[COUNT * 3];
    private final float[] target = new float[COUNT * 3];
    private final float[] raw = new float[COUNT * 3];
    final float[] visible = new float[COUNT * 3];
    private boolean first = true;
    private float duration, elapsed;
    private final boolean gradient, cuts, auto;
    private final float saturation, strength, smooth;

    EdgeColours(boolean gradient, boolean cuts, boolean auto, int colour, int strength, int smooth) {
        this.gradient = gradient;
        this.cuts = cuts;
        this.auto = auto;
        saturation = new float[]{.65f, 1f, 1.3f, 1.6f}[Math.max(0, Math.min(3, colour))];
        this.strength = .25f * (Math.min(3, Math.max(0, strength)) + 1);
        this.smooth = smooth == 0 ? .5f : smooth == 2 ? 2f : 1f;
    }

    /** Float input is interleaved, nonlinear extended sRGB. Keep highlights until tone mapping. */
    void sample(float[] rgb, int interval) {
        float delta = 0, light = 0, rise = 0;
        int changed = 0;
        for (int z = 0; z < COUNT; z++) {
            int offset = (z % ZONES) * 2 * WIDTH;
            int start = z < ZONES ? 0 : WIDTH - 4;
            int base = z * 3;
            float zone = 0;
            for (int channel = 0; channel < 3; channel++) {
                float sum = 0;
                for (int x = 0; x < 4; x++) {
                    int i = (offset + start + x) * 3 + channel;
                    sum += rgb[i] + rgb[i + WIDTH * 3];
                }
                float value = Math.min(1.5f, Math.max(0, sum / 8));
                float diff = value - raw[base + channel];
                zone += Math.abs(diff);
                rise += diff;
                light += value;
                raw[base + channel] = value;
            }
            delta += zone;
            if (zone > .48f) changed++;
        }
        if (!first && delta < .001f) return; // don't restart an unfinished blend when paused
        float mean = light / raw.length;
        int scene = cuts ? Scene.classify(delta / raw.length, changed / (float) COUNT,
                mean, rise / raw.length) : Scene.STEADY;
        boolean flash = scene == Scene.FLASH && mean > .72f && changed > COUNT / 2;
        float gain = strength * (auto ? 1.12f - .38f * mean : 1);
        System.arraycopy(visible, 0, previous, 0, target.length);
        for (int i = 0; i < raw.length; i += 3) {
            float luma = .213f * raw[i] + .715f * raw[i + 1] + .072f * raw[i + 2];
            for (int j = i; j < i + 3; j++) {
                float v = gain * (luma + saturation * (raw[j] - luma));
                target[j] = Math.min(1.25f, Math.max(0, v));
            }
        }
        if (!gradient) {
            for (int edge = 0; edge < 2; edge++) {
                for (int c = 0; c < 3; c++) {
                    int start = edge * ZONES * 3 + c;
                    float total = 0;
                    for (int z = 0; z < ZONES; z++) total += target[start + 3 * z];
                    for (int z = 0; z < ZONES; z++) target[start + 3 * z] = total / ZONES;
                }
            }
        }
        duration = first ? 1 : flash ? 300 : smooth * (scene != Scene.STEADY ? 32 : Math.max(55, interval));
        elapsed = 0;
        first = false;
    }

    boolean tick(float millis) {
        if (elapsed >= duration) return false;
        elapsed = Math.min(duration, elapsed + millis);
        float t = elapsed / duration;
        t *= 2 - t;
        for (int i = 0; i < target.length; i++) visible[i] = previous[i] + (target[i] - previous[i]) * t;
        return true;
    }
}
