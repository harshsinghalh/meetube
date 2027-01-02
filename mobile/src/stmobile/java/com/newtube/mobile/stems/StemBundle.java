package com.newtube.mobile.stems;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Seekable v1 format produced by cinema/stemfusion/prepare.py. One private,
 * unlinked PCM file per session. No archive paths become filesystem paths. */
final class StemBundle implements Closeable {
    private static final String[] NAMES = {"manifest.json", "vocals.pcm", "drums.pcm", "bass.pcm", "other.pcm"};
    // The packer writes a canonical ASCII manifest. Restrict input to that exact
    // schema, including channel order, rather than accepting arbitrary JSON.
    private static final Pattern V1 = Pattern.compile(
            "\\{\"version\":1,\"sample_rate\":([1-9][0-9]{3,5}),\"channels\":2,\"frames\":([1-9][0-9]{0,8})," +
            "\"encoding\":\"s16le\",\"model\":\"(user|v1-Small|v1-Large)\"," +
            "\"stems\":\\[\"vocals\",\"drums\",\"bass\",\"other\"\\]\\}");
    final int rate, frames;
    final String model;
    private final RandomAccessFile pcm;

    private StemBundle(RandomAccessFile pcm, int rate, int frames, String model) {
        this.pcm = pcm;
        this.rate = rate;
        this.frames = frames;
        this.model = model;
    }

    private static void require(boolean condition) throws IOException {
        if (!condition) throw new IOException("Invalid StemFusion v1 bundle");
    }

    private static ZipEntry next(ZipInputStream archive, int index) throws IOException {
        ZipEntry entry = archive.getNextEntry();
        require(entry != null && NAMES[index].equals(entry.getName())
                && entry.getMethod() == ZipEntry.STORED && entry.getSize() > 0
                && entry.getSize() == entry.getCompressedSize()
                && (entry.getExtra() == null || entry.getExtra().length == 0));
        return entry;
    }

    private static void fill(InputStream stream, byte[] data, int bytes) throws IOException {
        for (int i = 0; i < bytes;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            int count = stream.read(data, i, bytes - i);
            require(count > 0);
            i += count;
        }
    }

    static final class LowSpace extends IOException {}

    static StemBundle open(InputStream input, File cache) throws IOException {
        // STORED members have no inflater read-ahead. Check the directory too
        // so a truncated transfer ending after the last PCM member is rejected.
        BufferedInputStream source = new BufferedInputStream(input, 65536);
        RandomAccessFile file = null;
        boolean success = false;
        try {
            StemBundle result;
            try (ZipInputStream zip = new ZipInputStream(source)) {
                ZipEntry[] entries = new ZipEntry[NAMES.length];
                entries[0] = next(zip, 0);
                require(entries[0].getSize() <= 512);
                byte[] manifest = new byte[(int) entries[0].getSize()];
                fill(zip, manifest, manifest.length);
                zip.closeEntry();
                Matcher info = V1.matcher(new String(manifest, StandardCharsets.US_ASCII));
                require(info.matches());
                int rate = Integer.parseInt(info.group(1)), frames = Integer.parseInt(info.group(2));
                require(rate >= 8000 && rate <= 192000 && frames <= rate * 1200
                        && 16L * frames + 4096 <= Integer.MAX_VALUE);
                if (cache.getUsableSpace() < frames * 16L + (64L << 20)) throw new LowSpace();

                File temporary = File.createTempFile("mix-", ".pcm", cache);
                try {
                    file = new RandomAccessFile(temporary, "rw");
                } finally {
                    if (!temporary.delete()) throw new IOException("Cannot unlink private mix");
                }
                byte[] buffer = new byte[65536];
                for (int s = 1; s < NAMES.length; s++) {
                    entries[s] = next(zip, s);
                    require(entries[s].getSize() == frames * 4L);
                    for (int left = frames * 4; left > 0;) {
                        int n = Math.min(left, buffer.length);
                        fill(zip, buffer, n);
                        file.write(buffer, 0, n);
                        left -= n;
                    }
                    zip.closeEntry(); // includes ZIP CRC validation
                }
                checkDirectory(source, entries);
                result = new StemBundle(file, rate, frames, info.group(3));
            }
            success = true;
            return result;
        } finally {
            if (!success && file != null) file.close();
        }
    }

    private static void checkDirectory(InputStream source, ZipEntry[] entries) throws IOException {
        byte[] header = new byte[46];
        ByteBuffer fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int offset = 0, directory = 0;
        for (ZipEntry entry : entries) {
            fill(source, header, header.length);
            int size = (int) entry.getSize();
            String name = entry.getName();
            require(fields.getInt(0) == 0x02014b50 && fields.getShort(10) == ZipEntry.STORED
                    && fields.getInt(16) == (int) entry.getCrc()
                    && fields.getInt(20) == size && fields.getInt(24) == size
                    && fields.getShort(28) == name.length() && fields.getInt(30) == 0
                    && fields.getInt(42) == offset);
            fill(source, header, name.length());
            for (int i = 0; i < name.length(); i++) require(header[i] == name.charAt(i));
            offset += 30 + name.length() + size;
            directory += 46 + name.length();
        }
        fill(source, header, 22);
        require(fields.getInt(0) == 0x06054b50 && fields.getInt(4) == 0
                && fields.getShort(8) == entries.length && fields.getShort(10) == entries.length
                && fields.getInt(12) == directory && fields.getInt(16) == offset
                && fields.getShort(20) == 0 && source.read() == -1);
    }

    void read(int first, int count, byte[][] buffers) throws IOException {
        require(first >= 0 && count >= 0 && first <= frames - count);
        for (int s = 0; s < 4; s++) {
            pcm.seek((s * (long) frames + first) * 4L);
            pcm.readFully(buffers[s], 0, count * 4);
        }
    }

    @Override public void close() throws IOException { pcm.close(); }
}
