package com.newtube.mobile.stems;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class StemMixTest {
    private static ByteBuffer pcm(int n) {
        return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
    }

    @Test public void bypassIsBitExactAcrossRatesAndPartialBuffers() {
        Random random = new Random(27);
        for (int rate : new int[]{8000,44100,48000,96000,192000}) {
            StemMix mixer = new StemMix(rate);
            for (int n = 1; n <= 4096; n *= 2) {
                ByteBuffer in = pcm(n), out = pcm(n);
                random.nextBytes(in.array());
                mixer.stereo(in, out, StemMix.ALL);
                assertEquals(0, in.remaining());
                assertArrayEquals(in.array(), out.array());
            }
        }
    }

    @Test public void stereoCenterRejectionPreservesSidesAndResetsCleanly() {
        int mix = StemMix.change(StemMix.ALL,0,0);
        StemMix mixer = new StemMix(48000);
        for (int sign : new int[]{1,-1}) {
            mixer.reset();
            mixer.prime(mix);
            ByteBuffer in = pcm(48000 * 4), out = pcm(48000 * 4);
            for (int i = 0; i < 48000; i++) {
                short x = (short)(12000 * Math.sin(2 * Math.PI * 800 * i / 48000));
                in.putShort(x).putShort((short)(sign*x));
            }
            in.flip();
            mixer.stereo(in, out, mix);
            if (sign == -1) assertArrayEquals(in.array(),out.array());
            else {
                double power = 0;
                for (int i = 24000; i < 48000; i++) power += Math.pow(out.getShort(i*4), 2);
                assertTrue(Math.sqrt(power/24000) < 4000);
            }
            mixer.reset();
            in.rewind();
            out.clear();
            mixer.stereo(in, out, StemMix.ALL);
            assertArrayEquals(in.array(),out.array());
        }
    }

    @Test public void rapidUpdatesDoNotDriftOrLeakChannels() {
        Random random = new Random(27);
        StemMix mixer = new StemMix(44100);
        int gains = StemMix.ALL;
        ByteBuffer in = pcm(512), out = pcm(512);
        for (int block = 0; block < 10000; block++) {
            int channel = block % 4, level = random.nextInt(101);
            gains = StemMix.change(gains,channel,level);
            assertEquals(level,StemMix.gain(gains,channel));
            random.nextBytes(in.array());
            in.rewind();
            out.clear();
            mixer.stereo(in, out, gains);
            assertEquals(in.capacity(),out.position());
        }
        for (int i = 0; i < 64; i++) {
            in.rewind();
            out.clear();
            mixer.stereo(in, out, StemMix.ALL);
        }
        assertArrayEquals(in.array(),out.array());
        assertThrows(IllegalArgumentException.class, () -> StemMix.change(0,3,101));
    }
}
