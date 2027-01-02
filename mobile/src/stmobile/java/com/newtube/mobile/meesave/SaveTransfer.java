package com.newtube.mobile.meesave;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;

import static com.newtube.mobile.meesave.CobaltProtocol.*;
import static com.newtube.mobile.meesave.MeeSave.State;

/** One foreground transfer. The provider owns network cancellation, the coordinator
 * owns the journal. Capability URLs never leave this operation. */
final class SaveTransfer implements DownloadProvider.Progress {
    interface Stages {
        void phase(State state) throws Exception;
        void selection(List<String> choices) throws Exception;
        void progress(long bytes, long total);
        void verified(File file, String name, String mime) throws Exception;
    }

    private final SaveStore.Row job;
    private final DownloadProvider provider;
    private final File first, second, output;
    private final Stages stages;
    private volatile boolean stopped;
    private long nextTick;

    SaveTransfer(SaveStore.Row row, DownloadProvider provider, File directory, Stages stages) {
        job = row;
        this.provider = provider;
        first = new File(directory,row.id+".part");
        second = new File(directory,row.id+".aux");
        output = new File(directory,row.id+".mp4");
        this.stages = stages;
    }

    void cancel() {
        stopped = true;
        provider.cancel();
    }

    @Override public void check() throws IOException {
        if (stopped || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }

    @Override public void bytes(long count, long total) throws IOException {
        check();
        long now = System.nanoTime();
        if (nextTick == 0 || now - nextTick >= 0) {
            nextTick = now + TimeUnit.MILLISECONDS.toNanos(450);
            stages.progress(count,total);
        }
    }

    void run() throws Exception {
        check();
        HttpUrl source = source(job.source);
        if (!job.platform.equals(CobaltServices.lookup(source.host()))) throw new Problem("Import this link again.");
        JSONObject request = request(source,new JSONObject(job.options));
        check();
        if (!provider.capabilities().services.contains(job.platform))
            throw new Problem("This service is unavailable on your instance.");
        boolean renewed = false;
        while (true) {
            check();
            stages.phase(State.RESOLVING);
            Plan plan = provider.resolve(request);
            check();
            if (plan.processing != null && !"preferred".equals(request.optString("localProcessing")))
                throw new Problem("This instance requires local processing. Enable it or choose another instance.");
            if (job.selection >= 0 && (!plan.picker || !job.choices.equals(plan.labels())))
                throw new Problem("The selection changed. Cancel and import the link again.");
            if (plan.picker && job.selection == -1) {
                stages.selection(plan.labels());
                return;
            }
            try {
                if ("server".equals(plan.processing)) throw new LocalMux.Unsupported();
                transfer(request,plan);
                return;
            } catch (CobaltProvider.Expired expired) {
                if (renewed) throw new Problem("The media link expired. Retry to request a fresh link.");
                renewed = true;
            } catch (LocalMux.Unsupported unsupported) {
                check();
                if (!"preferred".equals(request.getString("localProcessing")))
                    throw new Problem("The instance requires unsupported local processing.");
                // The same selected instance can process incompatible tracks.
                clean(first.getParentFile(),job.id,false);
                request.put("localProcessing","disabled");
            }
        }
    }

    private void transfer(JSONObject request, Plan plan) throws Exception {
        Item item = plan.media.get(Math.max(0,job.selection));
        stages.phase(State.DOWNLOADING);
        nextTick = 0;
        provider.fetch(item.url,first,this);
        File payload = first;
        check();
        if (plan.processing != null) {
            boolean merge = "merge".equals(plan.processing);
            if (merge) {
                nextTick = 0;
                provider.fetch(plan.media.get(1).url,second,this);
            }
            check();
            stages.phase(State.PROCESSING);
            LocalMux.process(plan.processing,first,merge ? second : null,output,this);
            payload = output;
        }
        check();
        stages.phase(State.VERIFYING);
        MediaVerifier.Format format = MediaVerifier.verify(payload,request.optString("downloadMode","auto"),item.type);
        check();
        String name = MediaVerifier.filename(job.custom,item.filename,job.platform,job.selection,format);
        CobaltProvider.space(payload,payload.length());
        stages.verified(payload,name,format.mime);
    }

    static void clean(File directory, String id, boolean resumable) {
        for (String suffix : new String[]{".part",".aux",".mp4"}) {
            File data = new File(directory,id+suffix);
            File marker = new File(data.getPath()+".etag");
            if (resumable && data.length()>0 && marker.isFile() && suffix.equals(".part")) continue;
            if (data.exists()) data.delete();
            if (marker.exists()) marker.delete();
        }
    }
}
