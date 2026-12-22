package com.newtube.mobile.cinema;

/** Reconstruct a continuous strip from the centre samples of one video edge. */
final class EdgeGradient {
    private static final int ZONES = EdgeColours.ZONES;
    static final int STOPS = 2 * ZONES + 1;

    private EdgeGradient() {}

    // A cubic B-spline sampled at the zone centres and boundaries. Folding a
    // 1:2:1 average into its weights reduces the influence of a one-zone accent
    // such as a logo. Each set sums to one and cannot overshoot the input.
    // Clamp at the ends of THIS side, never at the ends of the combined array.
    static void fill(float[] colours, int side, float[] output) {
        int start = side * ZONES * 3;
        int end = start + (ZONES - 1) * 3;
        for (int z = 0; z <= ZONES; z++) {
            int i = start + z * 3;
            int a = Math.max(start, i - 9), b = Math.max(start, i - 6);
            int c = Math.max(start, i - 3), d = Math.min(end, i);
            int e = Math.min(end, i + 3), f = Math.min(end, i + 6);
            for (int channel = 0; channel < 3; channel++) {
                int j = 6 * z + channel;
                output[j] = ((colours[a+channel] + colours[f+channel])
                        + 25 * (colours[b+channel] + colours[e+channel])
                        + 70 * (colours[c+channel] + colours[d+channel])) / 192;
                if (z < ZONES) {
                    output[j+3] = ((colours[b+channel] + colours[f+channel])
                            + 6 * (colours[c+channel] + colours[e+channel])
                            + 10 * colours[d+channel]) / 24;
                }
            }
        }
    }
}
