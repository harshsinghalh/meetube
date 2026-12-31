package com.newtube.mobile.ui.aurora;

import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.activity.ComponentActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Arrays;

import static com.newtube.mobile.ui.aurora.ArtworkOptions.*;
import static com.newtube.mobile.ui.aurora.ArtworkScene.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ArtworkAndroidTest {
    private static View find(View root, String label) {
        if (root instanceof TextView text && label.contentEquals(text.getText())) return root;
        if (root instanceof ViewGroup group) {
            for (int i=0; i < group.getChildCount(); i++) {
                View result = find(group.getChildAt(i), label);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static void click(View root, String label) {
        View item = find(root, label);
        assertNotNull(label, item);
        if (item instanceof android.widget.CompoundButton button) {
            boolean before = button.isChecked();
            button.performClick();
            assertNotEquals(label, before, button.isChecked());
        } else {
            assertTrue(label, item.performClick());
        }
    }

    private static void capture(Bitmap frame, String name) throws IOException {
        String path = System.getenv("JOI_CAPTURES");
        if (path == null) return;
        try (FileOutputStream out = new FileOutputStream(new File(path, "aurora-" + name + ".png"))) {
            assertTrue(frame.compress(Bitmap.CompressFormat.PNG, 100, out));
        }
    }

    private static View layout(Dialog dialog, int width) {
        View root = dialog.findViewById(android.R.id.content);
        root.measure(View.MeasureSpec.EXACTLY | width, View.MeasureSpec.EXACTLY | 876);
        root.layout(0, 0, width, 876);
        return root;
    }

    @Test public void preferencesAndPerTrackOverridesSurviveReopen() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            var activity = host.get();
            ArtworkOptions options = new ArtworkOptions(activity);
            assertFalse(options.enabled);
            ArtworkSettings.show(activity, "seabird");
            Dialog dialog = ShadowDialog.getLatestDialog();
            View root = layout(dialog, 405);
            click(root, "Animate album covers");
            click(root, "Ocean");
            click(root, "Up to 120");
            click(root, "Follow the bass");
            assertNotNull(find(root, "Choose MP4"));
            options.read(trackKey("seabird"));
            assertTrue(options.enabled && options.reactive && options.video());
            assertEquals(Effect.OCEAN, options.effect);
            assertEquals(2, options.rate);
            // The second row is the override, not the global default.
            View secondRow = (View)find(root, "Default").getParent();
            click(secondRow, "Autumn");
            options.read(trackKey("seabird"));
            assertEquals(Effect.AUTUMN, options.effect);
            options.read(trackKey("other"));
            assertEquals(Effect.OCEAN, options.effect);
            for (String mode : new String[]{"Midnight","Sky","AMOLED"}) {
                click(root, mode);
                root = layout(dialog, 405);
                Bitmap frame = Bitmap.createBitmap(405,876,Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(frame));
                capture(frame, "settings-" + mode);
                assertTrue(find(root, "Done").getHeight() >= 48);
                frame.recycle();
            }
            click(root, "Done");
            assertFalse(dialog.isShowing());
            ArtworkSettings.show(activity, "seabird");
            dialog = ShadowDialog.getLatestDialog();
            root = layout(dialog, 320);
            assertTrue(find((View)find(root, "Default").getParent(), "Autumn").isSelected());
            click(root, "Reduce motion");
            options.read(trackKey("seabird"));
            assertFalse(options.motion());
            assertFalse(options.video());
            dialog.dismiss();
        }
    }

    @Test public void deterministicRendererReturnsToFirstFrameAndHasMotion() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        ArtworkOptions options = new ArtworkOptions(c);
        options.enabled = true;
        options.density = options.intensity = 100;
        ArtworkPreview preview = new ArtworkPreview(c,options);
        Bitmap first = Bitmap.createBitmap(480,300,Bitmap.Config.ARGB_8888);
        Bitmap last = Bitmap.createBitmap(480,300,Bitmap.Config.ARGB_8888);
        Canvas start = new Canvas(first), end = new Canvas(last);
        for (Effect effect : new Effect[]{Effect.AUTUMN, Effect.OCEAN}) {
            options.effect = effect;
            preview.refresh();
            preview.render(start,480,300,Tier.ULTRA,0);
            preview.render(end,480,300,Tier.ULTRA,2.7f);
            assertFalse(effect.name(), first.sameAs(last));
            capture(last, "illustration-" + effect.name());
            String frames = System.getenv("AURORA_FRAMES");
            if (frames != null && !frames.isEmpty()) exportLoop(preview, effect, new File(frames));
            preview.render(end,480,300,Tier.ULTRA,TAU);
            int mismatch = 0;
            for (int y=0; y < 300; y+=2) for (int x=0; x < 480; x+=2)
                if (first.getPixel(x,y) != last.getPixel(x,y)) mismatch++;
            assertTrue("seam differences " + mismatch, mismatch < 48);
            preview.render(start,480,300,Tier.STATIC,0);
            preview.render(end,480,300,Tier.STATIC,TAU/2);
            assertTrue(first.sameAs(last));
        }
        first.recycle();
        last.recycle();
    }

    /** Opt-in, unedited big-endian ARGB frames at explicit phases. A FIFO avoids large raw files. */
    private static void exportLoop(ArtworkPreview preview, Effect effect, File directory) throws IOException {
        final int width = 640, height = 400, count = (int) (LOOP_MS * 30 / 1000);
        Bitmap frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        int[] pixels = new int[width * height];
        byte[] raw = new byte[4 * width * height];
        java.nio.IntBuffer words = java.nio.ByteBuffer.wrap(raw).asIntBuffer();
        File file = new File(directory, effect.name().toLowerCase(java.util.Locale.ROOT) + ".argb");
        try (FileOutputStream output = new FileOutputStream(file)) {
            for (int i = 0; i < count; i++) {
                preview.render(canvas, width, height, Tier.ULTRA, i * TAU / count);
                frame.getPixels(pixels, 0, width, 0, 0, width, height);
                words.clear();
                words.put(pixels);
                output.write(raw);
            }
        } finally {
            frame.recycle();
        }
    }

    @Test public void localCopiesAreBoundedContentAddressedAndPruned() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        var prefs = new ArtworkOptions(c).prefs;
        ArtworkStore store = new ArtworkStore(c, prefs);
        byte[] bytes = new byte[64];
        Arrays.fill(bytes, (byte) 42);
        String key = ArtworkStore.copy(new ByteArrayInputStream(bytes),null,null);
        assertEquals(43,key.length());
        assertEquals(key,ArtworkStore.copy(new ByteArrayInputStream(bytes),null,null));
        assertThrows(IOException.class, () -> ArtworkStore.copy(new ByteArrayInputStream(new byte[12]),null,null));
        var signal = new android.os.CancellationSignal();
        signal.cancel();
        assertThrows(android.os.OperationCanceledException.class,
                () -> ArtworkStore.copy(new ByteArrayInputStream(bytes),null,signal));
        File dir = new File(c.getCacheDir(),"mee-motion-v1");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        File old = new File(dir, key + ".mp4");
        File latest = new File(dir, trackKey("latest") + ".mp4");
        File partial = new File(dir, "import.part");
        assertTrue(partial.createNewFile());
        try (var a = new RandomAccessFile(old,"rw"); var b = new RandomAccessFile(latest,"rw")) {
            a.setLength(ArtworkStore.MAX_CLIP);
            b.setLength(1024);
        }
        assertTrue(old.setLastModified(1_700_000_000_000L));
        prefs.edit().putString(MOVIE + "1",key).putString(MOVIE + "2",trackKey("latest"))
                .putString(MOVIE + "3",trackKey("latest")).putInt(CACHE, 32).commit();
        assertEquals(1024, store.prune());
        assertFalse(old.exists());
        assertFalse(partial.exists());
        assertFalse(prefs.contains(MOVIE + "1"));
        assertTrue(prefs.contains(MOVIE + "2"));
        assertTrue(latest.isFile());
        prefs.edit().remove(MOVIE + "2").commit();
        assertEquals(1024, store.prune());
        prefs.edit().remove(MOVIE + "3").commit();
        assertEquals(0, store.prune());
        assertFalse(latest.exists());
    }

    /** Records host-side native Canvas draw cost only. No device FPS inference. */
    @Test public void rendererDrawCost() {
        Context c = RuntimeEnvironment.getApplication();
        ArtworkOptions options = new ArtworkOptions(c);
        options.enabled = true;
        options.density = options.intensity = 100;
        ArtworkPreview preview = new ArtworkPreview(c,options);
        Bitmap buffer = Bitmap.createBitmap(405,522,Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(buffer);
        for (Effect effect : new Effect[]{Effect.AUTUMN, Effect.OCEAN}) {
            options.effect = effect;
            preview.refresh();
            long[] times = new long[240];
            for (int i=-24; i<times.length; i++) {
                float phase = TAU * Math.max(0,i) / times.length;
                long start = System.nanoTime();
                preview.render(canvas,405,522,Tier.ULTRA,phase);
                if (i >= 0) times[i] = System.nanoTime() - start;
            }
            Arrays.sort(times);
            System.out.printf(java.util.Locale.ROOT, "AURORA_HOST_CANVAS effect=%s width=405 height=522 n=%d median_us=%d p95_us=%d p99_us=%d%n",
                    effect,times.length,times[119]/1000,times[227]/1000,times[237]/1000);
        }
        buffer.recycle();
    }

    /** Only original, programmatically drawn fixtures cross into playback tests. */
    public static Bitmap illustration(boolean ocean) { return ArtworkPreview.illustration(ocean); }
}
