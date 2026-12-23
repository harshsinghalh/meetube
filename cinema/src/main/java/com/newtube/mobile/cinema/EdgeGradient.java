package com.newtube.mobile.cinema;

/** Reconstruct a continuous strip from the centre samples of one video edge. */
final class EdgeGradient {
    private static final int ZONES = EdgeColours.ZONES;
    static final int STOPS = 2 * ZONES + 1;
    private static final int RADIUS = 5;
    private static final double[] CENTRE = weights(2 * RADIUS + 1);
    private static final double[] BOUNDARY = weights(2 * RADIUS);

    private EdgeGradient() {}

    // A Gaussian with sigma = two zones, truncated at 2.5 sigma. Evaluate it
    // once at whole and half-zone offsets. Normalise each set separately so
    // uniform footage stays equally bright at the centres and between them.
    private static double[] weights(int count) {
        double[] kernel = new double[count];
        double sum = 0;
        for (int i = 0; i < count; i++) {
            double distance = i - (count - 1) * .5;
            kernel[i] = Math.exp(-distance * distance / 8);
            sum += kernel[i];
        }
        for (int i = 0; i < count; i++) kernel[i] /= sum;
        return kernel;
    }

    static void fill(float[] colours, int side, float[] output) {
        int start = side * ZONES * 3;
        for (int stop = 0; stop < STOPS; stop++) {
            double[] kernel = (stop & 1) == 0 ? BOUNDARY : CENTRE;
            int first = stop / 2 - RADIUS;
            double r = 0, g = 0, b = 0;
            for (int k = 0; k < kernel.length; k++) {
                // Extend this side's end colours without sampling the opposite edge.
                int zone = Math.max(0, Math.min(ZONES - 1, first + k));
                int i = start + zone * 3;
                r += kernel[k] * colours[i];
                g += kernel[k] * colours[i+1];
                b += kernel[k] * colours[i+2];
            }
            output[3*stop] = (float) r;
            output[3*stop+1] = (float) g;
            output[3*stop+2] = (float) b;
        }
    }
}
