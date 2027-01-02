package com.newtube.mobile.meesave;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

import static com.newtube.mobile.meesave.CobaltProtocol.Problem;

/** Derive the container and collection from the staged bytes. The remote Content-Type,
 * Content-Disposition, suggested name and picker label are not evidence of file type. */
final class MediaVerifier {
    static final class Format {
        final String mime, extension;
        Format(String mime, String extension) {
            this.mime = mime;
            this.extension = extension;
        }
    }

    static String stem(String raw) {
        if (raw == null) return "";
        // Stay well below MediaStore's component and UTF-8 byte limits, even with a collision suffix.
        String text = Normalizer.normalize(raw.substring(0,Math.min(raw.length(),512)),Normalizer.Form.NFC)
                .replaceAll("(?i)\\.(?:mp4|m4a|m4v|mov|mp3|flac|aac|webm|mkv|ogg|opus|wav|jpe?g|png|gif|webp)$","")
                .replaceAll("[^\\p{L}\\p{N}\\p{M} ()_+\\-]+"," ").trim().replaceAll(" +"," ");
        StringBuilder safe = new StringBuilder();
        int count = 0;
        for (int i=0;i<text.length();) {
            int c=text.codePointAt(i);
            count += c < 128 ? 1 : c < 2048 ? 2 : c < 65536 ? 3 : 4;
            if (count > 170) break;
            safe.appendCodePoint(c);
            i += Character.charCount(c);
        }
        return safe.toString().trim();
    }

    static String filename(String preferred, String suggested, String fallback, int index, Format format) {
        String name = stem(preferred.isEmpty() ? suggested : preferred);
        if (name.isEmpty()) name = stem(fallback);
        if (name.isEmpty()) name = "MeeSave";
        if (index >= 0) name += " "+(index+1);
        return name+"."+format.extension;
    }

    static Format verify(File file, String requested, String pickerType) throws IOException {
        try {
            Format format = inspect(file);
            boolean audio = format.mime.startsWith("audio/");
            boolean video = format.mime.startsWith("video/");
            boolean picture = format.mime.startsWith("image/");
            if ("audio".equals(requested) && !audio || "mute".equals(requested) && !video
                    || "audio".equals(pickerType) && !audio || "photo".equals(pickerType) && !picture
                    || "video".equals(pickerType) && !video
                    || "gif".equals(pickerType) && !video && !picture) throw invalid();
            if ("mute".equals(requested) && tracks(file).audio) throw invalid();
            return format;
        } catch (RuntimeException e) { throw invalid(); }
    }

    private static Format inspect(File file) throws IOException {
        long length = file.length();
        if (length < 16 || length > CobaltProvider.MAX_BYTES) throw invalid();
        byte[] header = new byte[16];
        try (RandomAccessFile data = new RandomAccessFile(file,"r")) {
            data.readFully(header);
            String magic = new String(header,StandardCharsets.ISO_8859_1);
            if (magic.startsWith("\u00ff\u00d8\u00ff")) {
                data.seek(length-2);
                if (data.readUnsignedShort()!=0xffd9) throw invalid();
                return image(file,"image/jpeg","jpg");
            }
            if (magic.startsWith("\u0089PNG\r\n\u001a\n")) {
                data.seek(length-8);
                if (data.readInt()!=0x49454e44) throw invalid();
                return image(file,"image/png","png");
            }
            if (magic.startsWith("GIF89a") || magic.startsWith("GIF87a")) {
                data.seek(length-1);
                if (data.readUnsignedByte()!=0x3b) throw invalid();
                return image(file,"image/gif","gif");
            }
            if (magic.startsWith("RIFF")) {
                data.seek(4);
                long declared = Integer.reverseBytes(data.readInt()) & 0xffffffffL;
                if (declared == 0xffffffffL && magic.startsWith("WAVE",8)) finalizePcm(file);
                else if (declared+8 != length) throw invalid();
                if (magic.startsWith("WEBP",8)) return image(file,"image/webp","webp");
            }
            boolean iso = magic.startsWith("ftyp",4);
            boolean ebml = magic.startsWith("\u001aE\u00df\u00a3");
            boolean riff = magic.startsWith("RIFF") && magic.startsWith("WAVE",8);
            boolean mp3 = magic.startsWith("ID3") || ((header[0]&255) == 255 && (header[1]&224) == 224);
            if (iso) boxes(data,length);
            if (!iso && !ebml && !riff && !mp3 && !magic.startsWith("OggS") && !magic.startsWith("fLaC"))
                throw invalid();
            Tracks tracks = tracks(file);
            if (iso) {
                if (magic.startsWith("qt  ",8) && tracks.video) return new Format("video/quicktime","mov");
                return tracks.video ? new Format("video/mp4","mp4") : new Format("audio/mp4","m4a");
            }
            if (ebml) {
                byte[] first = new byte[(int)Math.min(128,length)];
                data.seek(0);
                data.readFully(first);
                boolean webm = new String(first,StandardCharsets.ISO_8859_1).contains("webm");
                if (!webm) return tracks.video ? new Format("video/x-matroska","mkv") : new Format("audio/x-matroska","mka");
                return new Format(tracks.video ? "video/webm" : "audio/webm","webm");
            }
            if (tracks.video || !tracks.audio) throw invalid();
            if (riff) return new Format("audio/wav","wav");
            if (magic.startsWith("fLaC")) return new Format("audio/flac","flac");
            if (magic.startsWith("OggS")) return "audio/opus".equals(tracks.codec)
                    ? new Format("audio/opus","opus") : new Format("audio/ogg","ogg");
            if ("audio/mp4a-latm".equals(tracks.codec)) return new Format("audio/aac","aac");
            if ("audio/mpeg".equals(tracks.codec)) return new Format("audio/mpeg","mp3");
            throw invalid();
        }
    }

    /** A non-seekable FFmpeg WAV pipe uses 0xffffffff for both lengths.
     * Finalize only bounded, frame-aligned PCM with one terminal data chunk.
     * Do not reinterpret malformed regular WAV files or transcode samples. */
    static void finalizePcm(File file) throws IOException {
        try (RandomAccessFile data = new RandomAccessFile(file,"rw")) {
            long length = data.length();
            if (length > CobaltProvider.MAX_BYTES || data.readInt()!=0x52494646
                    || data.readInt()!=-1 || data.readInt()!=0x57415645) throw invalid();
            int align = 0;
            for (int i=0; i<32 && data.getFilePointer()<1024*1024; i++) {
                int type = data.readInt();
                long size = Integer.reverseBytes(data.readInt()) & 0xffffffffL;
                long start = data.getFilePointer();
                if (type==0x64617461) { // data
                    long bytes = length-start;
                    if (size!=0xffffffffL || bytes<=0 || align==0 || bytes%align!=0) throw invalid();
                    data.seek(start-4);
                    data.writeInt(Integer.reverseBytes((int)bytes));
                    data.seek(4);
                    data.writeInt(Integer.reverseBytes((int)(length-8)));
                    return;
                }
                if (size>length-start) throw invalid();
                if (type==0x666d7420) { // fmt
                    if (align!=0 || (size!=16 && size!=18) || Short.reverseBytes(data.readShort())!=1)
                        throw invalid();
                    int channels = Short.reverseBytes(data.readShort());
                    int rate = Integer.reverseBytes(data.readInt());
                    int byteRate = Integer.reverseBytes(data.readInt());
                    align = Short.reverseBytes(data.readShort());
                    int bits = Short.reverseBytes(data.readShort());
                    if (channels<1 || channels>8 || rate<8000 || rate>384000
                            || (bits!=16 && bits!=24 && bits!=32) || align!=channels*bits/8
                            || rate*align!=byteRate || (size==18 && data.readShort()!=0)) throw invalid();
                } else if (type!=0x4c495354 && type!=0x4a554e4b) throw invalid(); // LIST, JUNK
                data.seek(start+size+(size&1));
            }
            throw invalid();
        }
    }

    /** Reject truncated ISO BMFF boxes even if MediaExtractor can still read the first frame. */
    static void boxes(RandomAccessFile data, long length) throws IOException {
        long position=0;
        int count=0;
        boolean moov=false, mdat=false;
        while (position < length) {
            if (++count > 100000 || length-position<8) throw invalid();
            data.seek(position);
            long size = data.readInt() & 0xffffffffL;
            int type = data.readInt();
            if (type == 0x70737368) throw invalid(); // pssh
            int minimum=8;
            if (size==1) { size=data.readLong(); minimum=16; }
            else if (size==0) size=length-position;
            if (size < minimum || size > length-position) throw invalid();
            if (type==0x6d6f6f76 && size>minimum) moov=true;
            if (type==0x6d646174 && size>minimum) mdat=true;
            position+=size;
        }
        if (!moov || !mdat) throw invalid();
    }

    private static Format image(File file, String mime, String extension) throws Problem {
        if (file.length()>64L*1024*1024) throw invalid();
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if (!mime.equals(opts.outMimeType) || opts.outHeight<=0 || opts.outWidth<=0
                || opts.outWidth>16384 || opts.outHeight>16384 || (long)opts.outWidth*opts.outHeight>96_000_000L)
            throw invalid();
        opts.inJustDecodeBounds=false;
        opts.inSampleSize=1;
        while (Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize > 512) opts.inSampleSize*=2;
        Bitmap sample = BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if (sample==null) throw invalid();
        sample.recycle();
        return new Format(mime,extension);
    }

    private static final class Tracks {
        boolean audio, video;
        String codec;
    }

    private static Tracks tracks(File file) throws IOException {
        if (android.os.Build.VERSION.SDK_INT < 29) throw invalid();
        MediaExtractor ex = new MediaExtractor();
        Tracks result = new Tracks();
        try {
            ex.setDataSource(file.getAbsolutePath());
            if (ex.getDrmInitData()!=null || ex.getTrackCount()>32) throw invalid();
            for (int i=0;i<ex.getTrackCount();i++) {
                MediaFormat format=ex.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime==null) throw invalid();
                if (mime.startsWith("video/")) {
                    int w=format.getInteger(MediaFormat.KEY_WIDTH), h=format.getInteger(MediaFormat.KEY_HEIGHT);
                    if (w<1 || h<1 || (long)w*h>64_000_000L) throw invalid();
                    result.video=true;
                } else if (mime.startsWith("audio/")) {
                    result.audio=true;
                    result.codec=mime;
                } else continue;
                ex.selectTrack(i);
                if (ex.getSampleTime()<0 || ex.getSampleSize()<=0
                        || (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0) throw invalid();
                ex.unselectTrack(i);
            }
            if (!result.audio && !result.video) throw invalid();
            return result;
        } finally { ex.release(); }
    }

    private static Problem invalid() { return new Problem("The file is damaged, protected or unsupported."); }
    private MediaVerifier() {}
}
