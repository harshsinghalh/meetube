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
        for (int i=0; i<32; i++) {
            assertEquals(i < 16 ? 1 : 0, e.visible[3*i], .0001f);
            assertEquals(0, e.visible[3*i+1], .0001f);
            assertEquals(i < 16 ? 0 : 1, e.visible[3*i+2], .0001f);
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
            assertEquals(gradient ? 0 : .5, e.visible[45], .001);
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

    @Test public void stress() {
        Random r = new Random(2026);
        long[] times = new long[100000];
        for (int n=0; n<100; n++) {
            EdgeColours e = new EdgeColours(r.nextBoolean(),r.nextBoolean(),r.nextBoolean(),
                    r.nextInt(4),r.nextInt(4),r.nextInt(3));
            for (int frame=0;frame<1000;frame++) {
                for (int j=0; j<24; j++) {
                    int i = (r.nextInt(32) * 32 + (r.nextBoolean() ? 0 : 28)) * 3;
                    Arrays.fill(rgb,i,i+12,r.nextFloat()*2-.2f);
                }
                long start = System.nanoTime();
                e.sample(rgb,17);
                e.tick(8.33f);
                times[n*1000+frame] = System.nanoTime()-start;
                for (float v:e.visible) assertTrue(Float.isFinite(v) && v >= -.001f && v <= 1.251f);
            }
        }
        Arrays.sort(times);
        System.out.printf("100000 synthetic samples, sample + tick only, p50 %d ns, p95 %d ns, p99 %d ns%n",
                times[50000],times[95000],times[99000]);
    }
}
