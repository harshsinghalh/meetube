package com.newtube.mobile.stems;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class StemBundleTest {
    @Rule public final TemporaryFolder cache = new TemporaryFolder();
    private static final String V1 = "{\"version\":1,\"sample_rate\":44100,\"channels\":2,\"frames\":2,"
            + "\"encoding\":\"s16le\",\"model\":\"user\",\"stems\":[\"vocals\",\"drums\",\"bass\",\"other\"]}";

    private static void add(ZipOutputStream out, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setSize(data.length);
        CRC32 crc = new CRC32();
        crc.update(data);
        entry.setCrc(crc.getValue());
        out.putNextEntry(entry);
        out.write(data);
        out.closeEntry();
    }

    private static byte[] fixture(String manifest, String first, boolean compressed, boolean extra) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            zip.setMethod(ZipEntry.STORED);
            add(zip, "manifest.json", manifest.getBytes(StandardCharsets.US_ASCII));
            if (compressed) zip.setMethod(ZipEntry.DEFLATED);
            int value = 1;
            for (String name : new String[]{first, "drums", "bass", "other"}) {
                add(zip, name + ".pcm", new byte[]{(byte)value, 0, 0, 0, 0, 0, (byte)-value, -1});
                value *= 2;
            }
            if (extra) add(zip, "unexpected", new byte[]{1});
        }
        return data.toByteArray();
    }

    private static byte[] fixture() throws IOException { return fixture(V1, "vocals", false, false); }

    private StemBundle open(byte[] input) throws IOException {
        return StemBundle.open(new ByteArrayInputStream(input), cache.getRoot());
    }

    private void invalid(byte[] input) {
        assertThrows(IOException.class, () -> { try (StemBundle ignored = open(input)) {} });
        assertArrayEquals(new String[0], cache.getRoot().list());
    }

    @Test public void validatesMetadataAndMixesFourIndependentStereoChannelsAfterSeeking() throws IOException {
        for (String model : new String[]{"user", "v1-Small", "v1-Large"}) {
            try (StemBundle b = open(fixture(V1.replace("user", model), "vocals", false, false))) {
                assertEquals(44100, b.rate);
                assertEquals(2, b.frames);
                assertEquals(model, b.model);
                assertArrayEquals(new String[0], cache.getRoot().list());
                StemMix mixer = new StemMix(b.rate);
                byte[][] channels = new byte[4][8];
                short[] out = new short[4];
                b.read(1, 1, channels);
                mixer.separated(channels, out, 1, StemMix.ALL);
                assertArrayEquals(new short[]{0, -15, 0, 0}, out);
                b.read(0, 2, channels);
                for (int i = 0; i < 4; i++) {
                    int solo = StemMix.change(0, i, 100);
                    mixer.prime(solo);
                    mixer.separated(channels, out, 2, solo);
                    short value = (short)(1 << i);
                    assertArrayEquals(new short[]{value, 0, 0, (short)-value}, out);
                }
                assertThrows(IOException.class, () -> b.read(1, 2, channels));
                assertThrows(IOException.class, () -> b.read(-1, 1, channels));
                assertThrows(IOException.class, () -> b.read(Integer.MAX_VALUE, 1, channels));
            }
        }
    }

    @Test public void rejectsBadGeometryAndMetadataBeforeCopying() throws IOException {
        for (String bad : new String[]{V1.replace("44100", "7999"), V1.replace("44100", "192001"),
                V1.replace("frames\":2", "frames\":0"), V1.replace("frames\":2", "frames\":3"),
                V1.replace("frames\":2", "frames\":999999999"), V1.replace("channels\":2", "channels\":1"),
                V1.replace("s16le", "s32le"), V1.replace("user", "unknown"),
                V1.replace("bass", "other"), V1.replace("version\":1", "version\":2"),
                V1 + V1, "[".repeat(1024)}) invalid(fixture(bad, "vocals", false, false));
    }

    @Test public void rejectsUntrustedPathsCompressionUnknownEntriesAndChangedOrder() throws IOException {
        for (String name : new String[]{"../vocals", "/vocals", "bass2", "Vocals"})
            invalid(fixture(V1, name, false, false));
        invalid(fixture(V1, "vocals", true, false));
        invalid(fixture(V1, "vocals", false, true));
    }

    @Test public void rejectsTruncatedTransfersAndUnexpectedTrailingData() throws IOException {
        byte[] bytes = fixture();
        for (int i = 0; i < bytes.length; i += 13) invalid(Arrays.copyOf(bytes, i));
        invalid(Arrays.copyOf(bytes, bytes.length - 1));
        invalid(Arrays.copyOf(bytes, bytes.length + 1));
        bytes[bytes.length - 6] ^= 1;
        invalid(bytes);
    }

    @Test public void rejectsBadPcmCrcAndCleansUp() throws IOException {
        byte[] bytes = fixture();
        int start = new String(bytes, StandardCharsets.ISO_8859_1).indexOf("drums.pcm");
        assertTrue(start > 0);
        bytes[start + "drums.pcm".length()] ^= 1;
        invalid(bytes);
    }

    @Test public void honorsInterruptedImportAndDiskReserve() throws IOException {
        byte[] data = fixture();
        try {
            Thread.currentThread().interrupt();
            assertThrows(InterruptedIOException.class, () -> open(data));
        } finally {
            Thread.interrupted();
        }
        File full = new File(cache.getRoot().getPath()) {
            @Override public long getUsableSpace() { return 0; }
        };
        assertThrows(StemBundle.LowSpace.class, () -> StemBundle.open(new ByteArrayInputStream(data), full));
        assertArrayEquals(new String[0], cache.getRoot().list());
    }
}
