package com.newtube.mobile.ui.hable;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

// Run only against the provided synthetic PCM directory. Output is a private test artifact.
public final class NativeStream {
    private static boolean low;
    private static int beam;
    private static String context;

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        Path clips = Path.of(args[1]);
        int threads = Integer.parseInt(args[2]);
        beam = Integer.parseInt(args[3]);
        low = Boolean.parseBoolean(args[4]);
        context = args.length > 5 ? args[5] : "";
        if (TinyAsrNative.version() != 10) throw new AssertionError("API");
        String vad = dir.resolve("silero_vad.onnx").toString();
        long en = TinyAsrNative.load(dir.resolve("en-ru-uk.tzf").toString(), vad, threads);
        long hi = TinyAsrNative.load(dir.resolve("hi-mr-ur.tzf").toString(), vad, threads);
        try {
            for (long id : new long[] {en, hi}) {
                System.err.println("Languages " + Arrays.toString(TinyAsrNative.languages(id)) +
                        ", chunk ms " + TinyAsrNative.chunkMs(id));
            }
            for (int i = 1; i <= 40; ++i) {
                for (String prefix : new String[]{"EN", "HI", "MIX"}) {
                    String name = String.format(Locale.ROOT, "%s-%02d", prefix, i);
                    Path path = clips.resolve(name + ".pcm");
                    if (!Files.exists(path)) throw new AssertionError("Missing synthetic test clip " + name);
                    byte[] data = Files.readAllBytes(path);
                    if (!prefix.equals("HI")) decode(en, name, "en", data);
                    if (!prefix.equals("EN")) decode(hi, name, "hi", data);
                }
            }
        } finally {
            TinyAsrNative.freeModel(en);
            TinyAsrNative.freeModel(hi);
        }
    }

    private static void decode(long model, String name, String language, byte[] data) {
        long t0 = System.nanoTime();
        long id = TinyAsrNative.session(model, language, beam, low);
        try {
            if (!context.isEmpty()) TinyAsrNative.setContext(id, context);
            var pcm = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            short[] buf = new short[320];
            StringBuilder result = new StringBuilder();
            while (pcm.hasRemaining()) {
                int take = Math.min(buf.length, pcm.remaining());
                pcm.get(buf, 0, take);
                String events = TinyAsrNative.push(id, buf, take);
                if (!events.equals("[]")) result.append(events).append(',');
            }
            result.append(TinyAsrNative.finish(id));
            long elapsed = System.nanoTime() - t0;
            System.out.println(name + "\t" + language + "\t" + data.length / 2 + "\t" +
                    elapsed + "\t[" + result + "]");
        } finally {
            TinyAsrNative.freeSession(id);
        }
    }
}
