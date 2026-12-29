package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.*;
import org.json.JSONException;

/** A single utterance, no disk recording. Decoder and capture never block each other.
 * Only the audio thread writes the fixed buffer. 'written' publishes a complete prefix. */
final class TinyVoice {
    interface Listener {
        void ready();
        void level(float level);
        void partial(String text);
        void working();
        void result(String primary,String alternate);
        void error(String message);
    }
    private static final int RATE=16000, HOP=320;
    private static final ExecutorService DECODE=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private final Context app;
    private final File root;
    private final int mode;
    private final Listener target;
    private final short[] pcm=new short[10*RATE];
    private final CountDownLatch stopped=new CountDownLatch(1);
    private volatile boolean cancelled, stopMic, failed;
    private volatile int written;
    private boolean submitted;

    TinyVoice(Context context,int mode,Listener target){
        app=context.getApplicationContext();
        root=SpeechStore.root(app);
        this.mode=mode;
        this.target=target;
    }
    void start(){
        if(submitted)throw new IllegalStateException("Turn already started");
        submitted=true;
        DECODE.execute(this::run);
    }
    void close(){cancelled=true;stopMic=true;}
    private boolean permitted(){
        return app.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED &&
                HableService.unlocked(app) && !JoyrideAccess.sharing(app);
    }
    private void post(Runnable update){MAIN.post(()->{if(!cancelled)update.run();});}
    private void capture(){
        try(RandomAccessFile f=new RandomAccessFile(new File(app.getNoBackupFilesDir(),"hable-input.lock"),"rw");
            var lease=f.getChannel().tryLock()){
            if(stopMic)return;
            if(lease==null || !permitted())throw new IOException();
            int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new IOException();
            AudioRecord recorder=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,RATE,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,16000));
            try {
                if(recorder.getState()!=AudioRecord.STATE_INITIALIZED || recorder.getSampleRate()!=RATE ||
                        recorder.getChannelCount()!=1 || recorder.getAudioFormat()!=AudioFormat.ENCODING_PCM_16BIT)
                    throw new IOException();
                recorder.startRecording();
                if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
                post(target::ready);
                int route=-1;
                long last=SystemClock.elapsedRealtime();
                float envelope=0;
                for(int frame=0; !stopMic; frame++){
                    int offset=written;
                    if(offset>pcm.length-HOP)throw new IOException();
                    if(frame%8==0){
                        if(!permitted())throw new IOException();
                        AudioDeviceInfo device=recorder.getRoutedDevice();
                        if(device!=null){
                            if(route!=-1 && route!=device.getId())throw new IOException();
                            route=device.getId();
                        }
                    }
                    int n=0;
                    while(n<HOP && !stopMic){
                        int got=recorder.read(pcm,offset+n,HOP-n,AudioRecord.READ_NON_BLOCKING);
                        if(got<0 || SystemClock.elapsedRealtime()-last>480)throw new IOException();
                        if(got==0)SystemClock.sleep(4);
                        n+=got;
                    }
                    if(stopMic)break;
                    last=SystemClock.elapsedRealtime();
                    written=offset+n;
                    if(frame%2==0){
                        long sum=0;
                        for(int i=offset;i<offset+n;i++)sum+=(long)pcm[i]*pcm[i];
                        float raw=Math.min(1f,(float)Math.sqrt((double)sum/n)/3700f);
                        envelope+=(raw-envelope)*(raw>envelope?.7f:.21f);
                        float level=envelope;
                        post(()->{if(!stopMic)target.level(level);});
                    }
                }
            } finally {recorder.release();}
        }catch(IOException|RuntimeException error){failed=true;}
        finally{stopped.countDown();}
    }
    private static final class Incomplete extends IOException {}
    private String decode(int lang,boolean live,int limit,long deadline) throws Exception {
        if(cancelled || SpeechStore.busy())throw new InterruptedIOException();
        long[] handle={0};
        SpeechStore.locked(root,()->{
            int slot=SpeechPacks.current(root,lang);
            if(slot<0)throw new IOException();
            handle[0]=SpeechPacks.load(SpeechPacks.slot(root,lang,slot),lang);
        });
        long model=handle[0];
        try {
            if(cancelled)throw new InterruptedIOException();
            long s=TinyAsrNative.session(model,SpeechPacks.code(lang),4,true);
            if(s==0)throw new IOException();
            try {
                int chunk=Math.max(HOP,Math.min(1600,TinyAsrNative.chunkMs(model)*16));
                short[] block=new short[live?chunk:RATE];
                TinyWords words=new TinyWords();
                int cursor=0;
                String previous="";
                int settled=-1;
                if(live){
                    WakeRecorder.AUDIO.execute(this::capture);
                }
                try {
                    for(;;) {
                        if(cancelled || failed || SystemClock.elapsedRealtime()>=deadline)throw new InterruptedIOException();
                        int available=live?written:limit;
                        if(!live && cursor>=limit)break;
                        if(live && available-cursor>RATE*2)throw new Incomplete();
                        if(live && available-cursor<block.length){SystemClock.sleep(8);continue;}
                        int n=Math.min(block.length,available-cursor);
                        System.arraycopy(pcm,cursor,block,0,n);
                        words.accept(TinyAsrNative.push(s,block,n));
                        cursor+=n;
                        if(!live)continue;
                        String text=words.display();
                        if(!previous.equals(text)){
                            previous=text;
                            post(()->target.partial(text));
                        }
                        // The recognizer reconsiders pauses before freezing words. Never act
                        // on a partial, an isolated EOU, or the capture duration limit.
                        if(words.settled()){
                            if(settled<0)settled=cursor;
                            if(cursor-settled>=RATE/5 && written-cursor<block.length)break;
                        }else settled=-1;
                    }
                    if(live){
                        stopMic=true;
                        if(!stopped.await(1,TimeUnit.SECONDS)||failed)throw new IOException();
                        post(target::working);
                        int tail=written-cursor;
                        if(tail>block.length)throw new Incomplete();
                        if(tail>0) {
                            System.arraycopy(pcm,cursor,block,0,tail);
                            words.accept(TinyAsrNative.push(s,block,tail));
                        }
                    }
                    if(cancelled || failed || SystemClock.elapsedRealtime()>=deadline)throw new InterruptedIOException();
                    words.accept(TinyAsrNative.finish(s));
                    try{return live?words.finish():words.finishAlternate();}catch(IllegalStateException incomplete){throw new Incomplete();}
                } finally {Arrays.fill(block,(short)0);}
            } finally {TinyAsrNative.freeSession(s);}
        } finally {TinyAsrNative.freeModel(model);}
    }
    private void run(){
        long deadline=SystemClock.elapsedRealtime()+13500;
        try {
            if(cancelled)return;
            if(!TinyAsrNative.available() || !SpeechPacks.ready(root,mode)){
                post(()->target.error("Check the offline pack in Hable settings or type a command."));return;
            }
            int first=mode==SpeechPacks.HI?SpeechPacks.HI:SpeechPacks.EN;
            String text=decode(first,true,0,deadline);
            String alternate=mode==SpeechPacks.BOTH ?
                    decode(SpeechPacks.HI,false,written,Math.min(deadline,SystemClock.elapsedRealtime()+2800)):null;
            if(cancelled || failed || !permitted() || SystemClock.elapsedRealtime()>=deadline)
                throw new InterruptedIOException();
            post(()->target.result(text,alternate));
        }catch(Incomplete|InterruptedIOException|JSONException e){
            post(()->target.error("I couldn’t confirm that. Speak again or type."));
        }catch(Exception|LinkageError e){
            post(()->target.error(failed?"Check microphone access or try again.":"Offline speech unavailable. Check your packs."));
        }finally{
            stopMic=true;
            // A queued clear always runs after the last recorder read.
            WakeRecorder.AUDIO.execute(()->Arrays.fill(pcm,(short)0));
        }
    }
}
