package com.newtube.mobile.stems;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/** Host throughput diagnostic. Synthetic PCM only. No disk or Android device timing. */
public final class MixerBench {
    private static final int BLOCK = 480, RATE = 48000;
    private static volatile int checksum;

    public static void main(String[] args) {
        System.out.printf("JVM %s %s, %s, %s, %d Hz, %d stereo frames per block%n",
                System.getProperty("java.vm.name"),System.getProperty("java.version"),
                System.getProperty("os.name"),System.getProperty("os.arch"), RATE, BLOCK);
        for (int mode = 0; mode < 3; mode++) measure(mode);
    }

    private static void measure(int mode) {
        Random random = new Random(27);
        StemMix mixer = new StemMix(RATE);
        byte[][] sources = new byte[4][BLOCK*4];
        for (byte[] source : sources) random.nextBytes(source);
        ByteBuffer pcm = ByteBuffer.allocateDirect(BLOCK*4).order(ByteOrder.nativeOrder());
        pcm.put(sources[0]).flip();
        ByteBuffer output = ByteBuffer.allocateDirect(BLOCK*4).order(ByteOrder.nativeOrder());
        short[] sum = new short[BLOCK*2];
        long[] nanos = new long[60000];
        int mix = StemMix.ALL;
        for (int i = -5000; i < nanos.length; i++) {
            if (mode != 0) mix = StemMix.change(mix,i & 3,random.nextInt(101));
            if (i % 73 == 0) mixer.reset();
            pcm.rewind();
            output.clear();
            long start = System.nanoTime();
            if (mode == 2) mixer.separated(sources,sum,BLOCK,mix);
            else mixer.stereo(pcm,output,mix);
            long elapsed = System.nanoTime()-start;
            if (i >= 0) nanos[i] = elapsed;
            checksum = checksum*31 + (mode == 2 ? sum[0] : output.getShort(0));
        }
        Arrays.sort(nanos);
        System.out.printf(Locale.ROOT,
                "%s blocks=%d median_us=%.3f p95_us=%.3f p99_us=%.3f max_us=%.3f over_10ms=%d checksum=%d%n",
                new String[]{"unity","live","prepared"}[mode],nanos.length,nanos[30000]/1e3,
                nanos[57000]/1e3,nanos[59400]/1e3,nanos[59999]/1e3,
                Arrays.stream(nanos).filter(x -> x>10_000_000L).count(),checksum);
    }
}
