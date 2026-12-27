package com.newtube.mobile.ui.hable;

import java.util.Arrays;

/** Endpoint detection for an isolated wake phrase. Discard oversized continuous speech. */
final class Segmenter {
    private final short[] phrase=new short[WakePhrase.HOP*WakePhrase.LIMIT];
    private final WakePhrase detector=new WakePhrase();
    private double floor=70;
    private int frames,quiet,warmup;
    private boolean overflow;
    float level;

    float[][] accept(short[] hop){
        if(hop.length!=WakePhrase.HOP) throw new IllegalArgumentException();
        double sum=0;
        for(short x:hop) sum+=(double)x*x;
        double rms=Math.sqrt(sum/hop.length);
        level=(float)Math.min(1,rms/2300);
        if(warmup<10){warmup++;floor=.85*floor+.15*rms;return null;}
        boolean voice=rms>Math.max(130,floor*(frames>0?1.9:2.8));
        if(frames==0 && !voice){ floor=.96*floor+.04*rms;return null; }
        if(voice) quiet=0; else quiet++;
        if(frames<WakePhrase.LIMIT) System.arraycopy(hop,0,phrase,(frames++)*hop.length,hop.length);
        else overflow=true;
        if(quiet<8) return null;
        float[][] out=null;
        if(!overflow && frames-quiet>=WakePhrase.MIN) out=detector.extract(phrase,frames-quiet);
        if(overflow) floor=Math.max(floor,Math.min(1600,rms));
        clear();
        return out;
    }
    void clear(){overflow=false;frames=quiet=0;Arrays.fill(phrase,(short)0);}
}
