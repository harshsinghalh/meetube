package com.newtube.mobile.ui.hable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

/** Standalone JNI lifecycle test. No Android framework or microphone required. */
public final class NativeSafety {
    private static void rejected(Runnable operation) {
        try {
            operation.run();
        } catch (IllegalStateException | IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid call accepted");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            check(!TinyAsrNative.available() && TinyAsrNative.version() == 0);
            rejected(() -> TinyAsrNative.load("missing","missing",1));
            System.out.println("PASS unavailable library is recoverable");
            return;
        }
        check(TinyAsrNative.available() && TinyAsrNative.version() == 10);
        Path root = Path.of(args[0]);
        String en = root.resolve("en-ru-uk.tzf").toString();
        String hi = root.resolve("hi-mr-ur.tzf").toString();
        String vad = root.resolve("silero_vad.onnx").toString();
        Path invalid = Files.createTempFile("test-model", ".tzf");
        try {
            Files.write(invalid, new byte[320]);
            rejected(() -> TinyAsrNative.load(invalid.toString(), vad, 1));
        } finally {
            Files.delete(invalid);
        }
        rejected(() -> TinyAsrNative.load(en, vad, 0));
        rejected(() -> TinyAsrNative.load(en, vad, 5));
        rejected(() -> TinyAsrNative.load(en+"\0", vad, 1));
        rejected(() -> TinyAsrNative.load("", vad, 1));
        rejected(() -> TinyAsrNative.load(null, vad, 1));
        long model = TinyAsrNative.load(en, vad, 1);
        check(Arrays.asList(TinyAsrNative.languages(model)).contains("en"));
        check(TinyAsrNative.chunkMs(model) == 320);
        rejected(() -> TinyAsrNative.session(model, "hi", 1, false));
        rejected(() -> TinyAsrNative.session(model, "en,ru", 1, false));
        rejected(() -> TinyAsrNative.session(model, "en", 100, false));
        rejected(() -> TinyAsrNative.session(Long.MAX_VALUE, "en", 1, false));
        System.out.println("PASS unavailable language, corrupt model and parameter bounds");

        long first = TinyAsrNative.session(model, "en", 1, true);
        TinyAsrNative.setContext(first, "Habble हिंदी 🪐");
        TinyAsrNative.setContext(first, null);
        rejected(() -> TinyAsrNative.setContext(first, "\udc00"));
        rejected(() -> TinyAsrNative.setContext(first, "🌍".repeat(257)));
        rejected(() -> TinyAsrNative.push(first, null, 320));
        rejected(() -> TinyAsrNative.push(first, new short[1], -1));
        rejected(() -> TinyAsrNative.push(first, new short[16], 17));
        rejected(() -> TinyAsrNative.push(first, new short[16001], 16001));
        rejected(() -> TinyAsrNative.push(model, new short[320], 320));
        TinyAsrNative.freeModel(model);
        TinyAsrNative.freeModel(model);
        rejected(() -> TinyAsrNative.session(model, "en", 1, false));
        String snapshot = TinyAsrNative.push(first, new short[511], 511);
        check(snapshot.startsWith("["));
        check(!TinyAsrNative.finish(first).contains("\"commit\""));
        rejected(() -> TinyAsrNative.finish(first));
        rejected(() -> TinyAsrNative.push(first, new short[8], 8));
        TinyAsrNative.freeSession(first);
        TinyAsrNative.freeSession(first);
        check(snapshot.endsWith("]"));
        System.out.println("PASS UTF-8, stale handles, short audio, closed sessions and deferred model release");

        long second = TinyAsrNative.load(hi, vad, 2);
        check(Arrays.asList(TinyAsrNative.languages(second)).containsAll(Arrays.asList("hi","hi-Deva")));
        check(TinyAsrNative.chunkMs(second) == 640);
        long[] slots = new long[4];
        for (int i=0; i<slots.length; i++) slots[i] = TinyAsrNative.session(second, "hi", 1, true);
        rejected(() -> TinyAsrNative.session(second, "hi", 1, true));
        for (long session : slots) TinyAsrNative.freeSession(session);
        short[] clipped = new short[320];
        Arrays.fill(clipped, Short.MAX_VALUE);
        for (int i=0; i<1000; i++) {
            long s = TinyAsrNative.session(second, "hi", 1, true);
            TinyAsrNative.push(s, clipped, clipped.length);
            TinyAsrNative.freeSession(s);
            TinyAsrNative.freeSession(s);
            rejected(() -> TinyAsrNative.finish(s));
        }
        System.out.println("PASS 1000 create/push/cancel cycles with clipped PCM, repeated close and stale finish");
        CountDownLatch go = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        long current = TinyAsrNative.session(second, "hi", 1, false);
        Thread worker = new Thread(() -> {
            try {
                go.countDown();
                for (int i=0; i<20; i++) TinyAsrNative.push(current, clipped, clipped.length);
            } catch (IllegalStateException expectedAfterClose) {
                // A racing close may take the monitor first.
            } catch (Throwable e) {
                error.set(e);
            }
        });
        worker.start();
        go.await();
        TinyAsrNative.freeModel(second);
        TinyAsrNative.freeSession(current);
        worker.join();
        if (error.get() != null) throw new AssertionError(error.get());
        rejected(() -> TinyAsrNative.finish(current));
        System.out.println("PASS concurrent close while processing");
    }
}
