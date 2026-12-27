package com.newtube.mobile.ui.hable;

import java.io.*;
import java.util.Arrays;

/** Speaker-dependent phrase matching, never an identity or authorization check.
 * 16 kHz mono, 20 ms hops. Only normalized cepstra leave the audio thread. */
final class WakePhrase {
    static final int HOP=320, MIN=10, LIMIT=88, DIM=13, EXAMPLES=3;
    private static final int FFT=512, BINS=24;
    private static final double[] WINDOW=new double[HOP], COS=new double[FFT/2], SIN=new double[FFT/2];
    private static final int[] EDGES=new int[BINS+2];
    private static final double[][] BASIS=new double[DIM][BINS];
    static {
        for(int i=0;i<HOP;i++) WINDOW[i]=.54-.46*Math.cos(2*Math.PI*i/(HOP-1));
        for(int i=0;i<FFT/2;i++){
            COS[i]=Math.cos(2*Math.PI*i/FFT);
            SIN[i]=-Math.sin(2*Math.PI*i/FFT);
        }
        for(int i=0;i<EDGES.length;i++)
            EDGES[i]=(int)Math.round((800*Math.pow(9.0,i/(double)(BINS+1))-700)*FFT/16000);
        for(int i=0;i<DIM;i++) for(int j=0;j<BINS;j++)
            BASIS[i][j]=Math.cos(Math.PI*(i+1)*(j+.5)/BINS);
    }
    private final double[] real=new double[FFT], imag=new double[FFT], energy=new double[BINS];

    float[][] extract(short[] pcm,int frames){
        if(frames<MIN || frames>LIMIT || pcm.length<frames*HOP) throw new IllegalArgumentException();
        float[][] result=new float[frames][DIM];
        for(int k=0;k<frames;k++){
            Arrays.fill(real,0); Arrays.fill(imag,0);
            for(int i=0;i<HOP;i++){
                int s=k*HOP+i;
                real[i]=WINDOW[i]*(pcm[s]-(s==0?0:0.6*pcm[s-1]));
            }
            for(int i=1,j=0;i<FFT;i++){
                int bit=FFT>>1;
                while((j&bit)!=0){ j^=bit; bit>>=1; }
                j^=bit;
                if(i<j){ double tmp=real[i];real[i]=real[j];real[j]=tmp; }
            }
            for(int n=2;n<=FFT;n*=2) for(int i=0;i<FFT;i+=n) for(int j=0;j<n/2;j++){
                int a=i+j,b=a+n/2,r=j*(FFT/n);
                double u=real[b]*COS[r]-imag[b]*SIN[r],v=real[b]*SIN[r]+imag[b]*COS[r];
                real[b]=real[a]-u;imag[b]=imag[a]-v;real[a]+=u;imag[a]+=v;
            }
            for(int i=0;i<BINS;i++){
                double sum=0;
                int a=EDGES[i],b=EDGES[i+1],c=EDGES[i+2];
                for(int j=a;j<c;j++){
                    double w=j<b ? (double)(j-a)/(b-a) : (double)(c-j)/(c-b);
                    sum+=w*(real[j]*real[j]+imag[j]*imag[j]);
                }
                energy[i]=sum/(c-a);
            }
            double peak=0;
            for(double x:energy) peak=Math.max(x,peak);
            double bottom=peak;
            for(double x:energy) bottom=Math.min(bottom,x);
            double floor=Math.max((peak-bottom)*.003,1);
            for(int i=0;i<BINS;i++) energy[i]=Math.max(0,energy[i]-bottom*0.8);
            for(int i=0;i<BINS;i++) energy[i]=Math.log(energy[i]+floor);
            double size=1e-6;
            for(int i=0;i<DIM;i++){
                double value=0;
                for(int j=0;j<BINS;j++) value+=energy[j]*BASIS[i][j];
                result[k][i]=(float)value;
                size+=value*value;
            }
            float norm=(float)Math.sqrt(size);
            for(int i=0;i<DIM;i++) result[k][i]/=norm;
        }
        return result;
    }

    static double distance(float[][] a,float[][] b) {
        if(a.length<MIN || b.length<MIN || Math.max(a.length,b.length)>LIMIT ||
            Math.max(a.length,b.length)>1.7*Math.min(a.length,b.length)) return 10;
        double[] prev=new double[b.length+1], next=new double[b.length+1];
        Arrays.fill(prev,Double.POSITIVE_INFINITY); prev[0]=0;
        for(int i=1;i<=a.length;i++){
            Arrays.fill(next,Double.POSITIVE_INFINITY);
            for(int j=1;j<=b.length;j++){
                if(Math.abs(i/(float)a.length-j/(float)b.length)>.26) continue;
                double cost=0;
                for(int d=0;d<DIM;d++) {
                    double v=a[i-1][d]-b[j-1][d];
                    cost+=v*v;
                }
                next[j]=cost+Math.min(prev[j-1],.06+Math.min(prev[j],next[j-1]));
            }
            double[] tmp=prev;prev=next;next=tmp;
        }
        return prev[b.length]/Math.max(a.length,b.length);
    }

    static boolean matches(float[][][] profile,float[][] sample) {
        if(profile==null || profile.length!=EXAMPLES) return false;
        double[] cost=new double[EXAMPLES];
        double variation=0;
        for(int i=0;i<EXAMPLES;i++){
            cost[i]=distance(profile[i],sample);
            variation+=distance(profile[i],profile[(i+1)%EXAMPLES])/EXAMPLES;
        }
        Arrays.sort(cost);
        return cost[1] < Math.min(.17,Math.max(.048,.025+variation*.9));
    }
    static void write(DataOutputStream out,float[][][] profile) throws IOException {
        out.writeInt(0x48424c31);
        for(float[][] a:profile){
            out.writeInt(a.length);
            for(float[] row:a) for(float x:row) out.writeFloat(x);
        }
    }
    static float[][][] read(DataInputStream in) throws IOException {
        if (in.readInt()!=0x48424c31) throw new IOException("Unknown profile");
        float[][][] out=new float[EXAMPLES][][];
        for(int i=0;i<EXAMPLES;i++) {
            int len=in.readInt();
            if(len<MIN || len>LIMIT) throw new IOException("Bad sample length");
            out[i]=new float[len][DIM];
            for(float[] row:out[i]) for(int j=0;j<DIM;j++){
                float x=in.readFloat();
                if(!Float.isFinite(x) || Math.abs(x)>1.01) throw new IOException("Bad coefficient");
                row[j]=x;
            }
        }
        return out;
    }
}
