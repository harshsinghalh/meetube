package com.newtube.mobile.meesave;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.newtube.mobile.Profiles;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import okhttp3.HttpUrl;

import static com.newtube.mobile.meesave.CobaltProtocol.Problem;
import static com.newtube.mobile.meesave.SaveStore.Row;

/**
 * The process has one profile and one queue. Only the serial executor owns its
 * state. Transfers, blocking file copies and health probes never run on that
 * executor or on the UI thread. No activity context is retained.
 */
public final class MeeSave {
    public enum State {
        QUEUED, VALIDATING, RESOLVING, AWAITING_SELECTION, DOWNLOADING, PAUSED,
        PROCESSING, VERIFYING, COMPLETED, FAILED, CANCELLED
    }

    public static final class Job {
        public final String id, platform, name, mime, error;
        public final Uri uri;
        public final long created, bytes, total;
        public final State state;
        public final List<String> choices;

        private Job(Row row) {
            id = row.id;
            platform = row.platform;
            name = row.name;
            mime = row.mime;
            error = row.error;
            created = row.created;
            state = row.state;
            uri = state == State.COMPLETED ? row.uri : null;
            bytes = row.bytes;
            total = row.total;
            choices = row.choices;
        }
    }

    public interface Listener { void changed(List<Job> jobs); }
    interface ProviderFactory { DownloadProvider open(HttpUrl endpoint, String authorization); }
    interface Foreground {
        void progress(String id, State stage, long bytes, long total);
        void finish(int startId);
    }
    private interface Command { void run() throws Exception; }
    private static MeeSave instance;

    public static boolean available(Context context) {
        return Build.VERSION.SDK_INT >= 29 && !Profiles.hidesBackgroundWork();
    }

    public static synchronized MeeSave instance(Context context) {
        if (instance == null) instance = new MeeSave(context.getApplicationContext(),CobaltProvider::new);
        return instance;
    }

    public static String platform(String url) {
        try { return CobaltServices.lookup(CobaltProtocol.source(url).host()); }
        catch (Problem rejected) { return null; }
    }

    private static File directory(Context context, String scope) {
        return new File(context.getNoBackupFilesDir(),scope+"meesave");
    }

    /** Called at profile removal, before the engine is initialized. Published
     * shared media remains user-owned, as for downloads saved to Files. */
    public static void eraseProfile(Context context, String scope) {
        if (scope == null || !scope.matches("p[0-9]+~")) return;
        File folder = directory(context,scope);
        File[] children = folder.listFiles();
        if (children != null) for (File file : children) file.delete();
        if (folder.exists()) folder.delete();
        new InstanceKey(scope).clear();
    }

    // Release all worker threads after the last user operation. No polling or wake locks.
    private static ExecutorService executor() {
        return new ThreadPoolExecutor(0,1,30,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    }

    private final ProviderFactory providers;
    private final Context context;
    private final String scope;
    private final SaveStore store;
    private final InstanceKey key;
    private final MediaFiles media;
    private final ExecutorService serial = executor();
    private final ExecutorService transfers = executor();
    private final ExecutorService probes = executor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Listener> listeners = new HashSet<>();
    private volatile String endpoint = "";
    private volatile boolean hasKey;
    private boolean ready;
    private Run active;
    private DownloadProvider probe;
    private Foreground service;
    private int startId;
    private static final String STORAGE = "Could not open the queue. Check storage and restart MeeTube.";
    private static final String PAUSED = "Interrupted. Resume to check the link again.";
    private static final String START = "Open MeeSave and resume the download.";
    private static final String UNAVAILABLE = "Open an unlocked, unrestricted profile to use MeeSave.";

    MeeSave(Context context, ProviderFactory providers) {
        this.providers = providers;
        this.context = context;
        scope = Profiles.file("");
        store = new SaveStore(directory(context,scope));
        key = new InstanceKey(scope);
        media = new MediaFiles(context);
        serial.execute(this::restore);
    }

    public String endpoint() { return endpoint; }
    public boolean hasKey() { return hasKey; }

    /** Register and unregister on the main thread, e.g. onStart/onStop. */
    public void observe(Listener listener) {
        listeners.add(listener);
        serial.execute(this::notifyJobs);
    }

    public void remove(Listener listener) { listeners.remove(listener); }

    private boolean current() {
        return scope.equals(Profiles.file("")) && available(context);
    }

    private void notifyJobs() {
        List<Job> snapshot = new ArrayList<>();
        if (current()) {
            for (Row row : store.all()) snapshot.add(new Job(row));
            Collections.reverse(snapshot);
        }
        main.post(() -> {
            if (current()) for (Listener listener : new ArrayList<>(listeners))
                listener.changed(Collections.unmodifiableList(snapshot));
        });
    }

    private void restore() {
        if (!current()) return;
        try {
            store.load();
            endpoint = store.endpoint;
            hasKey = !store.wrapped.isEmpty();
            List<Row> changed = new ArrayList<>();
            for (Row saved : store.all()) {
                Row row = saved.copy();
                if (row.running()) {
                    row.state = State.PAUSED;
                    row.error = PAUSED;
                    changed.add(row);
                }
                if (row.uri != null && row.state != State.COMPLETED) {
                    try { recoverPending(row); }
                    catch (Exception unavailable) { row.error = "Check media storage before resuming."; }
                    if (!changed.contains(row)) changed.add(row);
                }
                SaveTransfer.clean(store.directory,row.id,row.state == State.PAUSED || row.state == State.FAILED);
            }
            if (!changed.isEmpty()) store.change(null,changed);
            ready = true;
        } catch (Exception unavailable) {
            // Never replace a damaged, newer, or temporarily inaccessible journal.
            ready = false;
        }
    }

    private void recoverPending(Row row) throws IOException {
        if (row.uri == null || row.state == State.COMPLETED) return;
        if (media.status(row.uri) == MediaFiles.Status.PUBLISHED) row.terminal(State.COMPLETED);
        else {
            media.remove(row.uri,false);
            row.uri = null;
        }
    }

    static String message(Exception failure) {
        if (failure instanceof Problem) return failure.getMessage();
        if (failure instanceof SocketTimeoutException) return "Timed out. Check your connection and retry.";
        if (failure instanceof javax.net.ssl.SSLException) return "A secure HTTPS connection could not be established.";
        if (failure instanceof org.json.JSONException) return "Unexpected instance response or invalid options.";
        return "Could not complete this request. Check the instance, network and free space.";
    }

    private void reply(Consumer<String> callback, String value) {
        if (callback != null) main.post(() -> callback.accept(value));
    }

    private void checkQueue() throws Problem {
        if (!current() || Profiles.needsUnlock(context)) throw new Problem(UNAVAILABLE);
        if (!ready) throw new Problem(STORAGE);
    }

    private void submit(Consumer<String> callback, Command work) {
        serial.execute(() -> {
            String error = null;
            try {
                checkQueue();
                work.run();
            } catch (Exception denied) { error = message(denied); }
            notifyJobs();
            reply(callback,error);
            drain();
        });
    }

    public void configure(String url, String credential, Consumer<String> callback) {
        configure(url, credential, false, callback);
    }

    void configure(String url, String credential, boolean retain, Consumer<String> callback) {
        submit(callback,() -> {
            String trimmed = url == null ? "" : url.trim();
            String address = trimmed.isEmpty() ? "" : CobaltProtocol.endpoint(trimmed).toString();
            for (Row row : store.all()) if (row.running())
                throw new Problem("Pause active downloads before changing the instance.");
            String sealed;
            String value = credential == null ? "" : credential.trim();
            try {
                // Never move a stored credential to a different instance.
                if (address.isEmpty()) sealed = "";
                else if (retain && value.isEmpty() && address.equals(store.endpoint)) sealed = store.wrapped;
                else sealed = key.seal(address, value);
            }
            catch (Problem input) { throw input; }
            catch (Exception e) { throw new Problem("Cannot store this key securely. Unlock your phone and retry."); }
            if (probe != null) probe.cancel();
            probe = null;
            store.configure(address,sealed);
            endpoint = address;
            hasKey = !sealed.isEmpty();
            if (!hasKey) key.clear();
        });
    }

    private HttpUrl configured() throws Problem {
        if (store.endpoint.isEmpty()) throw new Problem("Add an approved HTTPS instance first.");
        return CobaltProtocol.endpoint(store.endpoint);
    }

    public void health(Consumer<String> callback) {
        serial.execute(() -> {
            try {
                checkQueue();
                if (probe != null) throw new Problem("Already checking the instance.");
                DownloadProvider provider = providers.open(configured(),"");
                probe = provider;
                probes.execute(() -> {
                    String notice;
                    try {
                        CobaltProtocol.Health health = provider.capabilities();
                        int count = health.services.size();
                        notice = count > 0 ? "Online · Cobalt "+health.version+" · "+count+" services. Access is checked on Save."
                                : "This instance reports no enabled services.";
                    } catch (Exception failure) { notice = message(failure); }
                    String result = notice;
                    serial.execute(() -> {
                        if (probe != provider) reply(callback,"Instance changed. Check again.");
                        else {
                            probe = null;
                            reply(callback,result);
                        }
                    });
                });
            } catch (Exception failure) { reply(callback,message(failure)); }
        });
    }

    public void enqueue(String url, JSONObject options, String filename, Consumer<String> callback) {
        String captured = options == null ? "{}" : options.toString();
        String approved = endpoint;
        submit(callback,() -> {
            HttpUrl source = CobaltProtocol.source(url);
            CobaltProtocol.request(source,new JSONObject(captured));
            Row row = new Row();
            row.endpoint = configured().toString();
            if (!row.endpoint.equals(approved)) throw new Problem("Instance changed. Review the destination and retry.");
            row.source = source.toString();
            row.options = captured;
            row.platform = CobaltServices.lookup(source.host());
            row.custom = MediaVerifier.stem(filename);
            row.name = row.custom.isEmpty() ? row.platform : row.custom;
            for (Row prior : store.all())
                if (prior.sameRequest(row)) throw new Problem("Already in the queue. Open your downloads.");
            store.update(row);
            start();
        });
    }

    private Row get(String id) throws Exception {
        Row current = store.get(id);
        if (current == null) throw new Problem("This item was removed.");
        Row row = current.copy();
        if (!row.running() && row.state != State.COMPLETED && row.uri != null) {
            recoverPending(row);
            store.update(row);
        }
        return row;
    }

    private void checkInstance(Row row) throws Problem {
        if (!row.endpoint.equals(configured().toString()))
            throw new Problem("Restore the instance used for this item or cancel and import the link again.");
    }

    public void select(String id, int[] indexes, Consumer<String> callback) {
        int[] requested = indexes == null ? new int[0] : indexes.clone();
        submit(callback,() -> {
            Row row = get(id);
            checkInstance(row);
            store.change(null,selection(row,requested));
            start();
        });
    }

    static List<Row> selection(Row row, int[] requested) throws Problem {
        if (row.state != State.AWAITING_SELECTION || requested.length == 0)
            throw new Problem("Choose at least one available item.");
        Set<Integer> seen = new HashSet<>();
        List<Row> batch = new ArrayList<>();
        for (int index : requested) {
            if (index < 0 || index >= row.choices.size() || !seen.add(index))
                throw new Problem("Invalid selection. Choose again.");
            batch.add(row.chosen(index,batch.isEmpty()));
        }
        return batch;
    }

    public void resume(String id, Consumer<String> callback) {
        submit(callback,() -> {
            Row row = get(id);
            if (row.state != State.FAILED && row.state != State.PAUSED)
                throw new Problem("Only interrupted items can resume.");
            checkInstance(row);
            row.state = State.QUEUED;
            row.error = "";
            store.update(row);
            start();
        });
    }

    public void pause(String id, Consumer<String> callback) { stop(id,true,callback); }
    public void cancel(String id, Consumer<String> callback) { stop(id,false,callback); }

    private void stop(String id, boolean pause, Consumer<String> callback) {
        submit(callback,() -> {
            Row row = get(id);
            if (pause && !row.running() || row.state == State.COMPLETED || row.state == State.CANCELLED)
                throw new Problem("This download is no longer active.");
            boolean inFlight = active != null && active.id.equals(id);
            if (inFlight) active.transfer.cancel();
            if (row.uri != null) recoverPending(row);
            if (row.state != State.COMPLETED) {
                if (pause) {
                    row.state = State.PAUSED;
                    row.error = "";
                } else row.terminal(State.CANCELLED);
            }
            store.update(row);
            if (!inFlight) SaveTransfer.clean(store.directory,row.id,pause);
        });
    }

    public void forget(String id, Consumer<String> callback) { remove(id,false,callback); }
    public void delete(String id, Consumer<String> callback) { remove(id,true,callback); }

    private void remove(String id, boolean deleteMedia, Consumer<String> callback) {
        submit(callback,() -> {
            Row row = get(id);
            if (row.running()) throw new Problem("Cancel the transfer before removing it.");
            if (deleteMedia && row.state == State.COMPLETED) media.remove(row.uri,true);
            SaveTransfer.clean(store.directory,row.id,false);
            store.change(id,Collections.emptyList());
        });
    }

    /** Called only by explicit user gestures, after queue admission has committed. */
    private void start() throws Problem {
        if (service != null) return;
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                if (context.startForegroundService(new Intent(context,MeeSaveService.class)) != null) return;
            } catch (RuntimeException denied) { /* foreground launch no longer permitted */ }
        }
        interrupt(START);
        throw new Problem(START);
    }

    void attach(Foreground owner, int token, String cancelId) {
        serial.execute(() -> {
            service = owner;
            startId = token;
            if (cancelId != null) cancel(cancelId,null);
            else drain();
        });
    }

    void detached(Foreground owner, boolean denied) {
        serial.execute(() -> {
            if (service == owner || denied && service == null) {
                service = null;
                interrupt(denied ? START : PAUSED);
            }
        });
    }

    private void interrupt(String reason) {
        if (active != null) active.transfer.cancel();
        if (!ready) return;
        List<Row> interrupted = new ArrayList<>();
        for (Row prior : store.all()) {
            if (!prior.running()) continue;
            Row row = prior.copy();
            row.state = State.PAUSED;
            row.error = reason;
            interrupted.add(row);
        }
        try { if (!interrupted.isEmpty()) store.change(null,interrupted); }
        catch (Exception storage) { ready = false; }
        notifyJobs();
    }

    /** Exactly one transfer can own staging files and the notification. Foreground
     * work is bounded by pending user requests, never by failed or paused rows. */
    private void drain() {
        if (active != null || service == null) return;
        if (!current() || !ready || Profiles.needsUnlock(context)) interrupt(UNAVAILABLE);
        else for (Row saved : store.all()) {
            if (saved.state != State.QUEUED) continue;
            Row row = saved.copy();
            try {
                checkInstance(row);
                String authorization;
                try { authorization = key.open(row.endpoint,store.wrapped); }
                catch (Exception failure) { throw new Problem("Re-enter the instance key and retry."); }
                DownloadProvider provider = providers.open(configured(),authorization);
                row.state = State.VALIDATING;
                store.update(row);
                Run next = new Run(row,provider);
                active = next;
                next.notifyProgress();
                transfers.execute(next);
                return;
            } catch (Exception failure) {
                row.state = State.FAILED;
                row.error = message(failure);
                try { store.update(row); }
                catch (Exception storage) { ready = false; break; }
                notifyJobs();
            }
        }
        Foreground owner = service;
        service = null;
        owner.finish(startId);
    }

    private final class Run implements Runnable, SaveTransfer.Stages {
        final String id;
        final SaveTransfer transfer;

        Run(Row row, DownloadProvider provider) {
            id = row.id;
            transfer = new SaveTransfer(row,provider,store.directory,this);
        }

        @Override public void run() {
            Exception failure = null;
            try { transfer.run(); }
            catch (Exception error) { failure = error; }
            Exception result = failure;
            serial.execute(() -> finished(result));
        }

        private void finished(Exception failure) {
            Row saved = store.get(id);
            if (ready && saved != null && saved.running() && saved.state != State.QUEUED) {
                Row row = saved.copy();
                row.error = failure == null ? PAUSED : message(failure);
                row.state = failure == null ? State.PAUSED : State.FAILED;
                try { recoverPending(row); }
                catch (Exception unavailable) { row.error = "Check media storage before resuming."; }
                try { store.update(row); }
                catch (Exception storage) { ready = false; }
            }
            Row current = store.get(id);
            if (ready && current != null && current.state == State.PAUSED && current.uri != null) {
                // A service timeout can race a copy into a pending MediaStore row.
                // Close the worker handle first, then retire its uncommitted row.
                Row paused = current.copy();
                try {
                    recoverPending(paused);
                    store.update(paused);
                    current = paused;
                } catch (Exception ignored) { /* recovery retries on resume or restart */ }
            }
            SaveTransfer.clean(store.directory,id,current != null && (current.state == State.PAUSED
                    || current.state == State.FAILED || current.state == State.QUEUED));
            active = null;
            notifyJobs();
            drain();
        }

        private Row live() throws IOException {
            transfer.check();
            Row row = store.get(id);
            if (!ready || this != active || row == null || !row.running() || !current() || service == null)
                throw new InterruptedIOException();
            return row;
        }

        private <T> T commit(Callable<T> transition) throws Exception {
            try {
                return serial.submit(() -> {
                    live();
                    T result = transition.call();
                    notifyProgress();
                    return result;
                }).get();
            } catch (ExecutionException e) {
                if (e.getCause() instanceof Exception cause) throw cause;
                throw new IOException();
            }
        }

        private void notifyProgress() {
            notifyJobs();
            Row row = store.get(id);
            if (service != null && row != null && row.running())
                service.progress(id,row.state,row.bytes,row.total);
        }

        @Override public void phase(State state) throws Exception {
            commit(() -> {
                Row row = store.get(id).copy();
                row.state = state;
                if (state == State.DOWNLOADING || state == State.RESOLVING) {
                    row.bytes = 0;
                    row.total = -1;
                }
                store.update(row);
                return null;
            });
        }

        @Override public void progress(long bytes, long total) {
            serial.execute(() -> {
                try {
                    Row row = live();
                    if (row.state != State.DOWNLOADING) return;
                    row.bytes = bytes;
                    row.total = total;
                    notifyProgress();
                } catch (IOException ignored) { /* already stopped */ }
            });
        }

        @Override public void selection(List<String> choices) throws Exception {
            commit(() -> {
                Row row = store.get(id).copy();
                row.choices = choices;
                row.state = State.AWAITING_SELECTION;
                store.update(row);
                return null;
            });
        }

        @Override public void verified(File file, String name, String mime) throws Exception {
            Uri pending = commit(() -> {
                Row row = store.get(id).copy();
                row.name = name;
                row.mime = mime;
                row.bytes = row.total = file.length();
                row.uri = media.create(name,mime);
                try { store.update(row); }
                catch (Exception failure) {
                    media.remove(row.uri,false);
                    throw failure;
                }
                return row.uri;
            });
            media.copy(file,pending,transfer);
            commit(() -> {
                Row row = store.get(id).copy();
                media.publish(pending);
                row.terminal(State.COMPLETED);
                store.update(row);
                return null;
            });
        }
    }
}
