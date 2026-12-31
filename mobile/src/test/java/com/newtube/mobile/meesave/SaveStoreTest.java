package com.newtube.mobile.meesave;

import android.app.Application;
import android.net.Uri;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.newtube.mobile.meesave.MeeSave.State;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SaveStoreTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void journalPersistsSelectionsAcrossRestartsAndErasesTerminalSources() throws Exception {
        SaveStore store = new SaveStore(temp.getRoot());
        store.load();
        SaveStore.Row first = SaveTransferTest.row();
        first.choices = Arrays.asList("photo","video","audio");
        first.state = State.AWAITING_SELECTION;
        store.configure(first.endpoint,"wrapped-fixture");
        store.update(first);
        SaveStore restored = new SaveStore(temp.getRoot());
        restored.load();
        assertEquals(first.endpoint,restored.endpoint);
        assertEquals("wrapped-fixture",restored.wrapped);
        SaveStore.Row pending = restored.get(first.id);
        assertEquals(State.AWAITING_SELECTION,pending.state);
        assertThrows(CobaltProtocol.Problem.class,()->MeeSave.selection(pending,new int[]{0,0}));
        assertThrows(CobaltProtocol.Problem.class,()->MeeSave.selection(pending,new int[]{-1}));
        assertThrows(CobaltProtocol.Problem.class,()->MeeSave.selection(pending,new int[]{3}));
        List<SaveStore.Row> split = MeeSave.selection(pending,new int[]{2,0});
        assertEquals(first.id,split.get(0).id);
        assertNotEquals(first.id,split.get(1).id);
        restored.change(null,split);
        store.load();
        assertEquals(2,store.all().size());
        SaveStore.Row audio = store.get(first.id).copy();
        assertEquals(2,audio.selection);
        assertEquals(State.QUEUED,audio.state);
        audio.uri = Uri.parse("content://media/external_primary/audio/media/19");
        audio.name = "demo.m4a";
        audio.terminal(State.COMPLETED);
        SaveStore.Row cancelled = store.get(split.get(1).id).copy();
        cancelled.terminal(State.CANCELLED);
        store.change(null,Arrays.asList(audio,cancelled));
        restored.load();
        assertEquals(audio.uri,restored.get(audio.id).uri);
        assertNull(restored.get(cancelled.id).uri);
        assertTrue(restored.get(audio.id).choices.isEmpty());
        assertFalse(new String(restored.journal.readFully(),StandardCharsets.UTF_8).contains("instagram.com"));
        restored.change(cancelled.id,Collections.emptyList());
        store.load();
        assertEquals(1,store.all().size());
    }

    @Test public void duplicateDetectionDoesNotDependOnJsonFieldOrderOrSuggestedName() throws Exception {
        SaveStore.Row a = SaveTransferTest.row(), b = SaveTransferTest.row();
        a.options = new JSONObject().put("downloadMode","audio").put("disableMetadata",true).toString();
        b.options = new JSONObject().put("disableMetadata",true).put("downloadMode","audio").toString();
        b.name = "different";
        assertTrue(a.sameRequest(b));
        b.endpoint = "https://other.example/";
        assertFalse(a.sameRequest(b));
        b.endpoint = a.endpoint;
        b.options = new JSONObject().put("downloadMode","auto").put("disableMetadata",true).toString();
        assertFalse(a.sameRequest(b));
    }

    @Test public void admissionLimitIsAtomicAndNewerJournalsFailClosed() throws Exception {
        SaveStore store = new SaveStore(temp.getRoot());
        store.load();
        SaveStore.Row only = SaveTransferTest.row();
        store.update(only);
        List<SaveStore.Row> tooMany = new ArrayList<>();
        for (int i=0;i<SaveStore.LIMIT;i++) tooMany.add(SaveTransferTest.row());
        assertThrows(CobaltProtocol.Problem.class,()->store.change(null,tooMany));
        store.load();
        assertEquals(1,store.all().size());
        File journal = store.journal.getBaseFile();
        byte[] future = "{\"schema\":2}".getBytes(StandardCharsets.UTF_8);
        Files.write(journal.toPath(),future);
        assertThrows(IOException.class,()->new SaveStore(temp.getRoot()).load());
        assertArrayEquals(future,Files.readAllBytes(journal.toPath()));
    }

    @Test public void mediaRoutesAndFilenameSanitationAreBounded() {
        for (String raw : new String[]{"content://media/external_primary/images/media/3",
                "content://media/external/video/media/1","content://media/external/audio/media/22"})
            assertTrue(MediaFiles.valid(Uri.parse(raw)));
        for (String raw : new String[]{"file:///sdcard/anything","content://media/external/audio/media/1/x",
                "content://elsewhere/external/audio/media/1","content://media/external/images/media/1?x=y"})
            assertFalse(MediaFiles.valid(Uri.parse(raw)));
        String stem = MediaVerifier.stem("../\u202e/../\"..\\घर"+"音".repeat(900));
        assertTrue(stem.startsWith("घर"));
        assertFalse(stem.contains("."));
        assertTrue(stem.getBytes(StandardCharsets.UTF_8).length <= 170);
        assertTrue(MediaFiles.folder("image/png").startsWith("Pictures/"));
        assertTrue(MediaFiles.folder("audio/mpeg").startsWith("Music/"));
        assertTrue(MediaFiles.folder("video/mp4").startsWith("Movies/"));
    }

    @Test public void stagedPartRetentionRequiresResumeMarker() throws Exception {
        File staged = temp.newFile("a.part");
        Files.write(staged.toPath(),new byte[20]);
        File tag = temp.newFile("a.part.etag");
        File extra = temp.newFile("a.aux");
        SaveTransfer.clean(temp.getRoot(),"a",true);
        assertTrue(staged.exists());
        assertFalse(extra.exists());
        SaveTransfer.clean(temp.getRoot(),"a",false);
        assertFalse(staged.exists());
        assertFalse(tag.exists());
        File plain = temp.newFile("a.part");
        SaveTransfer.clean(temp.getRoot(),"a",true);
        assertFalse(plain.exists());
    }

    @Test public void detectsTruncatedOrProtectedIsoBoxes() throws Exception {
        try (RandomAccessFile data = new RandomAccessFile(temp.newFile(),"rw")) {
            data.writeInt(9);
            data.writeBytes("moovx");
            data.writeInt(10);
            data.writeBytes("mdatx");
            assertThrows(IOException.class,()->MediaVerifier.boxes(data,data.length()));
            data.seek(data.length());
            data.write(0);
            MediaVerifier.boxes(data,data.length());
            data.seek(data.length());
            data.writeInt(8);
            data.writeBytes("pssh");
            assertThrows(IOException.class,()->MediaVerifier.boxes(data,data.length()));
        }
    }

    @Test public void finalizeNonseekablePcmOnlyWithCompleteFrames() throws Exception {
        File file = temp.newFile();
        byte[] buffer = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(-1)
                .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
                .putShort((short)1).putShort((short)2).putInt(44100).putInt(176400)
                .putShort((short)4).putShort((short)16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(-1).array();
        Files.write(file.toPath(),buffer);
        MediaVerifier.finalizePcm(file);
        ByteBuffer fixed = ByteBuffer.wrap(Files.readAllBytes(file.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(120,fixed.getInt(4));
        assertEquals(84,fixed.getInt(40));
        Files.write(file.toPath(),Arrays.copyOf(buffer,127));
        assertThrows(IOException.class,()->MediaVerifier.finalizePcm(file));
    }
}
