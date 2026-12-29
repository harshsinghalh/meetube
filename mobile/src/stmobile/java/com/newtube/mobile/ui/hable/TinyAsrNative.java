package com.newtube.mobile.ui.hable;

import java.nio.charset.StandardCharsets;

/**
 * Narrow offline interface to the pinned native recognizer. Use on the speech worker only.
 * Native objects are owned by opaque IDs, never Java-visible addresses. The JNI calls that
 * touch the handle table share this class's monitor, including across worker cancellation.
 */
final class TinyAsrNative {
    private static final int API = 10;
    private TinyAsrNative() {}

    private static final class Library {
        static final boolean READY = loadLibrary();
        private static boolean loadLibrary() {
            try {
                System.loadLibrary("habble_asr");
                return nVersion() == API;
            } catch (LinkageError | SecurityException unavailable) {
                return false;
            }
        }
    }

    static boolean available() { return Library.READY; }
    static int version() { return available() ? API : 0; }

    static long load(String asrPath, String vadPath, int threads) {
        if (!available()) throw new IllegalStateException("Offline speech unavailable");
        return nLoad(bytes(asrPath, 4095), bytes(vadPath, 4095), threads);
    }

    static String[] languages(long model) {
        requireModel(model);
        return nLanguages(model);
    }

    static int chunkMs(long model) {
        requireModel(model);
        return nChunkMs(model);
    }

    static long session(long model, String language, int beam, boolean lowCpu) {
        requireModel(model);
        return nSession(model, bytes(language, 31), beam, lowCpu);
    }

    static void setContext(long session, String title) {
        requireSession(session);
        nContext(session, title == null || title.isEmpty() ? null : bytes(title, 1024));
    }

    static String push(long session, short[] pcm, int count) {
        requireSession(session);
        return new String(nPush(session, pcm, count), StandardCharsets.UTF_8);
    }

    static String finish(long session) {
        requireSession(session);
        return new String(nFinish(session), StandardCharsets.UTF_8);
    }

    static void freeSession(long session) {
        if (session != 0 && available()) nFreeSession(session);
    }

    static void freeModel(long model) {
        if (model != 0 && available()) nFreeModel(model);
    }

    private static void requireModel(long id) {
        if (id <= 0 || !available()) throw new IllegalStateException("No speech model");
    }

    private static void requireSession(long id) {
        if (id <= 0 || !available()) throw new IllegalStateException("No speech session");
    }

    // JNI's modified UTF-8 cannot be passed to a Rust CStr. Use ordinary UTF-8 in both
    // directions, with NUL termination supplied by the native side for input strings only.
    private static byte[] bytes(String text, int limit) {
        if (text == null || text.isEmpty() || text.length() > limit || text.indexOf('\0') >= 0)
            throw new IllegalArgumentException("Invalid speech parameter");
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        if (data.length > limit || !text.equals(new String(data, StandardCharsets.UTF_8)))
            throw new IllegalArgumentException("Invalid speech text");
        return data;
    }

    private static native int nVersion();
    private static synchronized native long nLoad(byte[] path, byte[] vad, int threads);
    private static synchronized native int nChunkMs(long model);
    private static synchronized native String[] nLanguages(long model);
    private static synchronized native long nSession(long model, byte[] lang, int beam, boolean lowCpu);
    private static synchronized native void nContext(long session, byte[] title);
    private static synchronized native byte[] nPush(long session, short[] pcm, int count);
    private static synchronized native byte[] nFinish(long session);
    private static synchronized native void nFreeSession(long session);
    private static synchronized native void nFreeModel(long model);
}
