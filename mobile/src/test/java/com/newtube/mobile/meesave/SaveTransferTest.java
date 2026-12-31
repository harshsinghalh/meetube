package com.newtube.mobile.meesave;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.newtube.mobile.meesave.CobaltProviderTest.*;
import static com.newtube.mobile.meesave.MeeSave.State;
import static org.junit.Assert.*;

/** End-to-end through parser, provider, downloader, verified publication handoff.
 * Native PNG bytes are generated for the test. No external network or service. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SaveTransferTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    static final String TUNNEL = "{\"status\":\"tunnel\",\"url\":\""+MEDIA+"\",\"filename\":\"../../fixture.mp4\"}";
    static final String PICKER = "{\"status\":\"picker\",\"picker\":[{\"type\":\"photo\",\"url\":\""
            +MEDIA+"\"},{\"type\":\"video\",\"url\":\""+MEDIA+"\"}]}";

    static SaveStore.Row row() {
        SaveStore.Row row = new SaveStore.Row();
        row.endpoint = ROOT.toString();
        row.source = "https://www.instagram.com/p/fixture/";
        row.platform = "instagram";
        return row;
    }

    static byte[] fixture() {
        Bitmap image = Bitmap.createBitmap(9,7,Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.BLUE);
        image.setPixel(3,2,Color.RED);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
        image.recycle();
        return out.toByteArray();
    }

    private static class Recorder implements SaveTransfer.Stages {
        List<State> phases = new ArrayList<>();
        List<String> choices;
        File file;
        String name, mime;
        long received;
        public void phase(State state) { phases.add(state); }
        public void selection(List<String> labels) { choices = labels; }
        public void progress(long bytes, long total) { received = bytes; }
        public void verified(File data, String title, String type) {
            file = data;
            name = title;
            mime = type;
        }
    }

    @Test public void expiresOnceThenInspectsBytesBeforePublication() throws Exception {
        byte[] owned = fixture();
        AtomicInteger resolves = new AtomicInteger(), fetches = new AtomicInteger();
        DownloadProvider provider = client(req -> {
            if (req.url().equals(MEDIA)) return response(req,fetches.incrementAndGet()==1 ? 410 : 200,
                    "application/octet-stream",owned).build();
            if (req.method().equals("POST")) {
                resolves.incrementAndGet();
                return json(req,200,TUNNEL);
            }
            return json(req,200,HEALTH);
        });
        Recorder stages = new Recorder();
        new SaveTransfer(row(),provider,temp.getRoot(),stages).run();
        assertEquals(2,resolves.get());
        assertEquals(2,fetches.get());
        assertEquals(Arrays.asList(State.RESOLVING,State.DOWNLOADING,State.RESOLVING,
                State.DOWNLOADING,State.VERIFYING),stages.phases);
        assertEquals("image/png",stages.mime);
        assertEquals("fixture.png",stages.name);
        assertEquals(owned.length,stages.received);
        assertArrayEquals(owned,Files.readAllBytes(stages.file.toPath()));
    }

    @Test public void expiredLinksCannotCauseAnUnboundedRetry() {
        AtomicInteger fetches = new AtomicInteger();
        DownloadProvider provider = client(req -> {
            if (req.url().equals(MEDIA)) {
                fetches.incrementAndGet();
                return response(req,410,"application/octet-stream",new byte[0]).build();
            }
            return json(req,200,req.method().equals("GET") ? HEALTH : TUNNEL);
        });
        Recorder stages = new Recorder();
        assertThrows(CobaltProtocol.Problem.class,()->new SaveTransfer(row(),provider,temp.getRoot(),stages).run());
        assertNull(stages.file);
        assertEquals(2,fetches.get());
    }

    @Test public void unadvertisedServicesNeverReceiveTheLink() {
        DownloadProvider provider = client(req -> {
            assertEquals("GET",req.method());
            return json(req,200,HEALTH.replace("instagram","disabled"));
        });
        Recorder stages = new Recorder();
        assertThrows(CobaltProtocol.Problem.class,()->new SaveTransfer(row(),provider,temp.getRoot(),stages).run());
        assertTrue(stages.phases.isEmpty());
    }

    @Test public void aPickerMustBeSelectedAndRevalidatedBeforeDownloading() throws Exception {
        SaveStore.Row row = row();
        byte[] image = fixture();
        DownloadProvider provider = client(req -> {
            if (req.url().equals(MEDIA)) return response(req,200,"image/png",image).build();
            return json(req,200,req.method().equals("GET") ? HEALTH : PICKER);
        });
        Recorder stages = new Recorder();
        new SaveTransfer(row,provider,temp.getRoot(),stages).run();
        assertEquals(Arrays.asList("photo","video"),stages.choices);
        assertNull(stages.file);
        row.choices = stages.choices;
        row.state = State.AWAITING_SELECTION;
        SaveStore.Row selected = MeeSave.selection(row,new int[]{0}).get(0);
        new SaveTransfer(selected,provider,temp.getRoot(),stages).run();
        assertEquals("instagram 1.png",stages.name);
        selected.choices = Collections.singletonList("photo");
        assertThrows(CobaltProtocol.Problem.class,()->new SaveTransfer(selected,provider,temp.getRoot(),stages).run());
    }

    @Test public void invalidPayloadAndMismatchedPickerDoNotReachPublication() throws Exception {
        for (byte[] payload : new byte[][]{new byte[4096],fixture()}) {
            SaveStore.Row row = row();
            row.options = new JSONObject().put("downloadMode","audio").toString();
            Recorder stages = new Recorder();
            DownloadProvider provider = client(req -> {
                if (req.url().equals(MEDIA)) return response(req,200,"audio/mpeg",payload).build();
                return json(req,200,req.method().equals("GET") ? HEALTH : TUNNEL);
            });
            assertThrows(CobaltProtocol.Problem.class,()->new SaveTransfer(row,provider,temp.getRoot(),stages).run());
            assertNull(stages.file);
        }
    }

    @Test public void cancelledBeforeStartingNeverContactsProvider() {
        DownloadProvider provider = client(req -> { throw new AssertionError("Cancelled job made a request"); });
        SaveTransfer transfer = new SaveTransfer(row(),provider,temp.getRoot(),new Recorder());
        transfer.cancel();
        assertThrows(InterruptedIOException.class,transfer::run);
    }

    @Test public void refusesUnrequestedProcessingBeforeFetchingMedia() throws Exception {
        var plan = new JSONObject().put("status","local-processing").put("type","merge")
                .put("output",new JSONObject().put("type","video/mp4").put("filename","test.mp4"))
                .put("tunnel",new org.json.JSONArray().put(MEDIA.toString()).put(MEDIA.toString()));
        DownloadProvider provider = client(req -> {
            if (req.url().equals(MEDIA)) throw new AssertionError("Downloaded an unrequested track");
            return json(req, 200, req.method().equals("GET") ? HEALTH : plan.toString());
        });
        var stages = new Recorder();
        var failure = assertThrows(CobaltProtocol.Problem.class,
                () -> new SaveTransfer(row(),provider,temp.getRoot(),stages).run());
        assertTrue(failure.getMessage().contains("requires local processing"));
        assertFalse(stages.phases.contains(State.DOWNLOADING));
    }
}
