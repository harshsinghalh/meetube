package com.newtube.mobile.ui.aurora;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import static com.newtube.mobile.ui.aurora.ArtworkOptions.*;

/** Private, disposable copies. A document URI and its grant never go into prefs, a log, or a player. */
final class ArtworkStore {
    static final long MB = 1024L * 1024;
    static final long MAX_CLIP = 32 * MB;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(task ->
            new Thread(() -> {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                task.run();
            }, "Aurora artwork"));
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final Context app;
    private final String folderName = com.newtube.mobile.Profiles.file("mee-motion-v1");
    private final SharedPreferences prefs;

    ArtworkStore(Context context, SharedPreferences prefs) {
        app = context.getApplicationContext();
        this.prefs = prefs;
    }

    private File folder() { return new File(app.getCacheDir(), folderName); }
    private File clip(String key) { return new File(folder(), key + ".mp4"); }

    Future<?> find(String digest, Consumer<Uri> ready) {
        return IO.submit(() -> {
            if (Thread.currentThread().isInterrupted()) return;
            File file = resolve(digest);
            if (!Thread.currentThread().isInterrupted()) MAIN.post(() -> ready.accept(file == null ? null : Uri.fromFile(file)));
        });
    }

    private File resolve(String digest) {
        if (digest == null || !digest.matches("[A-Za-z0-9_-]{43}")) return null;
        File file = clip(digest);
        if (file.isFile() && file.length() <= MAX_CLIP) {
            try (FileInputStream stream = new FileInputStream(file)) {
                if (digest.equals(copy(stream, null, null))) {
                    file.setLastModified(System.currentTimeMillis());
                    return file;
                }
            } catch (IOException failure) {
                if (Thread.currentThread().isInterrupted()) return null;
            }
            file.delete();
        }
        if (!Thread.currentThread().isInterrupted()) prune();
        return null;
    }

    /** Serialized with mutations, so a read cannot see a half-written file or stale digest. */
    void add(String trackKey, Uri uri, CancellationSignal cancel, Consumer<String> result) {
        IO.execute(() -> {
            String message;
            File temp = null;
            try {
                cancel.throwIfCanceled();
                if (trackKey == null || uri == null || !"content".equals(uri.getScheme())) throw new IOException();
                File dir = folder();
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
                if (dir.getUsableSpace() < MAX_CLIP + 8 * MB) throw new IOException();
                temp = File.createTempFile("import", ".part", dir);
                String digest;
                try (var asset = app.getContentResolver().openAssetFileDescriptor(uri, "r", cancel)) {
                    if (asset == null || asset.getLength() > MAX_CLIP) throw new IOException();
                    try (InputStream input = asset.createInputStream(); FileOutputStream out = new FileOutputStream(temp)) {
                        digest = copy(input, out, cancel);
                    }
                }
                validate(temp);
                cancel.throwIfCanceled();
                File dest = clip(digest);
                if (!temp.renameTo(dest)) throw new IOException();
                dest.setLastModified(System.currentTimeMillis());
                prefs.edit().putString(MOVIE + trackKey, digest).apply();
                prune();
                message = "Loop saved on this device.";
            } catch (IOException | RuntimeException failure) {
                message = "Couldn’t save this clip. Check storage and choose an MP4 up to 32 MB, 30 seconds and 1080p.";
            } finally {
                if (temp != null) temp.delete();
            }
            String confirmation = message;
            MAIN.post(() -> { if (!cancel.isCanceled()) result.accept(confirmation); });
        });
    }

    static String copy(InputStream input, FileOutputStream out, CancellationSignal signal) throws IOException {
        MessageDigest digest = sha();
        byte[] buffer = new byte[64 * 1024];
        long total = 0;
        for (int n; (n = input.read(buffer)) >= 0;) {
            if (signal != null) signal.throwIfCanceled();
            total += n;
            if (Thread.currentThread().isInterrupted() || n == 0 || total > MAX_CLIP) throw new IOException();
            digest.update(buffer, 0, n);
            if (out != null) out.write(buffer, 0, n);
        }
        if (total < 32) throw new IOException();
        return key(digest.digest());
    }

    private static void validate(File file) throws IOException {
        // Require an ISO BMFF signature before passing any bytes to Android's metadata extractor.
        try (java.io.DataInputStream stream = new java.io.DataInputStream(new FileInputStream(file))) {
            int size = stream.readInt();
            if (size < 12 || size > file.length() || stream.readInt() != 0x66747970) throw new IOException();
        }
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(file.getAbsolutePath());
            int w = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int ms = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if (!"video/mp4".equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
                    || w < 1 || h < 1 || Math.max(w, h) > 1920 || Math.min(w, h) > 1080
                    || ms < 500 || ms > 30_000) throw new IOException();
        } finally { reader.release(); }
    }

    void maintain(boolean clear, Consumer<Long> complete) {
        IO.execute(() -> {
            if (clear) {
                SharedPreferences.Editor editor = prefs.edit();
                for (String key : prefs.getAll().keySet()) if (key.startsWith(MOVIE)) editor.remove(key);
                editor.apply();
            }
            long bytes = prune();
            MAIN.post(() -> complete.accept(bytes));
        });
    }

    /** Retain shared assets while any track still refers to them. Drop invalid mappings on eviction. */
    long prune() {
        File[] files = folder().listFiles();
        if (files == null) files = new File[0];
        Map<String, ?> current = prefs.getAll();
        java.util.HashSet<Object> used = new java.util.HashSet<>();
        for (var entry : current.entrySet()) if (entry.getKey().startsWith(MOVIE)) used.add(entry.getValue());
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        long remaining = Math.max(32, Math.min(512, prefs.getInt(CACHE, 128))) * MB;
        long bytes = 0;
        java.util.HashSet<String> live = new java.util.HashSet<>();
        for (File file : files) {
            String name = file.getName();
            String key = name.endsWith(".mp4") ? name.substring(0, name.length() - 4) : "";
            long length = file.length();
            if (!used.contains(key) || length > MAX_CLIP || length > remaining || length < 32) {
                if (!file.delete()) bytes += length;
            } else {
                remaining -= length;
                bytes += length;
                live.add(key);
            }
        }
        SharedPreferences.Editor editor = prefs.edit();
        for (var e : current.entrySet()) {
            if (e.getKey().startsWith(MOVIE) && !live.contains(e.getValue())) editor.remove(e.getKey());
        }
        editor.apply();
        return bytes;
    }
}
