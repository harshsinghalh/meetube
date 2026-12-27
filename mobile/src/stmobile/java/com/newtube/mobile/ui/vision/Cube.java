package com.newtube.mobile.ui.vision;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CancellationException;

/** Encoded SDR, red varies fastest. Immutable after construction. */
public final class Cube {
    public static final int LIMIT = 24*1024*1024;
    final int n;
    private final float[] data, low, scale;
    private Cube(int n,float[] data,float[] low,float[] high){
        this.n=n;this.data=data;this.low=low.clone();scale=new float[3];
        for(int c=0;c<3;c++){
            if(high[c]-low[c]<1e-6f)throw new IllegalArgumentException("Invalid LUT domain");
            scale[c]=1/(high[c]-low[c]);
        }
    }
    static Cube unit(int n,float[] table){
        if(n<2||n>65||table.length!=n*n*n*3)throw new IllegalArgumentException("Bad LUT dimensions");
        for(float f:table)if(!Float.isFinite(f))throw new IllegalArgumentException("Non-finite LUT");
        return new Cube(n,table,new float[3],new float[]{1,1,1});
    }
    static float clamp(float f){return Math.max(0,Math.min(1,f));}
    static void cancel(){if(Thread.currentThread().isInterrupted())throw new CancellationException();}
    public static Cube read(InputStream stream)throws IOException{
        BufferedInputStream in=new BufferedInputStream(stream);
        byte[] line=new byte[2048];
        int count=0,size=0,n=0,k=0,number=0;
        float[] lo={0,0,0},hi={1,1,1},data=null;
        boolean min=false,max=false;
        while(true){
            int b=in.read();
            if(++count>LIMIT)throw new IOException("LUT exceeds 24 MiB");
            if(b!=-1 && b!='\n'){
                if(size==line.length)throw new IOException("LUT line too long");
                line[size++]=(byte)b; continue;
            }
            cancel();number++;
            String s=new String(line,0,size,StandardCharsets.UTF_8);size=0;
            if(number==1 && s.startsWith("\ufeff"))s=s.substring(1);
            int hash=s.indexOf('#');if(hash>=0)s=s.substring(0,hash);
            s=s.trim();
            if(!s.isEmpty()){
                try{
                    String[] t=s.split("\\s+",4);
                    if(t[0].equals("TITLE") && k==0){ /* untrusted metadata, never used */ }
                    else if(t[0].equals("LUT_3D_SIZE") && n==0 && t.length==2){
                        n=Integer.parseInt(t[1]);
                        if(n<2 || n>65)throw new IOException("Choose a 3D LUT of size 2 to 65");
                        data=new float[n*n*n*3];
                    }else if(t.length==4 && k==0 && (t[0].equals("DOMAIN_MIN")||t[0].equals("DOMAIN_MAX"))){
                        boolean lower=t[0].equals("DOMAIN_MIN");
                        if(lower?min:max)throw new IOException("Repeated domain");
                        if(lower)min=true;else max=true;
                        for(int c=0;c<3;c++)(lower?lo:hi)[c]=value(t[c+1]);
                    }else{
                        if(t.length!=3 || data==null || k>=data.length)throw new IOException("Expected 3D LUT data on line "+number);
                        for(String v:t)data[k++]=value(v);
                    }
                }catch(IllegalArgumentException e){throw new IOException("Invalid LUT value on line "+number,e);}
            }
            if(b<0)break;
        }
        if(data==null||k!=data.length)throw new IOException("Incomplete 3D LUT");
        try{return new Cube(n,data,lo,hi);}catch(IllegalArgumentException e){throw new IOException(e.getMessage(),e);}
    }
    private static float value(String v){
        float f=Float.parseFloat(v);
        if(!Float.isFinite(f)||Math.abs(f)>64)throw new IllegalArgumentException();
        return f;
    }
    void sample(float r,float g,float b,float[] out){
        float x=clamp((r-low[0])*scale[0])*(n-1), y=clamp((g-low[1])*scale[1])*(n-1), z=clamp((b-low[2])*scale[2])*(n-1);
        int i=Math.min((int)x,n-2),j=Math.min((int)y,n-2),l=Math.min((int)z,n-2);
        x-=i;y-=j;z-=l;
        int row=3*n,slice=row*n,base=3*i+row*j+slice*l;
        for(int c=0;c<3;c++){
            int a=base+c,d=a+slice;
            float p=lerp(lerp(data[a],data[a+3],x),lerp(data[a+row],data[a+row+3],x),y);
            float q=lerp(lerp(data[d],data[d+3],x),lerp(data[d+row],data[d+row+3],x),y);
            out[c]=clamp(lerp(p,q,z));
        }
    }
    static float lerp(float a,float b,float t){return a+(b-a)*t;}
    int pixel(int argb,float[] tmp){
        sample((argb>>16&255)/255f,(argb>>8&255)/255f,(argb&255)/255f,tmp);
        return (argb&0xff000000)|Math.round(tmp[0]*255)<<16|Math.round(tmp[1]*255)<<8|Math.round(tmp[2]*255);
    }
    public void write(OutputStream stream)throws IOException{
        BufferedWriter w=new BufferedWriter(new OutputStreamWriter(stream,StandardCharsets.US_ASCII));
        w.write("TITLE \"MeeVision SDR\"\nLUT_3D_SIZE "+n+"\n");
        for(int c=0;c<2;c++){
            w.write(c==0?"DOMAIN_MIN":"DOMAIN_MAX");
            for(int i=0;i<3;i++)w.write(" "+Float.toString(c==0?low[i]:low[i]+1/scale[i]));
            w.newLine();
        }
        for(int i=0;i<data.length;i+=3){
            if((i&1023)==0)cancel();
            w.write(Float.toString(data[i]));w.write(' ');w.write(Float.toString(data[i+1]));w.write(' ');w.write(Float.toString(data[i+2]));w.newLine();
        }
        w.flush();
    }
}
