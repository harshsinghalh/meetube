package com.newtube.mobile.stems;

import java.nio.ByteBuffer;

/** One mixer per audio pipeline. No file reads, locks or object creation per block. */
final class StemMix {
    static final int ALL = 0x64646464;
    private final float[] levels = new float[4];
    private final float[] target = new float[4];
    private final float low, high, attack, release, ramp;
    private float loL, loR, bodyL, bodyR, fast, slow;
    private int last = ALL;

    StemMix(int rate) {
        low = corner(rate, 155);
        high = corner(rate, 4300);
        attack = corner(rate, 130);
        release = corner(rate, 4);
        ramp = corner(rate, 32);
        reset();
    }

    private static float corner(int rate, int hz) {
        return (float) -Math.expm1(-2 * Math.PI * hz / rate);
    }

    void reset() {
        loL = loR = bodyL = bodyR = fast = slow = 0;
        last = ALL;
        java.util.Arrays.fill(levels, 1);
        java.util.Arrays.fill(target, 1);
    }

    static int gain(int mix, int index) { return mix >>> (index * 8) & 255; }

    static int change(int mix, int index, int percent) {
        if (index < 0 || index >= 4 || percent < 0 || percent > 100) throw new IllegalArgumentException();
        return mix & ~(255 << (8 * index)) | percent << (8 * index);
    }

    private void aim(int mix) {
        if (last == mix) return;
        last = mix;
        for (int i = 0; i < 4; i++) target[i] = gain(mix, i) * 0.01f;
    }

    void prime(int mix) {
        aim(mix);
        System.arraycopy(target, 0, levels, 0, 4);
    }

    private void advance() {
        for (int i = 0; i < 4; i++) {
            float difference = target[i] - levels[i];
            levels[i] = Math.abs(difference) < .00001f ? target[i] : levels[i] + difference * ramp;
        }
    }

    // Approximate stereo components. These are not neural stems. The remainder contains
    // all signal not assigned to the other three buses. Unity bypass is byte-exact.
    void stereo(ByteBuffer input, ByteBuffer output, int mix) {
        aim(mix);
        while (input.remaining() >= 4) {
            if (mix == ALL && levels[0] == 1 && levels[1] == 1 && levels[2] == 1 && levels[3] == 1) {
                output.put(input);
                loL = loR = bodyL = bodyR = fast = slow = 0;
                return;
            }
            advance();
            float l = input.getShort(), r = input.getShort();
            loL += low * (l - loL);
            loR += low * (r - loR);
            bodyL += high * (l - bodyL);
            bodyR += high * (r - bodyR);
            float center = ((bodyL - loL) + (bodyR - loR)) * .5f;
            float energy = Math.abs(l - bodyL) + Math.abs(r - bodyR) + .125f * Math.abs(center);
            fast += attack * (energy - fast);
            slow += release * (energy - slow);
            float transientShare = Math.min(.95f, Math.max(0, (fast - slow) / (fast + 32)));
            float common = center * (1 - transientShare) * (levels[0] - levels[3]);
            float percussion = (levels[1] - levels[3]) * transientShare;
            float bass = levels[2] - levels[3];
            output.putShort(clip(l * levels[3] + common + loL * bass + (l - loL) * percussion));
            output.putShort(clip(r * levels[3] + common + loR * bass + (r - loR) * percussion));
        }
        output.put(input);
    }

    // Four frame-aligned, stereo PCM sources. Accumulate before limiting.
    void separated(byte[][] sources, short[] out, int frames, int mix) {
        aim(mix);
        for (int i = 0; i < frames; i++) {
            advance();
            float left = 0, right = 0;
            int offset = i * 4;
            for (int s = 0; s < 4; s++) {
                byte[] data = sources[s];
                left += levels[s] * ((data[offset] & 255) | data[offset + 1] << 8);
                right += levels[s] * ((data[offset + 2] & 255) | data[offset + 3] << 8);
            }
            out[2*i] = clip(left);
            out[2*i+1] = clip(right);
        }
    }

    private static short clip(float x) { return (short) Math.min(32767, Math.max(-32768, Math.round(x))); }
}
