package com.newtube.mobile.ui.hable;

import java.util.Arrays;

/** Endpoint detection for an isolated wake phrase. Discard oversized continuous speech. */
final class Segmenter {
    private final short[] phrase=new short[WakePhrase.HOP*WakePhrase.LIMIT];
    private final WakePhrase detector=new WakePhrase();
    private double floor=70;
    private int frames,quiet,warmup;
    private boolean overflow;
    // Preserve natural pauses between “Hey” and “Habble”. Silence is
    // counted separately so the final pause never consumes phrase capacity.
    private final int end;
    private final boolean twoWords;
    Segmenter(){this(false);}
    Segmenter(boolean twoWords){this.twoWords=twoWords;end=twoWords?15:8;}
    private final double[] volume=new double[WakePhrase.LIMIT];
    private double peak;
    float level;

    float[][] accept(short[] hop){
        if(hop.length!=WakePhrase.HOP) throw new IllegalArgumentException();
        double sum=0;
        for(short x:hop) sum+=(double)x*x;
        double rms=Math.sqrt(sum/hop.length);
        level=(float)Math.min(1,rms/2300);
        if(warmup<10){
            warmup++;
            // Do not train the noise floor on the user's first syllable.
            if(frames==0 && rms<Math.max(180,floor*2.8)){
                floor=.85*floor+.15*rms;
                return null;
            }
        }
        boolean voice=rms>Math.max(130,floor*(frames>0?1.9:2.8));
        if(frames==0 && !voice){ floor=.96*floor+.04*rms;return null; }
        // Once a phrase is too long to match, learn a sustained noise bed.
        // Otherwise a fan or music present at startup can keep us in overflow
        // forever. Never change the floor while a valid sample is pending.
        if(overflow) floor=.92*floor+.08*Math.min(rms,8000);
        if(voice){
            if(frames+quiet>=WakePhrase.LIMIT) overflow=true;
            if(!overflow){
                frames+=quiet;
                volume[frames]=rms;
                peak=Math.max(peak,rms);
                System.arraycopy(hop,0,phrase,frames++*hop.length,hop.length);
            }
            quiet=0;
            return null;
        }
        if(++quiet<end) return null;
        float[][] out=null;
        if(!overflow && frames>=WakePhrase.MIN){
            if(!twoWords)out=detector.extract(phrase,frames);
            else {
                // Keep the recognizable syllables aligned even when the mic
                // cuts off faint consonants at the edges. Preserve inner gaps
                // but give low-energy frames less influence on the match.
                final double edge=peak*.08;
                int from=0,to=frames;
                while(from<to && volume[from]<edge)from++;
                while(to>from && volume[to-1]<edge)to--;
                if(to-from>=WakePhrase.MIN){
                    float[][] data=detector.extract(phrase,frames);
                    for(int j=from;j<to;j++){
                        float weight=(float)Math.min(1,volume[j]/(peak*.2));
                        for(int k=0;k<WakePhrase.DIM;k++)data[j][k]*=weight;
                    }
                    out=Arrays.copyOfRange(data,from,to);
                }
            }
        }
        if(overflow) floor=Math.max(floor,Math.min(1600,rms));
        clear();
        return out;
    }
    void clear(){peak=0;Arrays.fill(volume,0);overflow=false;frames=quiet=0;Arrays.fill(phrase,(short)0);}
}
