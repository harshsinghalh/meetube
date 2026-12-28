package com.newtube.mobile.ui.hable;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** App-private, no-backup state shared with :myott. Only the settings screen writes profiles. */
final class Profile {
    private static final ExecutorService FILES=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    boolean show=true, motion=true, left, voice, system, wake, spoken;
    int palette, size=1, language, design;
    boolean edges=true, background, hey;
    float vertical=.83f;
    boolean shimmer;
    float[][][] samples;

    private static File path(Context c,String name){ return new File(c.getNoBackupFilesDir(),"hable-"+name); }
    private static Profile read(Context c) {
        Profile v=new Profile();
        try (DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(path(c,"preferences"))))){
            int version=in.readInt(); if(version<1 || version>3)return v;
            v.show=in.readBoolean();v.motion=in.readBoolean();v.left=in.readBoolean();
            v.voice=in.readBoolean();v.system=in.readBoolean();v.spoken=in.readBoolean();
            v.palette=in.readUnsignedByte()%3;v.size=in.readUnsignedByte()%3;v.language=in.readUnsignedByte()%3;
            v.vertical=in.readFloat();
            if(version==1 || !(v.vertical>=.68f && v.vertical<=.92f)) v.vertical=.83f;
            v.wake=in.readBoolean();
            if(in.readBoolean()) v.samples=WakePhrase.read(in);
            if(version>=2)v.shimmer=in.readBoolean();
            if(version>=3){
                int shape=in.readUnsignedByte();
                v.design=shape<=2?shape:0;
                v.edges=in.readBoolean();
                v.background=in.readBoolean();
                v.hey=in.readBoolean();
            }
            v.wake &= v.samples!=null && v.show && v.voice && !path(c,"muted").exists();
            v.background &= v.wake;
            return v;
        } catch(IOException bad){return new Profile();}
    }
    static void load(Context c,Consumer<Profile> result){
        Context app=c.getApplicationContext();
        FILES.execute(()->{
            Profile p=read(app);
            MAIN.post(()->result.accept(p));
        });
    }
    static boolean muted(Context c){return path(c,"muted").exists();}
    static void mute(Context c) {
        HableService.stop(c);
        Context app=c.getApplicationContext();
        FILES.execute(()->{
            try {
                path(app,"muted").createNewFile();
            }
            catch(IOException e){ failure(app); }
            app.sendBroadcast(new android.content.Intent(Hable.MUTED).setPackage(app.getPackageName()));
        });
    }
    private static void failure(Context c) {
        MAIN.post(()->android.widget.Toast.makeText(c,"Couldn’t save Hable settings",android.widget.Toast.LENGTH_LONG).show());
    }
    void save(Context c,boolean rearm) {
        Context app=c.getApplicationContext();
        byte[] data;
        try {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(bytes);
            out.writeInt(3);
            out.writeBoolean(show);out.writeBoolean(motion);out.writeBoolean(left);
            out.writeBoolean(voice);out.writeBoolean(system);out.writeBoolean(spoken);
            out.writeByte(palette);out.writeByte(size);out.writeByte(language);
            out.writeFloat(vertical);out.writeBoolean(wake);out.writeBoolean(samples!=null);
            if(samples!=null) WakePhrase.write(out,samples);
            out.writeBoolean(shimmer);
            out.writeByte(design);
            out.writeBoolean(edges);
            out.writeBoolean(background && wake && voice && show && samples!=null);
            out.writeBoolean(hey);
            data=bytes.toByteArray();
        } catch(IOException e){failure(app);return;}
        FILES.execute(()->{
            AtomicFile file=new AtomicFile(path(app,"preferences"));
            FileOutputStream stream=null;
            try {
                stream=file.startWrite();stream.write(data);file.finishWrite(stream);
                File muted=path(app,"muted");
                if(rearm && muted.exists() && !muted.delete()) failure(app);
            } catch(IOException e){file.failWrite(stream);failure(app);}
        });
    }
}
