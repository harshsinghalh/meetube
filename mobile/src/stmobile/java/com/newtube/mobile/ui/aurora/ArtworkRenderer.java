package com.newtube.mobile.ui.aurora;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import java.util.Random;
import static com.newtube.mobile.ui.aurora.ArtworkScene.*;
import static java.lang.Math.cos;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.round;
import static java.lang.Math.sin;

/** Normalized overlays only. A cover never goes through a warp, CPU copy or GPU readback here. */
final class ArtworkRenderer {
    private final Paint light = new Paint(Paint.DITHER_FLAG);
    private final Paint leaf = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haze = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint feather = new Paint(Paint.DITHER_FLAG);
    private final Path blade = new Path();
    private final Path ripple = new Path();
    private final Leaf[] leaves = new Leaf[48];
    private final float[] xs = new float[96], ys = new float[96], phases = new float[96];
    private final int[] russet = {0xff943318, 0xffe47838, 0xffb64222, 0xffffaf54, 0xffa52d12};
    private ArtworkScene scene;
    private float energy;

    ArtworkRenderer() {
        blade.moveTo(0, 1);
        blade.cubicTo(-.4f, .63f, -.56f, .49f, -.87f, .27f);
        blade.lineTo(-.68f, .16f);
        blade.lineTo(-.84f, -.47f);
        blade.lineTo(-.41f, -.24f);
        blade.lineTo(-.15f, -1);
        blade.cubicTo(.15f, -.76f, .29f, -.46f, .35f, -.27f);
        blade.lineTo(.85f, -.42f);
        blade.lineTo(.67f, .05f);
        blade.lineTo(.91f, .18f);
        blade.quadTo(.4f, .74f, 0, 1);
        blade.close();
        glint.setStyle(Paint.Style.STROKE);
        glint.setStrokeCap(Paint.Cap.ROUND);
        haze.setShader(new RadialGradient(0, 0, 1.6f,
                new int[]{0xffbd3816, 0xa6c75122, 0x00d56932},
                new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
    }

    void prepare(ArtworkScene scene, int seed) {
        this.scene = scene;
        Random random = new Random(seed);
        for (int i = 0; i < leaves.length; i++) leaves[i] = new Leaf(random, i);
        for (int i = 0; i < xs.length; i++) {
            xs[i] = .04f + .92f * random.nextFloat();
            ys[i] = .04f + .88f * random.nextFloat();
            phases[i] = random.nextFloat() * TAU;
        }
        int highlight = mix(scene.sky, 0xfffff2d2, .58f);
        light.setShader(new RadialGradient(0, 0, 1, highlight, highlight & 0xffffff, Shader.TileMode.CLAMP));
        feather.setShader(new LinearGradient(0, .63f, 0, 1, scene.shade & 0xffffff, scene.shade,
                Shader.TileMode.CLAMP));
        energy = 0;
    }

    void draw(Canvas c, int w, int h, ArtworkOptions options, Tier tier, float phase, float beat) {
        if (scene == null || w < 1 || h < 1 || tier == Tier.STATIC || options.intensity == 0) return;
        Effect fx = options.effect == Effect.AUTO ? scene.scene : options.effect;
        if (fx == Effect.STILL) return;
        energy += (min(1, max(0, beat)) - energy) * (beat > energy ? .27f : .07f);
        float strength = min(1, options.intensity * .01f * (1 + .35f * energy));
        int pass = c.save();
        c.clipRect(0, 0, w, h);
        if (options.back) {
            int glow = c.save();
            c.translate(w * (.46f + .44f * (float) sin(phase)), h * (.22f + .1f * (float) cos(phase * 2)));
            c.scale(.82f * w, .6f * h);
            light.setAlpha(round(strength * (47 + 14 * (float) sin(phase * 2) + 30 * energy)));
            c.drawRect(-1, -1, 1, 1, light);
            c.restoreToCount(glow);
        }
        if (fx == Effect.AMBIENT && options.front) {
            // Dim foreground light catches the two outer edges and keeps faces undistorted.
            int glow = c.save();
            c.translate(w * (.5f - .48f * (float) sin(phase * 2)), h * .67f);
            c.scale(w * .46f, h * .35f);
            light.setAlpha(round(strength * (28 + 9 * (float) cos(phase) + 22 * energy)));
            c.drawRect(-1, -1, 1, 1, light);
            c.restoreToCount(glow);
        }
        if (fx == Effect.AUTUMN) autumn(c, w, h, strength, phase, tier, options);
        if (fx == Effect.OCEAN) ocean(c, w, h, strength, phase, tier, options);
        c.scale(w, h);
        feather.setAlpha(round(strength * 130));
        c.drawRect(0, .63f, 1, 1, feather);
        c.restoreToCount(pass);
    }

    private void autumn(Canvas c, int w, int h, float strength, float phase, Tier tier, ArtworkOptions o) {
        int count = (tier == Tier.EFFICIENT ? 16 : tier == Tier.BALANCED ? 36 : 48) * o.density / 100;
        for (int layer = 0; layer < 2; layer++) {
            if (layer == 0 ? !o.back : !o.front) continue;
            for (int i = 0; i < count; i++) {
                Leaf p = leaves[i];
                if ((p.depth > .7f) != (layer == 1)) continue;
                p.sample(phase);
                if (p.x < -.1f || p.x > 1.1f || p.alpha < .015f) continue;
                float radius = min(w, h) * (o.depth ? p.size : .018f);
                int pass = c.save();
                c.translate(p.x * w, p.y * h);
                c.rotate(p.angle);
                c.scale(p.width * radius, radius);
                int alpha = round(strength * p.alpha * (116 + 138 * p.depth));
                if (o.depth && p.depth > .84f) {
                    haze.setAlpha(alpha);
                    c.drawCircle(0, 0, 1.6f, haze);
                    alpha /= 4;
                }
                leaf.setColor(russet[i % russet.length]);
                leaf.setAlpha(alpha);
                c.drawPath(blade, leaf);
                if (layer == 1) {
                    glint.setColor(0xfff3a04b);
                    glint.setAlpha(alpha / 2);
                    glint.setStrokeWidth(.06f);
                    c.drawLine(0, 1.26f, -.12f, -.82f, glint);
                }
                c.restoreToCount(pass);
            }
        }
    }

    private void ocean(Canvas c, int w, int h, float strength, float phase, Tier tier, ArtworkOptions o) {
        int count = tier == Tier.EFFICIENT ? 24 : tier == Tier.BALANCED ? 64 : 96;
        for (int i = 0; i < count; i++) {
            float x = xs[i], y = ys[i];
            if ((y < .47f ? !o.back : !o.front) || !scene.reflective(x, y)) continue;
            float d = o.depth ? .43f + y : 1;
            double local = phases[i] + y * 32;
            float sway = (float) sin(phase * 3 + local);
            float crest = (float) cos(phase * 5 - local);
            float shimmer = (float) sin(phase * 7 + x * 17 + local);
            float cx = w * (x + .014f * sway);
            float cy = h * (y + .006f * d * (crest + sway));
            float r = w * .025f * d * (.85f + .4f * shimmer);
            float amp = h * .003f * d;
            ripple.rewind();
            ripple.moveTo(cx - r, cy + amp * sway);
            ripple.cubicTo(cx - r * .32f, cy + amp * crest, cx + r * .4f,
                    cy - 2 * amp * sway, cx + r, cy - amp * shimmer);
            glint.setStrokeWidth(max(.85f, amp * .82f));
            glint.setColor((i & 3) == 0 ? 0xff021233 : 0xffbceeff);
            glint.setAlpha(round(strength * (35 + 21 * crest + 13 * shimmer)));
            c.drawPath(ripple, glint);
        }
    }
}
