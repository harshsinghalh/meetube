package com.newtube.mobile.cinema;

/**
 * Standalone Android Runtime check. Only this driver goes into the test dex.
 * The colour and gradient classes must be supplied by the downloaded release APK.
 */
public final class ApkColourTest {
    public static void main(String[] args) {
        System.out.println("Starting the APK colour test");
        int w = EdgeColours.WIDTH, h = EdgeColours.HEIGHT;
        EdgeColours engine = new EdgeColours(true, true, true, 2, 3, 1);
        float[] pixels = new float[w*h*3];
        float[] stops = new float[EdgeGradient.STOPS*3];
        float[] peakStep = new float[2];
        int reversals = 0;
        for (int frame = 0; frame < 32; frame++) {
            // Move two contrasting stripes past the upper corners. Trade red and blue
            // with each new frame, preserving a hard boundary at mid-height.
            for (int y = 0; y < h; y++) {
                boolean stripe = y == 2 + frame%6 || y == 7 + frame%6;
                for (int x = 0; x < w; x++) {
                    boolean red = (x < w/2) ^ (y >= h/2) ^ ((frame & 1) == 1);
                    int i = 3*(y*w+x);
                    pixels[i] = stripe || red ? .9f : .06f;
                    pixels[i+1] = stripe ? .85f : .1f;
                    pixels[i+2] = stripe || red ? .04f : .95f;
                }
            }
            engine.sample(pixels, 33);
            engine.tick(1000);
            for (int side = 0; side < 2; side++) {
                for (int mode = 0; mode < 2; mode++) {
                    EdgeGradient.fill(engine.visible, side, stops, mode == 1);
                    int row = 18*3;
                    float direction = (side == (frame & 1)) ? 1f : -1f;
                    if (direction * (stops[row] - stops[row+2]) < .5f) {
                        throw new AssertionError("Wrong colour at frame " + frame + ", side " + side);
                    }
                    for (int i = 0; i < stops.length; i++) {
                        if (!(stops[i] >= 0 && stops[i] <= 1)) throw new AssertionError("Invalid channel");
                        if (i >= 3) peakStep[mode] = Math.max(peakStep[mode], Math.abs(stops[i]-stops[i-3]));
                    }
                }
            }
            if (frame != 0) reversals++;
        }
        if (!(peakStep[0] < .13f && peakStep[1] < .08f && peakStep[0] > peakStep[1])) {
            throw new AssertionError("Unexpected gradient steps " + peakStep[0] + ", " + peakStep[1]);
        }
        System.out.println("PASS " + reversals + " reversals, max step between stops "
                + peakStep[0] + " inner, " + peakStep[1] + " outer");
    }
}
