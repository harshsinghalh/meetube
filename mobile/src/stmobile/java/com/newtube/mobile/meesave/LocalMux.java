package com.newtube.mobile.meesave;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

import static com.newtube.mobile.meesave.CobaltProtocol.Problem;

/** API 29+ single-pass MP4 remux. Never decode, transcode or discard additional
 * streams to fit a device. Incompatible plans return to the same instance. */
final class LocalMux {
    static final class Unsupported extends Exception {}
    private static final int MAX_SAMPLE = 8*1024*1024;

    static void process(String operation, File video, File audio, File output,
                        DownloadProvider.Progress control) throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 29) throw new Unsupported();
        long bytes = video.length() + (audio == null ? 0 : audio.length());
        if (bytes <= 0 || bytes > CobaltProvider.MAX_BYTES) throw new Problem("Invalid media size (4 GB limit).");
        CobaltProvider.space(output,bytes);
        MediaExtractor first = new MediaExtractor();
        MediaExtractor second = null;
        MediaMuxer mux = null;
        try {
            first.setDataSource(video.getPath());
            mux = new MediaMuxer(output.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int streams = attach(first,mux,operation);
            if (audio != null) {
                second = new MediaExtractor();
                second.setDataSource(audio.getPath());
                attach(second,mux,"audio");
                streams++;
            }
            mux.start();
            ByteBuffer buffer = ByteBuffer.allocateDirect(256*1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int samples = 0, writtenTracks = 0;
            long written = 0;
            while (true) {
                control.check();
                long a = first.getSampleTime();
                long b = second == null ? -1 : second.getSampleTime();
                if (a < 0 && b < 0) break;
                MediaExtractor next = a < 0 || b >= 0 && b < a ? second : first;
                int track = next == second ? 1 : next.getSampleTrackIndex();
                if ("mute".equals(operation)) track = 0;
                if ((next.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                    throw new Problem("Protected media is not supported.");
                if ((next.getSampleFlags() & ~MediaExtractor.SAMPLE_FLAG_SYNC) != 0) throw new Unsupported();
                long size = next.getSampleSize();
                if (size <= 0 || size > MAX_SAMPLE || ++samples > 4_000_000) throw new Unsupported();
                written += size;
                if (written > CobaltProvider.MAX_BYTES) throw new Problem("Media exceeds 4 GB.");
                if ((samples & 255) == 0) CobaltProvider.space(output,0);
                if (buffer.capacity() < size)
                    buffer = ByteBuffer.allocateDirect(Integer.highestOneBit((int)size - 1) << 1);
                buffer.clear();
                if (next.readSampleData(buffer,0) != size) throw new Unsupported();
                info.set(0,(int)size,next.getSampleTime(),next.getSampleFlags());
                mux.writeSampleData(track,buffer,info);
                writtenTracks |= 1 << track;
                next.advance();
            }
            if (writtenTracks != (1 << streams) - 1) throw new Unsupported();
            mux.stop();
        } catch (Problem e) {
            throw e;
        } catch (IOException | RuntimeException incompatible) {
            control.check();
            CobaltProvider.space(output,0);
            throw new Unsupported();
        } finally {
            first.release();
            if (second != null) second.release();
            if (mux != null) {
                try { mux.release(); }
                catch (RuntimeException ignored) { /* stop may fail for unsupported tracks */ }
            }
        }
    }

    private static int attach(MediaExtractor source, MediaMuxer mux, String operation) throws Unsupported, Problem {
        int count = source.getTrackCount();
        if (source.getDrmInitData() != null) throw new Problem("Protected media is not supported.");
        if (count == 0 || count > 2) throw new Unsupported();
        boolean video = false, audio = false;
        for (int i=0; i<count; i++) {
            MediaFormat format = source.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if ("video/avc".equals(mime) || "video/hevc".equals(mime)) {
                if (video || "audio".equals(operation)) throw new Unsupported();
                video = true;
                if (format.containsKey(MediaFormat.KEY_ROTATION))
                    mux.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION));
            } else if ("audio/mp4a-latm".equals(mime)) {
                if ("mute".equals(operation)) continue;
                if (audio || "merge".equals(operation)) throw new Unsupported();
                audio = true;
            } else throw new Unsupported();
            source.selectTrack(i);
            mux.addTrack(format);
        }
        if ("audio".equals(operation) ? !audio : !video) throw new Unsupported();
        return video && audio ? 2 : 1;
    }

    private LocalMux() {}
}
