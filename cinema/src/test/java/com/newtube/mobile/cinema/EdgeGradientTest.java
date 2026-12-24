package com.newtube.mobile.cinema;

import org.junit.Test;
import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.*;

public class EdgeGradientTest {
    private static final int N = EdgeColours.ZONES;
    private final float[] input = new float[6*N];
    private final float[] output = new float[3*EdgeGradient.STOPS];

    @Test public void isolatedLogoDoesNotFillAnEntireBandWithItsColour() {
        for (int side = 0; side < 2; side++) {
            Arrays.fill(input,0);
            for (int z = 0; z < N; z++) {
                int i = 3*(side*N+z);
                input[i+(z==8 ? 0 : 1)] = 1;
            }
            EdgeGradient.fill(input,side,output);
            float peak = 0;
            for (int i = 0; i < output.length; i+=3) {
                peak = Math.max(peak,output[i]);
                assertEquals(1,output[i]+output[i+1],.00001);
                assertEquals(0,output[i+2],0);
                if (i >= 3) assertTrue(Math.abs(output[i]-output[i-3]) < .035f);
            }
            assertTrue(peak > .19f && peak < .21f);
        }
    }

    @Test public void abruptChangesBlendOnBothSidesWithoutADarkSeam() {
        for (int side = 0; side < 2; side++) {
            for (int z = 0; z < N; z++) {
                input[3*(side*N+z) + (z < N/2 ? side : 2)] = 1;
            }
            EdgeGradient.fill(input,side,output);
            for (int i = 0; i < output.length; i += 3) {
                assertEquals(1, output[i+side] + output[i+2], .00001);
                assertEquals(0, output[i+1-side], 0);
                if (i > 0) {
                    float step = output[i+2] - output[i-1];
                    assertTrue("Unexpected half-zone step " + step, step >= 0 && step <= .101f);
                }
            }
            assertEquals(.5f, output[3*N+2], .00001);
        }
    }

    @Test public void continuousSkyKeepsItsSlopeAndSidesNeverMix() {
        for (int z = 0; z < N; z++) {
            input[3*z] = (z+.5f)/N;
            input[3*(N+z)+2] = 1;
        }
        EdgeGradient.fill(input,0,output);
        for (int i=0; i<EdgeGradient.STOPS; i++) {
            if (i>=10 && i<=2*N-10) assertEquals((float)i/(2*N),output[3*i],.00001);
            assertEquals(0,output[3*i+2],0);
            if (i>0) assertTrue(output[3*i]>output[3*i-3]);
        }
        EdgeGradient.fill(input,1,output);
        for (int i=0; i<output.length; i++) assertEquals(i%3==2?1:0,output[i],0);
    }

    @Test public void bothEdgesStayInRangeAndReversingTheInputMirrorsTheResult() {
        Random random = new Random(724);
        float[] mirrored = new float[output.length];
        for (int frame=0; frame<10000; frame++) {
            for (int i=0; i<3*N; i++) input[i] = input[6*N-3-(i/3)*3+i%3] = random.nextFloat();
            boolean diffuse = (frame & 1) == 1;
            EdgeGradient.fill(input,0,output,diffuse);
            EdgeGradient.fill(input,1,mirrored,diffuse);
            for (int i=0; i<output.length; i++) {
                assertTrue(output[i]>=0 && output[i]<=1);
                assertEquals(output[i],mirrored[output.length-3-(i/3)*3+i%3],.000001);
            }
        }
    }

    @Test public void focusedLightFollowsColourChangesWithoutReintroducingBands() {
        for (int z=0;z<N;z++) {
            input[3*z+(z<N/2?0:1)]=1;
            input[3*(N+z)+2]=1;
        }
        float previousWidth = 0;
        for (int spread=0;spread<3;spread++) {
            EdgeGradient.fill(input,0,output,false,spread);
            float width = 0;
            for (int i=0;i<output.length;i+=3) {
                assertEquals(0f,output[i+2],0f);
                assertEquals(1f,output[i]+output[i+1],.00001f);
                if (i>0) assertTrue(Math.abs(output[i]-output[i-3])<=.14f);
                if (output[i]>.1f && output[i]<.9f) width++;
            }
            assertTrue(width > previousWidth);
            previousWidth = width;
            EdgeGradient.fill(input,1,output,false,spread);
            for (int i=0;i<output.length;i+=3) assertEquals(1f,output[i+2],.00001f);
        }
    }
}
