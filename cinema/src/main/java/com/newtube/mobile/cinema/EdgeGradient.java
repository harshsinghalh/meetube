package com.newtube.mobile.cinema;

/** Reconstruct a continuous strip from the centre samples of one video edge. */
final class EdgeGradient {
    private static final int ZONES = EdgeColours.ZONES;
    static final int STOPS = 2 * ZONES + 1;
    // A narrow footprint follows details next to the screen. Half-zone samples
    // are computed from the source rather than duplicated LED rows.
    private static final double[] FOCUSED = weights(11, 1.48);
    private static final double[] FOCUSED_BOUNDARY = weights(10, 1.48);
    private static final double[] WIDE = weights(13, 2.65);
    private static final double[] WIDE_BOUNDARY = weights(12, 2.65);
    private static final int RADIUS = 5;
    private static final double[] CENTRE = weights(2 * RADIUS + 1, 2);
    private static final double[] BOUNDARY = weights(2 * RADIUS, 2);

    // Farther from the picture, spread small details over a wider area.
    private static final double[] OUTER_CENTRE = weights(17, 3.5);
    private static final double[] OUTER_BOUNDARY = weights(16, 3.5);

    private EdgeGradient() {}

    // Evaluate the inner and outer Gaussian kernels
    // once at whole and half-zone offsets. Normalise each set separately so
    // uniform footage stays equally bright at the centres and between them.
    private static double[] weights(int count, double sigma) {
        double[] kernel = new double[count];
        double sum = 0;
        for (int i = 0; i < count; i++) {
            double distance = i - (count - 1) * .5;
            kernel[i] = Math.exp(-distance * distance / (2 * sigma * sigma));
            sum += kernel[i];
        }
        for (int i = 0; i < count; i++) kernel[i] /= sum;
        return kernel;
    }

    static void fill(float[] colours, int side, float[] output) {
        fill(colours, side, output, false);
    }

    static void fill(float[] colours, int side, float[] output, boolean diffuse) {
        fill(colours,side,output,diffuse,1);
    }

    static void fill(float[] colours, int side, float[] output, boolean diffuse, int spread) {
        double[] centre = diffuse ? OUTER_CENTRE : spread == 0 ? FOCUSED : spread == 2 ? WIDE : CENTRE;
        double[] boundary = diffuse ? OUTER_BOUNDARY :
                spread == 0 ? FOCUSED_BOUNDARY : spread == 2 ? WIDE_BOUNDARY : BOUNDARY;
        int start = side * ZONES * 3;
        for (int stop = 0; stop < STOPS; stop++) {
            double[] kernel = (stop & 1) == 0 ? boundary : centre;
            int first = stop / 2 - centre.length / 2;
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
