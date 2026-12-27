package com.newtube.mobile.ui.hable;

import java.nio.*;
import java.nio.file.*;
import java.util.Arrays;

/** CPU-only development timing. No mic, endpoint waiting, UI, Android or speech service. */
public final class LocalTiming {
    private static volatile int sink;

    private static void measure(String label, int count, Runnable op) {
        for (int i=0;i<500;i++) op.run();
        long[] ns=new long[count];
        for (int i=0;i<count;i++) {
            long now=System.nanoTime();
            op.run();
            ns[i]=System.nanoTime()-now;
        }
        Arrays.sort(ns);
        System.out.printf(java.util.Locale.ROOT,"%s n=%d p50=%.3f p95=%.3f p99=%.3f ms%n",
                label,count,ns[count/2-1]/1e6,ns[count*95/100-1]/1e6,ns[count*99/100-1]/1e6);
    }

    public static void main(String[] args) throws Exception {
        final float[][][] profile={WakeCheck.sample("slt0",0), WakeCheck.sample("slt1",0), WakeCheck.sample("slt2",0)};
        byte[] bytes=Files.readAllBytes(Path.of("slt5.pcm"));
        ShortBuffer source=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        short[][] blocks=new short[32+source.remaining()/WakePhrase.HOP][WakePhrase.HOP];
        int i=12;
        while(source.hasRemaining()){
            source.get(blocks[i++],0,Math.min(WakePhrase.HOP,source.remaining()));
        }
        Segmenter stream=new Segmenter();
        measure("Cepstra, segmentation and template decision",2000,()->{
            boolean match=false;
            for(short[] hop:blocks) {
                float[][] word=stream.accept(hop);
                if(word!=null) match=WakePhrase.matches(profile,word);
            }
            if(!match) throw new AssertionError("Lost the target");
            sink++;
        });
        measure("Parse a two-part command",20000,()->{
            Command action=Command.parse("Hable, go back ten seconds and turn on English captions.");
            if(action.second==null) throw new AssertionError();
            sink+=action.amount;
        });
    }
}
