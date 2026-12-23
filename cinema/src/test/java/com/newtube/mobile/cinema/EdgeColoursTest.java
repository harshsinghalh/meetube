package com.newtube.mobile.cinema;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class EdgeColoursTest {
    private final float[] rgb = new float[EdgeColours.HEIGHT * EdgeColours.WIDTH * 3];

    @Test public void separateEdgesAndIgnoreTheMiddle() {
        for (int i = 0; i < rgb.length / 3; i++) {
            int x = i % EdgeColours.WIDTH;
            rgb[3*i + (x < 4 ? 0 : x >= 28 ? 2 : 1)] = 1;
        }
        EdgeColours e = new EdgeColours(true,true,false,1,3,1);
        e.sample(rgb,33);
        assertTrue(e.tick(8));
        for (int i=0; i<EdgeColours.COUNT; i++) {
            assertEquals(i < EdgeColours.ZONES ? 1 : 0, e.visible[3*i], .0001f);
            assertEquals(0, e.visible[3*i+1], .0001f);
            assertEquals(i < EdgeColours.ZONES ? 0 : 1, e.visible[3*i+2], .0001f);
        }
        e.sample(rgb,33);
        assertFalse(e.tick(8));
    }

    @Test public void solidMixesRowsAndGradientPreservesThem() {
        Arrays.fill(rgb, 0, rgb.length / 2, 1);
        for (boolean gradient : new boolean[]{false,true}) {
            EdgeColours e = new EdgeColours(gradient,true,false,1,3,1);
            e.sample(rgb,16);
            e.tick(8);
            assertEquals(gradient ? 1 : .5, e.visible[0], .001);
            assertEquals(gradient ? 0 : .5, e.visible[3 * (EdgeColours.ZONES - 1)], .001);
        }
    }

    @Test public void flashIsDampedAndIdenticalSamplesLetTheTransitionFinish() {
        EdgeColours e = new EdgeColours(true,true,false,1,3,1);
        e.sample(rgb,16);
        e.tick(8);
        Arrays.fill(rgb,1);
        e.sample(rgb,16);
        e.tick(16);
        assertTrue(e.visible[0] > 0 && e.visible[0] < .15);
        for (int n=0;n<20;n++) { e.sample(rgb,16); e.tick(16); }
        assertEquals(1,e.visible[0],.001);
        assertFalse(e.tick(16));
    }

    private float[] render(boolean adaptive, int colour, int strength) {
        EdgeColours e = new EdgeColours(true,true,adaptive,colour,strength,1);
        e.sample(rgb, 33);
        e.tick(8);
        return e.visible;
    }

    @Test public void noColourCastInGreysShadowsAndWhiteHighlights() {
        for (int setting=0; setting<4; setting++) {
            for (float input : new float[]{Float.NaN, -1, 0, .01f, .3f, .7f, 1, Float.POSITIVE_INFINITY}) {
                Arrays.fill(rgb,input);
                float[] out = render(true,setting,3);
                for (float v : out) {
                    assertTrue(Float.isFinite(v));
                    assertEquals(out[0],v,.00001f);
                    if (!(input > 0)) assertEquals(0,v,0);
                    if (input >= 1) assertTrue(v > .35f && v < .55f);
                }
            }
        }
    }

    @Test public void richPreservesHueAndIntensityStepsForEachPrimary() {
        for (int channel=0; channel<3; channel++) {
            for (int i=0; i<rgb.length; i+=3) {
                rgb[i + channel] = .4f;
                rgb[i + (channel+1)%3] = .25f;
                rgb[i + (channel+2)%3] = .1f;
            }
            float[] natural = render(false,1,3);
            float[] rich = render(false,3,3);
            assertTrue(rich[channel] > .65f);
            assertTrue(rich[(channel+2)%3] < natural[(channel+2)%3]);
            for (int power=0; power<4; power++) {
                float[] out = render(false,3,power);
                assertEquals(rich[channel]*(power+1)*.25f,out[channel],.0001f);
                assertEquals((out[channel]+out[(channel+2)%3])/2,out[(channel+1)%3],.0001f);
                assertEquals(out[channel],out[3*EdgeColours.ZONES+channel],.0001f);
            }
        }
    }

    @Test public void dimColouredScenesGetALiftWithoutLightingBlackBars() {
        for (int y = 0; y < EdgeColours.HEIGHT / 2; y++) {
            for (int x = 0; x < 4; x++) {
                int row = 3 * y * EdgeColours.WIDTH;
                rgb[row+3*x] = .2f;
                rgb[row+3*(EdgeColours.WIDTH-1-x)+2] = .2f;
            }
        }
        float[] light = render(true,2,3);
        for (int z = 0; z < EdgeColours.ZONES; z++) {
            int left = 3*z, right = left + 3*EdgeColours.ZONES;
            assertEquals(light[left],light[right+2],.00001);
            assertEquals(0,light[left+1]+light[left+2]+light[right]+light[right+1],0);
            if (z < EdgeColours.ZONES/2) assertTrue(light[left] > .58f && light[left] < .65f);
            else assertEquals(0,light[left],0);
        }
    }

    @Test public void oneColourfulPixelSurvivesWhiteTextOnBothEdges() {
        Arrays.fill(rgb,1);
        for (int x : new int[]{0,EdgeColours.WIDTH-1}) rgb[x*3+1] = rgb[x*3+2] = 0;
        float[] out = render(true,2,3);
        assertTrue(out[0] - out[1] > .4f);
        assertEquals(out[1],out[2],.0001f);
        assertEquals(out[0],out[3*EdgeColours.ZONES],.0001f);
        assertEquals(out[3],out[4],.0001f);
    }

    @Test public void aFlashOnOneSideIsDampedEvenWithTheOtherSideBlack() {
        EdgeColours e = new EdgeColours(true,true,true,2,3,1);
        e.sample(rgb,16);
        e.tick(8);
        for (int y=0; y<EdgeColours.HEIGHT; y++) {
            int i = y*EdgeColours.WIDTH*3;
            Arrays.fill(rgb,i,i+12,1);
        }
        e.sample(rgb,16);
        e.tick(16);
        assertTrue(e.visible[0] > 0 && e.visible[0] < .065f);
        e.tick(300);
        assertTrue(e.visible[0] > .45f && e.visible[0] < .55f);
        for (int i=3*EdgeColours.ZONES; i<e.visible.length; i++) assertEquals(0,e.visible[i],0);
    }

    @Test public void stress() {
        Random r = new Random(2026);
        int cases = Integer.parseInt(System.getenv().getOrDefault("CINEMA_STRESS", "100"));
        long[] times = new long[cases * 1000];
        float[] left = new float[3 * EdgeGradient.STOPS];
        float[] right = new float[left.length];
        float[] outerLeft = new float[left.length], outerRight = new float[left.length];
        for (int n=0; n<cases; n++) {
            EdgeColours e = new EdgeColours(r.nextBoolean(),r.nextBoolean(),r.nextBoolean(),
                    r.nextInt(4),r.nextInt(4),r.nextInt(3));
            for (int frame=0;frame<1000;frame++) {
                for (int j=0; j<24; j++) {
                    int i = (r.nextInt(EdgeColours.HEIGHT) * EdgeColours.WIDTH + (r.nextBoolean() ? 0 : 28)) * 3;
                    Arrays.fill(rgb,i,i+12,r.nextFloat()*2-.2f);
                }
                long start = System.nanoTime();
                e.sample(rgb,17);
                e.tick(8.33f);
                EdgeGradient.fill(e.visible,0,left);
                EdgeGradient.fill(e.visible,1,right);
                EdgeGradient.fill(e.visible,0,outerLeft,true);
                EdgeGradient.fill(e.visible,1,outerRight,true);
                times[n*1000+frame] = System.nanoTime()-start;
                for (float v:left) assertTrue(Float.isFinite(v) && v >= -.001f && v <= 1.001f);
                for (float v:right) assertTrue(Float.isFinite(v) && v >= -.001f && v <= 1.001f);
                for (float v:outerLeft) assertTrue(Float.isFinite(v) && v >= -.001f && v <= 1.001f);
                for (float v:outerRight) assertTrue(Float.isFinite(v) && v >= -.001f && v <= 1.001f);
                for (float v:e.visible) assertTrue(Float.isFinite(v) && v >= -.001f && v <= 1.001f);
            }
        }
        Arrays.sort(times);
        System.out.printf("%d synthetic samples, sample + tick + both gradients, p50 %d ns, p95 %d ns, p99 %d ns%n",
                times.length,times[500*cases],times[950*cases],times[990*cases]);
    }
}
