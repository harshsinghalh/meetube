package com.newtube.mobile.ui.vision;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Offline probes on SDR sources. Never emit audio, frames, paths, or clip fingerprints. */
public final class ClipCheck {
    private static final int PIXELS = 48 * 27;
    private record Clip(List<int[]> frames, Scene aggregate) {}

    private static Clip read(Path file) throws Exception {
        if (!Files.isRegularFile(file)) throw new IOException("Choose a local SDR recording");
        var decode = new ProcessBuilder("ffmpeg", "-nostdin", "-loglevel", "error",
                "-protocol_whitelist", "file", "-threads", "1", "-filter_threads", "1",
                "-i", file.toAbsolutePath().toString(), "-map", "0:v:0", "-an", "-sn",
                "-vf", "fps=20/23,scale=48:27:flags=area", "-frames:v", "180",
                "-pix_fmt", "rgb24", "-f", "rawvideo", "pipe:1")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        var scenes = new ArrayList<Scene>();
        var frames = new ArrayList<int[]>();
        try (InputStream input = decode.getInputStream()) {
            while (true) {
                byte[] rgb = input.readNBytes(PIXELS*3);
                if (rgb.length == 0) break;
                if (rgb.length != PIXELS*3) throw new IOException("Truncated RGB sample");
                int[] pixels = new int[PIXELS];
                for(int i=0;i<PIXELS;i++) {
                    pixels[i] = 0xff000000 | (rgb[i*3]&255)<<16 | (rgb[i*3+1]&255)<<8 | (rgb[i*3+2]&255);
                }
                frames.add(pixels);
                scenes.add(Scene.measure(pixels));
            }
            if (decode.waitFor()!=0 || frames.isEmpty()) throw new IOException("No usable video samples");
        } finally {
            if (decode.isAlive()) decode.destroy();
        }
        return new Clip(frames, Scene.aggregate(scenes));
    }

    private static final class Stream {
        final Scene.Adaptive adaptive = new Scene.Adaptive();
        final Look base = new Look();
        final Cube original = base.compile(17,null,null);
        final float[] tmp = new float[3];
        int updates, pixels, altered;
        int hash = 1;
        Cube table;

        Stream() { base.enabled = true; base.adaptive = true; }

        void sample(int[] frame, int tick) {
            Look next=adaptive.choose(Scene.measure(frame),base,tick*1150L);
            if (next!=null) {
                table=next.compile(33,null,null);
                ++updates;
            }
            if (table==null) throw new AssertionError("Missing initial grade");
            for (int argb:frame) {
                if (original.pixel(argb,tmp)!=argb) throw new AssertionError("Original changed a pixel");
                int graded=table.pixel(argb,tmp);
                if ((graded>>>24)!=255) throw new AssertionError("Opacity lost");
                if (graded!=argb) ++altered;
                hash = 31*hash + graded;
                ++pixels;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length<2 || args.length>12) throw new IllegalArgumentException("Supply 2 to 12 local SDR recordings");
        List<Clip> clips=new ArrayList<>();
        for (String arg:args) clips.add(read(Path.of(arg)));
        int longest=0, total=0, updates=0, pixels=0, altered=0;
        Stream[] serial=new Stream[clips.size()], mixed=new Stream[clips.size()];
        for (int i=0;i<clips.size();i++) {
            var clip=clips.get(i);
            serial[i]=new Stream();
            mixed[i]=new Stream();
            for (int j=0;j<clip.frames.size();j++) serial[i].sample(clip.frames.get(j),j);
            longest=Math.max(longest,clip.frames.size());
            total+=clip.frames.size();
            updates+=serial[i].updates;
            pixels+=serial[i].pixels;
            altered+=serial[i].altered;
        }
        // Interleave the sessions in reverse order to expose leaked adaptive state.
        for (int j=0;j<longest;j++) for (int i=clips.size()-1;i>=0;i--) {
            var clip=clips.get(i);
            if (j<clip.frames.size()) mixed[i].sample(clip.frames.get(j),j);
        }
        for (int i=0;i<clips.size();i++) {
            if (serial[i].hash!=mixed[i].hash || serial[i].updates!=mixed[i].updates)
                throw new AssertionError("Interleaved result changed");
        }
        System.out.printf(Locale.ROOT,"%d clips, %d samples, %d adaptive compiles, %d of %d RGB pixels altered%n",
                clips.size(),total,updates,altered,pixels);
        System.out.println("Original matched every input pixel. Serial and interleaved output checksums matched.");
        int tables=0,changed=0;
        Look look=new Look();
        look.enabled=true;
        float[] tmp=new float[3];
        for (Clip reference:clips) for (Clip target:clips) if (reference!=target) {
            for (int mode=0;mode<4;mode++) {
                var match=new Scene.Match(reference.aggregate,target.aggregate,mode);
                if (!(match.confidence>=0 && match.confidence<=1)) throw new AssertionError("Confidence out of bounds");
                Cube cube=look.compile(17,null,match);
                boolean any=false;
                for (int[] frame:target.frames) for (int pixel:frame) {
                    int result=cube.pixel(pixel,tmp);
                    if (result!=pixel) any=true;
                    if (result>>>24!=255) throw new AssertionError("Match lost opacity");
                }
                if(any) changed++;
                tables++;
            }
        }
        System.out.printf(Locale.ROOT,"%d directed matches across 4 modes, %d changed target pixels in at least one sample%n",
                tables,changed);
    }
}
