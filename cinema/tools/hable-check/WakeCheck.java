package com.newtube.mobile.ui.hable;

import java.nio.*;
import java.nio.file.*;
import java.util.*;

/** Offline synthetic regression fixture. No human input, recognition service or microphone. */
public final class WakeCheck {
    private static final boolean HEY="hey".equals(System.getenv("HABLE_TEST_MODE"));
    static float[][] sample(String name,int noise) throws Exception {
        byte[] data=Files.readAllBytes(Path.of(name+".pcm"));
        ShortBuffer pcm=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        Segmenter s=new Segmenter(HEY);
        Random random=new Random(907);
        short[] hop=new short[WakePhrase.HOP];
        for(int j=-12;j<=pcm.limit()/hop.length+16;j++){
            for(int i=0;i<hop.length;i++) {
                double v=(j>=0 && pcm.hasRemaining()?pcm.get():0)+noise*random.nextGaussian();
                hop[i]=(short)Math.min(32767,Math.max(-32768,v));
            }
            float[][] phrase=s.accept(hop);
            if(phrase!=null) return phrase;
        }
        return null;
    }
    public static void main(String[] args)throws Exception{
        for(String name:args){
            float[][][] profile={sample(name+"0",0),sample(name+"1",0),sample(name+"2",0)};
            for(int noise:HEY?new int[]{0,30,100,135}:new int[]{0,30,100}) for(int i=3;i<32;i++){
                float[][] current=sample(name+i,noise);
                boolean ok=current!=null && WakePhrase.matches(profile,current);
                System.out.printf("%s %d %d %s %s%n",name,noise,i,i<=5,ok);
            }
        }
    }
}
