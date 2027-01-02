package com.newtube.mobile.meesave;

import android.app.Application;
import android.content.ComponentName;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowContentResolver;

import java.io.File;
import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.newtube.mobile.meesave.CobaltProviderTest.*;
import static com.newtube.mobile.meesave.MeeSave.State;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Production queue and MediaFiles, with a scoped-storage test provider and a controlled service owner.
 * Calls never leave the process. The foreground-service OS handoff still needs device coverage. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, manifest=Config.NONE, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SaveCoordinatorTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private static final String LINK = "https://www.instagram.com/p/fixture/";
    private Context context;
    private File journal, shared;
    private volatile int launches;
    private volatile boolean finished;
    private List<MeeSave.Job> latest = Collections.emptyList();
    private final MeeSave.Listener listener = jobs -> latest=jobs;

    private final MeeSave.Foreground foreground = new MeeSave.Foreground() {
        @Override public void progress(String id, State stage, long bytes, long total) {}
        @Override public void finish(int startId) { finished=true; }
    };

    @Before public void setup() {
        context = new ContextWrapper(RuntimeEnvironment.getApplication()) {
            @Override public File getNoBackupFilesDir() { return temp.getRoot(); }
            @Override public ComponentName startForegroundService(Intent intent) {
                launches++;
                return intent.getComponent();
            }
        };
        journal = new File(temp.getRoot(),"meesave");
        shared = new File(temp.getRoot(),"published");
    }

    private static void until(BooleanSupplier ready) throws Exception {
        // Robolectric can freeze the instrumented clock while worker threads use real time.
        int remaining = 4500;
        while (!ready.getAsBoolean()) {
            if (--remaining == 0) fail("Timed out waiting for queue");
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(10);
        }
    }

    private static String command(Consumer<Consumer<String>> action) throws Exception {
        CompletableFuture<String> result = new CompletableFuture<>();
        action.accept(result::complete);
        until(result::isDone);
        return result.get();
    }

    @Test public void blankKeyResaveBindsToExactInstanceAndAllowsRemoval() throws Exception {
        SaveStore initial = new SaveStore(journal);
        initial.load();
        initial.configure(ROOT.toString(), "opaque-ciphertext");
        MeeSave q = new MeeSave(context,(url,key) -> { throw new AssertionError("Unexpected probe"); });
        assertNull(command(cb -> q.configure(ROOT.toString(),"",true,cb)));
        initial.load();
        assertEquals("opaque-ciphertext", initial.wrapped);
        assertTrue(q.hasKey());
        assertNull(command(cb -> q.configure("https://other.example/","",true,cb)));
        initial.load();
        assertEquals("", initial.wrapped);
        assertFalse(q.hasKey());
        initial.configure(ROOT.toString(),"opaque-ciphertext");
        MeeSave other = new MeeSave(context,(url,key) -> { throw new AssertionError("Unexpected probe"); });
        assertNull(command(cb -> other.configure(ROOT.toString(),"",false,cb)));
        initial.load();
        assertEquals("", initial.wrapped);
    }

    @Test public void admissionRecoveryAndCancellationDoNotLeakToAChangedInstance() throws Exception {
        MeeSave.ProviderFactory closed = (url,key) -> { throw new AssertionError("Unexpected request"); };
        MeeSave q = new MeeSave(context,closed);
        q.observe(listener);
        assertNotNull(command(cb -> q.enqueue(LINK,null,"",cb)));
        assertEquals(0,launches);
        assertNull(command(cb -> q.configure(ROOT.toString(),"",cb)));
        assertNull(command(cb -> q.enqueue(LINK,null,"sample",cb)));
        assertEquals(1,launches);
        assertEquals(State.QUEUED,latest.get(0).state);
        String id = latest.get(0).id;
        assertNotNull(command(cb -> q.enqueue(LINK,null,"duplicate",cb)));
        assertNotNull(command(cb -> q.configure("https://other.example/","",cb)));
        q.remove(listener);

        // Simulate a new owner opening the durable state left before service attachment.
        MeeSave recovered = new MeeSave(context,closed);
        recovered.observe(listener);
        until(() -> latest.get(0).state == State.PAUSED);
        assertEquals(1,launches);
        assertEquals(ROOT.toString(),recovered.endpoint());
        assertNull(command(cb -> recovered.configure("https://other.example/","",cb)));
        assertNotNull(command(cb -> recovered.resume(id,cb)));
        assertEquals(1,launches);
        assertNull(command(cb -> recovered.configure(ROOT.toString(),"",cb)));
        assertNull(command(cb -> recovered.resume(id,cb)));
        assertEquals(2,launches);
        assertNull(command(cb -> recovered.pause(id,cb)));
        assertEquals(State.PAUSED,latest.get(0).state);
        assertNull(command(cb -> recovered.cancel(id,cb)));
        assertEquals(State.CANCELLED,latest.get(0).state);
        assertNull(command(cb -> recovered.forget(id,cb)));
        assertTrue(latest.isEmpty());
        recovered.remove(listener);
    }

    @Test public void successfulTransferIndexesRealBytesAndOwnerCanDelete() throws Exception {
        TestMediaStore media = new TestMediaStore();
        registerMedia(media);
        byte[] payload = SaveTransferTest.fixture();
        MeeSave q = new MeeSave(context,(url,key) -> client(req -> {
            if (req.url().equals(MEDIA)) return response(req,200,"image/png",payload).build();
            return json(req,200,req.method().equals("GET") ? HEALTH : SaveTransferTest.TUNNEL);
        }));
        q.observe(listener);
        assertNull(command(cb -> q.configure(ROOT.toString(),"",cb)));
        String health = command(q::health);
        assertTrue(health.startsWith("Online · "));
        assertTrue(health.contains("Access is checked on Save."));
        assertNull(command(cb -> q.enqueue(LINK,new JSONObject(),"owned",cb)));
        q.attach(foreground,1,null);
        until(() -> finished && !latest.isEmpty() && latest.get(0).state != State.QUEUED);
        shadowOf(Looper.getMainLooper()).idle();
        MeeSave.Job job = latest.get(0);
        assertEquals(job.error,State.COMPLETED,job.state);
        assertEquals(0,media.pending);
        assertEquals(media.item,job.uri);
        assertEquals("image/png",job.mime);
        assertEquals("owned.png",job.name);
        assertArrayEquals(payload,Files.readAllBytes(shared.toPath()));
        assertFalse(new File(journal,job.id+".part").exists());

        // Published data survives queue reconstruction and explicit deletion removes both.
        q.remove(listener);
        SaveStore restored = new SaveStore(journal);
        restored.load();
        assertEquals(State.COMPLETED,restored.get(job.id).state);
        assertEquals("",restored.get(job.id).source);
        assertNull(command(cb -> q.delete(job.id,cb)));
        assertFalse(shared.exists());
        restored.load();
        assertTrue(restored.all().isEmpty());
    }

    @Test public void recoversBothSidesOfPublicationCommitBoundary() throws Exception {
        for (int pending : new int[]{0,1}) {
            TestMediaStore media = new TestMediaStore();
            media.pending = pending;
            Files.write(shared.toPath(),new byte[10]);
            registerMedia(media);
            SaveStore prior = new SaveStore(journal);
            prior.load();
            SaveStore.Row row = SaveTransferTest.row();
            row.state = State.VERIFYING;
            row.uri = media.item;
            prior.change(prior.all().isEmpty() ? null : prior.all().get(0).id,Collections.singletonList(row));
            latest = Collections.emptyList();
            MeeSave q = new MeeSave(context,(url,key)-> { throw new AssertionError("No auto restart"); });
            q.observe(listener);
            until(()->!latest.isEmpty());
            assertEquals(pending==1 ? State.PAUSED : State.COMPLETED,latest.get(0).state);
            assertEquals(pending==0,shared.exists());
            q.remove(listener);
        }
    }

    private void registerMedia(TestMediaStore media) {
        android.content.pm.ProviderInfo info = new android.content.pm.ProviderInfo();
        info.authority = "media";
        info.exported = true;
        media.attachInfo(context, info);
        ShadowContentResolver.registerProviderInternal(info.authority, media);
    }

    private class TestMediaStore extends ContentProvider {
        final Uri item = Uri.parse("content://media/external_primary/images/media/3");
        volatile int pending;
        public boolean onCreate() { return true; }
        public Uri insert(Uri uri, ContentValues values) {
            pending = values.getAsInteger(MediaStore.MediaColumns.IS_PENDING);
            return item;
        }
        public Cursor query(Uri uri, String[] projection, String where, String[] args, String order) {
            MatrixCursor cursor = new MatrixCursor(projection);
            if (shared.exists())
                cursor.addRow(new Object[]{pending,context.getPackageName(),MediaFiles.folder("image/png")});
            return cursor;
        }
        public int update(Uri uri,ContentValues values,String where,String[] args) {
            pending = values.getAsInteger(MediaStore.MediaColumns.IS_PENDING);
            return 1;
        }
        public int delete(Uri uri,String where,String[] args) { return shared.delete() ? 1 : 0; }
        public String getType(Uri uri) { return "image/png"; }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            return ParcelFileDescriptor.open(shared,ParcelFileDescriptor.MODE_CREATE |
                    ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_TRUNCATE);
        }
    }
}
