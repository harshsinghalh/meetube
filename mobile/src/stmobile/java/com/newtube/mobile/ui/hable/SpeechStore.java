package com.newtube.mobile.ui.hable;

import android.content.Context;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Files are private to this install and shared with My OTT. Never post URLs or provider errors to UI. */
final class SpeechStore {
    enum Action { INSTALL, RESTORE, REMOVE }
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static volatile Job job;
    static volatile String status="";
    private static final class Job {
        final int lang;
        final Action action;
        volatile boolean cancelled;
        Job(int lang,Action action){this.lang=lang;this.action=action;}
        void check() throws InterruptedIOException {if(cancelled)throw new InterruptedIOException("Cancelled");}
    }
    static boolean busy(){return job!=null;}
    static int current(){Job active=job;return active==null?0:active.lang;}
    static boolean downloading(){Job active=job;return active!=null&&active.action==Action.INSTALL;}
    static void cancel(){Job active=job;if(active!=null)active.cancelled=true;}

    static File root(Context context){return new File(context.getNoBackupFilesDir(),"tinyasr-v10");}
    static void start(Context context,int lang,Action action){
        if(job!=null)return;
        File root=root(context);
        Job task=new Job(lang,action);
        job=task;
        status="Preparing…";
        IO.execute(()->{
            try {
                locked(root,()->{
                    task.check();
                    int active=SpeechPacks.current(root,lang);
                    int next=active==0?1:0;
                    File folder=SpeechPacks.slot(root,lang,next);
                    if(action==Action.REMOVE){
                        SpeechPacks.select(root,lang,-1);
                        for(int n=0;n<=1;n++)SpeechPacks.erase(SpeechPacks.slot(root,lang,n),lang);
                        status="Removed from this device";
                        return;
                    }
                    if(action==Action.INSTALL) {
                        SpeechPacks.Asset model=SpeechPacks.asset(lang);
                        int total=model.compressed+SpeechPacks.VAD.compressed;
                        if(root.getUsableSpace()<model.size+total+SpeechPacks.VAD.size+4_194_304)
                            throw new IOException("Low storage");
                        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Storage unavailable");
                        int[] done={0};
                        SpeechPacks.Progress progress=n->{
                            task.check();
                            if(n>0)status="Downloading · "+(int)(100L*(done[0]+=n)/total)+"%";
                        };
                        model.fetch(folder,progress);
                        SpeechPacks.VAD.fetch(folder,progress);
                    }
                    task.check();status="Verifying offline speech…";
                    SpeechPacks.smokeTest(folder,lang);
                    task.check();
                    SpeechPacks.select(root,lang,next);
                    status=action==Action.INSTALL?"Verified · ready offline":"Previous copy restored";
                });
            } catch(IOException|RuntimeException|LinkageError error) {
                if(task.cancelled)status="Cancelled";
                else if("Low storage".equals(error.getMessage()))status="Free 85 MB and try again";
                else if(action==Action.REMOVE)status="Could not remove all files. Retry.";
                else status="Couldn’t verify this pack. Check storage and connection, then retry.";
            } finally {job=null;}
        });
    }
    interface Work {void run() throws IOException;}
    static synchronized void locked(File root,Work work) throws IOException {
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Storage unavailable");
        try(RandomAccessFile f=new RandomAccessFile(new File(root,"models.lock"),"rw");
            var lock=f.getChannel().tryLock()){
            if(lock==null)throw new IOException("Model update in progress");
            work.run();
        }
    }
}
