package com.newtube.mobile.ui.hable;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local-only capture. The foreground dock, trainer and optional visible service share one lease. */
final class WakeRecorder {
    interface Result {
        void finished(float[][] sample,String error);
        void level(float value);
    }
    static final ExecutorService AUDIO=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private final File lock;
    private final Context context;
    private final Result result;
    WakeRecorder(Context c, float[][][] templates,boolean hey,Result reply) {
        context=c.getApplicationContext();
        lock=new File(c.getNoBackupFilesDir(),"hable-input.lock");
        result=reply;
        AUDIO.execute(()->record(templates,hey));
    }
    void stop(){ closed=true; }
    private void record(float[][][] templates,boolean hey) {
        boolean training=templates==null;
        Context app=context;
        AudioRecord audio=null;
        short[] hop=new short[WakePhrase.HOP];
        Segmenter detector=new Segmenter(hey);
        String error=null;
        float[][] match=null;
        try (RandomAccessFile f=new RandomAccessFile(lock,"rw"); var lease=f.getChannel().tryLock()) {
            if(closed) return;
            if(lease==null) throw new IOException();
            try {
                int size=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(size<=0) throw new IOException();
                audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,Math.max(size*2,6400));
                audio.startRecording();
                if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException();
                for(int count=0;!closed;count++){
                    if (count%8==0 && JoyrideAccess.sharing(app))throw new IOException();
                    if (training && count>=450) {error="No clear phrase. Try again.";break;}
                    int used=0;
                    while(!closed && used<hop.length){
                        int n=audio.read(hop,used,hop.length-used);
                        if(n<=0) throw new IOException();
                        used+=n;
                    }
                    if(closed)break;
                    float[][] features=detector.accept(hop);
                    if(training && count%3==0){
                        float value=detector.level;
                        main.post(()->{if(!closed) result.level(value);});
                    }
                    if(features!=null && (training || WakePhrase.matches(templates,features))){
                        match=features;break;
                    }
                }
            } finally {if(audio!=null)audio.release();}
        } catch(IOException|RuntimeException e){
            error="Microphone unavailable. Check access or close other recorders.";
        } finally {
            Arrays.fill(hop,(short)0);detector.clear();
        }
        String failure=error;float[][] sample=match;
        main.post(()->{if(!closed) result.finished(sample,failure);});
    }
}
