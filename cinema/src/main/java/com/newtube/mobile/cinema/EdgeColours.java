package com.newtube.mobile.cinema;

/** 32x64 capture, four columns at each edge and two scanlines per zone. */
final class EdgeColours {
    static final int WIDTH = 32, HEIGHT = 64, ZONES = HEIGHT / 2;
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
        saturation = new float[]{-.38f, 0, 1f, 1.65f}[Math.max(0, Math.min(3, colour))];
        this.strength = .25f * (Math.min(3, Math.max(0, strength)) + 1);
        this.smooth = smooth == 0 ? .5f : smooth == 2 ? 2f : 1f;
    }

    private static float finite(float v) {
        return v > 0 ? Math.min(1.5f, v) : 0;
    }

    /** Keep genuinely colourful pixels when a zone also contains black bars or white text.
     * Walk inwards from each edge so the weighting is symmetric in screen space. */
    private void readZone(float[] rgb, int zone, int base) {
        int step = zone < ZONES ? 3 : -3;
        int start = 3 * ((zone % ZONES) * 2 * WIDTH + (step == 3 ? 0 : WIDTH - 1));
        float rs = 0, gs = 0, bs = 0, weights = 0;
        for (int y = 0; y < 2; y++) {
            int i = start + y * WIDTH * 3;
            for (int x = 0; x < 4; x++, i += step) {
                float r = finite(rgb[i]), g = finite(rgb[i+1]), b = finite(rgb[i+2]);
                float chroma = Math.max(r, Math.max(g,b)) - Math.min(r, Math.min(g,b));
                float weight = (1 - .14f * x) * (1 + 4 * chroma);
                rs += r * weight;
                gs += g * weight;
                bs += b * weight;
                weights += weight;
            }
        }
        raw[base] = rs / weights;
        raw[base+1] = gs / weights;
        raw[base+2] = bs / weights;
    }

    /** Interleaved extended sRGB. Decide timing on the source before changing the colours. */
    void sample(float[] rgb, int interval) {
        float delta = 0, light = 0, rise = 0;
        int changed = 0, bright = 0;
        for (int z = 0; z < COUNT; z++) {
            int i = z * 3;
            float r = raw[i], g = raw[i+1], b = raw[i+2];
            readZone(rgb, z, i);
            float dr = raw[i]-r, dg = raw[i+1]-g, db = raw[i+2]-b;
            float diff = Math.abs(dr) + Math.abs(dg) + Math.abs(db);
            delta += diff;
            rise += dr + dg + db;
            light += raw[i] + raw[i+1] + raw[i+2];
            if (diff > .48f) changed++;
            if (raw[i] + raw[i+1] + raw[i+2] > 2.2f && dr + dg + db > .8f) bright++;
        }
        if (!first && delta < .001f) return;
        float mean = light / raw.length;
        int scene = cuts ? Scene.classify(delta / raw.length, changed / (float) COUNT,
                mean, rise / raw.length) : Scene.STEADY;
        boolean flash = cuts && (bright >= ZONES / 2 ||
                (scene == Scene.FLASH && mean > .72f && changed > COUNT / 2));
        System.arraycopy(visible, 0, previous, 0, target.length);
        for (int i = 0; i < raw.length; i += 3) tone(i);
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

    // Lift midtones without clipping individual channels. Scaling all differences from the
    // peak equally preserves hue and leaves neutral footage neutral, even in Rich mode.
    private void tone(int i) {
        float r = raw[i], g = raw[i+1], b = raw[i+2];
        float max = Math.max(r, Math.max(g,b));
        float min = Math.min(r, Math.min(g,b));
        float peak = Math.min(1, max);
        float chroma = max - min;
        float sat = chroma / Math.max(.0001f, max);
        float gate = Math.max(0, Math.min(1, (peak - .025f) / .085f));
        float colour = Math.min(1, chroma * 12) * gate;
        float scale = saturation < 0 ? 1 + saturation :
                Math.min(1 / Math.max(.0001f, sat), 1 + saturation * (1 - sat) * colour);
        // Raise a 20% primary to 61% while keeping black and full scale fixed.
        float lift = peak / (.16f + .84f * peak);
        float value = peak + (lift - peak) * colour;
        // Whites, subtitles and bright low-chroma skies need less light in the periphery.
        if (auto) {
            value *= 1 - .42f * (1 - sat * scale) * value;
            // Green and cyan contribute much more perceived light than red or violet.
            float luma = .213f * r + .715f * g + .072f * b;
            value *= 1 - .27f * Math.max(0, luma - .55f);
        }
        float level = strength * value;
        float gain = scale * level / Math.max(.0001f, max);
        for (int j = i; j < i + 3; j++) target[j] = Math.max(0, level - (max - raw[j]) * gain);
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
