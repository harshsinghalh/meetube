package com.newtube.mobile.ui.vision;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

/** Local user-selected documents only. Never part of network playback. */
final class ChromaMedia {
    final Uri uri;
    final int width,height;
    final String name;
    final Bitmap preview;
    final Scene scene;
    final boolean video,audio;
    final long duration;
    final int frames,cuts;
    ChromaMedia(Uri u,String title,Bitmap bitmap,int w,int h,boolean v,boolean a,long ms,Scene d,int count,int changes){
        uri=u;name=title;width=w;height=h;video=v;audio=a;duration=ms;preview=bitmap;scene=d;frames=count;cuts=changes;
    }
    static String name(Context c,Uri uri){
        try(android.database.Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()){
                String s=cursor.getString(0);if(s!=null)return s.substring(0,Math.min(64,s.length())).replaceAll("[\\p{Cntrl}\\p{Cf}]","");
            }
        }catch(RuntimeException ignored){}
        return "Local media";
    }
    static void check(int w,int h,long max)throws IOException{
        if(w<=0||h<=0||w>32768||h>32768||(long)w*h>max)throw new IOException("Image dimensions exceed the safe limit");
    }
    static Bitmap photo(Context c,Uri uri,boolean full,int[] dimensions)throws IOException{
        Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(d,info,src)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            dimensions[0]=w;dimensions[1]=h;
            if(w<1||h<1||w>32768||h>32768||(long)w*h>120000000L||info.isAnimated())
                throw new IllegalArgumentException("Select a still photo up to 120 MP");
            if(full&&(long)w*h>Math.min(16000000L,Runtime.getRuntime().maxMemory()/24))
                throw new IllegalArgumentException("Full-resolution export exceeds this device’s memory budget");
            if(info.getColorSpace()!=null&&Build.VERSION.SDK_INT>=33){
                ColorSpace color=info.getColorSpace();
                if(color.equals(ColorSpace.get(ColorSpace.Named.BT2020_HLG))||color.equals(ColorSpace.get(ColorSpace.Named.BT2020_PQ)))
                    throw new IllegalArgumentException("Choose an SDR image");
            }
            d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            if(!full&&Math.max(w,h)>1100){
                double factor=1100./Math.max(w,h);
                d.setTargetSize(Math.max(1,(int)(factor*w)),Math.max(1,(int)(factor*h)));
            }
        });
        if(Build.VERSION.SDK_INT>=34&&b.hasGainmap()){b.recycle();throw new IOException("Ultra HDR is unsupported. Choose an SDR copy.");}
        return b;
    }
    static Scene stats(Bitmap frame){
        Bitmap sample=Bitmap.createScaledBitmap(frame,128,80,true);
        int[] pixels=new int[128*80];sample.getPixels(pixels,0,128,0,0,128,80);
        if(sample!=frame)sample.recycle();
        return Scene.measure(pixels);
    }
    static void verifySdr(MediaFormat f)throws IOException{
        int transfer=f.getInteger(MediaFormat.KEY_COLOR_TRANSFER,MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
        if(transfer==MediaFormat.COLOR_TRANSFER_HLG||transfer==MediaFormat.COLOR_TRANSFER_ST2084||
            f.getInteger(MediaFormat.KEY_COLOR_STANDARD,0)==MediaFormat.COLOR_STANDARD_BT2020||
            f.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)||"video/dolby-vision".equals(f.getString(MediaFormat.KEY_MIME)))
            throw new IOException("HDR and BT.2020 need a supported color workflow. Select SDR.");
    }
    static ChromaMedia open(Context c,Uri uri)throws IOException{
        String type=c.getContentResolver().getType(uri);
        String title=name(c,uri);
        if(type!=null && type.startsWith("image/")){
            int[] dims=new int[2];Bitmap b=photo(c,uri,false,dims);
            Scene d=stats(b);
            if(d.count<32){b.recycle();throw new IOException("Too few opaque pixels");}
            return new ChromaMedia(uri,title,b,dims[0],dims[1],false,false,0,d,1,0);
        }
        if(type==null||!type.startsWith("video/"))throw new IOException("Select an image or a video document");
        MediaExtractor ex=new MediaExtractor();int width=0,height=0;boolean audio=false;
        try{
            ex.setDataSource(c,uri,null);
            if(ex.getDrmInitData()!=null)throw new IOException("Protected media cannot be graded");
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat f=ex.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null)continue;
                if(mime.startsWith("video/")){
                    verifySdr(f);width=f.getInteger(MediaFormat.KEY_WIDTH);height=f.getInteger(MediaFormat.KEY_HEIGHT);
                    check(width,height,34000000);
                }else if(mime.startsWith("audio/"))audio=true;
            }
        }finally{ex.release();}
        if(width<1)throw new IOException("No decodable video track");
        ArrayList<Scene> sampled=new ArrayList<>();Bitmap preview=null;
        MediaMetadataRetriever mm=new MediaMetadataRetriever();
        try{
            mm.setDataSource(c,uri);
            long duration=Long.parseLong(mm.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(duration<1||duration>86400000L)throw new IOException("Video duration must be under 24 hours");
            String rotation=mm.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if("90".equals(rotation)||"270".equals(rotation)){int swap=width;width=height;height=swap;}
            int n=(int)Math.max(3,Math.min(16,duration/2400+3)),cuts=0;
            int w=Math.max(1,960*width/Math.max(width,height)),h=Math.max(1,960*height/Math.max(width,height));
            Scene last=null;double best=-1;
            for(int i=0;i<n;i++){
                Cube.cancel();
                long pts=(2L*i+1)*duration*1000/(2*n);
                Bitmap sample=mm.getScaledFrameAtTime(pts,MediaMetadataRetriever.OPTION_CLOSEST,w,h);
                if(sample==null)continue;
                Scene d=stats(sample);
                if(last!=null && d.distance(last)>.39)cuts++;
                last=d;
                if(d.clipped<.92)sampled.add(d);
                double score=(d.tone[4]-d.tone[0])-.85*d.clipped-.1*Math.abs(.5-(double)i/n);
                if(score>best){if(preview!=null)preview.recycle();preview=sample;best=score;}else sample.recycle();
            }
            if(preview==null||sampled.isEmpty())throw new IOException("No usable SDR frames in this video");
            return new ChromaMedia(uri,title,preview,width,height,true,audio,duration,Scene.aggregate(sampled),sampled.size(),cuts);
        }catch(RuntimeException|IOException e){if(preview!=null)preview.recycle();throw e;}
        finally{mm.release();}
    }
    /** Three scanlines suffice for the optional edge-limited spatial stage. */
    static Bitmap grade(Bitmap src,Cube cube,float detail){
        int w=src.getWidth(),h=src.getHeight();
        Bitmap dest=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        int[][] lines=new int[3][w];int[] out=new int[w];float[] rgb=new float[3];
        try{
            src.getPixels(lines[0],0,w,0,0,w,1);
            for(int y=0;y<h;y++){
                Cube.cancel();
                src.getPixels(lines[(y+1)%3],0,w,0,Math.min(h-1,y+1),w,1);
                int[] current=lines[y%3],up=lines[Math.max(0,y-1)%3],down=lines[(y+1)%3];
                for(int x=0;x<w;x++){
                    int p=current[x];
                    if(detail!=0){
                        int left=current[Math.max(0,x-1)],right=current[Math.min(w-1,x+1)];
                        float length=0;
                        for(int i=0;i<3;i++){
                            int shift=i*8;
                            rgb[i]=((p>>shift)&255)-.25f*(((left>>shift)&255)+((right>>shift)&255)+((up[x]>>shift)&255)+((down[x]>>shift)&255));
                            length+=rgb[i]*rgb[i];
                        }
                        float t=Cube.clamp(((float)Math.sqrt(length)/255f-.10f)/.25f);
                        float f=detail*(1-t*t*(3-2*t));
                        int value=p&0xff000000;
                        for(int i=0;i<3;i++)value|=Math.round(255*Cube.clamp((((p>>(8*i))&255)+f*Math.max(-11.475f,Math.min(11.475f,rgb[i])))/255f))<<(8*i);
                        p=value;
                    }
                    out[x]=cube.pixel(p,rgb);
                }
                dest.setPixels(out,0,w,0,y,w,1);
            }
            return dest;
        }catch(RuntimeException|OutOfMemoryError e){dest.recycle();throw e;}
    }
    static String verifyVideo(File target,boolean audio,long ms)throws IOException{
        if(!target.isFile()||target.length()<512)throw new IOException("Incomplete video");
        MediaExtractor m=new MediaExtractor();
        try{
            m.setDataSource(target.getAbsolutePath());
            String result=null;boolean sound=false;
            for(int i=0;i<m.getTrackCount();i++){
                MediaFormat f=m.getTrackFormat(i);String type=f.getString(MediaFormat.KEY_MIME);
                if(type==null)continue;
                if(type.startsWith("video/")){
                    long time=f.getLong(MediaFormat.KEY_DURATION,0)/1000;
                    if(time<1||Math.abs(ms-time)>Math.max(1000L,ms/50))throw new IOException("Output duration mismatch");
                    verifySdr(f);
                    result=f.getInteger(MediaFormat.KEY_WIDTH)+" × "+f.getInteger(MediaFormat.KEY_HEIGHT)+" · "+type;
                }else if(type.startsWith("audio/"))sound=true;
            }
            if(result==null||audio&&!sound)throw new IOException("Missing output tracks");
            return result+(sound?" · audio included":" · silent");
        }finally{m.release();}
    }
}
