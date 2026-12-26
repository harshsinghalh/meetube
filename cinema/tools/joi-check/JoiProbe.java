package check;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;

/** A disposable emulator, no account or remote music required. Uses the installed release. */
public final class JoiProbe extends Instrumentation {
    private static final String APP = "io.github.harshsinghalh.meetube.lighting";
    private static final String PACKAGE = "com.newtube.mobile.ui.";
    private static final String TAG = "JoiCheck";

    private String stage;

    @Override public void onCreate(Bundle args) {
        stage = args == null ? "all" : args.getString("stage","all");
        super.onCreate(args);
        start();
    }

    private Uri sample(boolean audio) throws Exception {
        ContentValues v = new ContentValues();
        String name = audio ? "Chime.wav" : "Dusk.png";
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, audio ? "audio/wav" : "image/png");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, audio ? "Music/Joi" : "Pictures/Joi");
        var resolver = getTargetContext().getContentResolver();
        Uri uri = resolver.insert(audio ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        try (InputStream in = getContext().getAssets().open(name);
             OutputStream out = resolver.openOutputStream(uri)) {
            byte[] buffer = new byte[16384];
            for (int n; (n = in.read(buffer)) > 0;) out.write(buffer,0,n);
        }
        return uri;
    }

    private void prepare(Context c) throws Exception {
        String local = "local:" + sample(true).getLastPathSegment();
        String image = sample(false).toString();
        JSONObject song = new JSONObject().put("v",local).put("t","Chime").put("a","Studio").put("art",image);
        JSONObject playlist = new JSONObject().put("id","joi").put("name","Night drive")
                .put("songs",new JSONArray().put(song));
        JSONObject library = new JSONObject().put("playlists",new JSONArray().put(playlist));
        var prefs = c.getSharedPreferences("meetune",0);
        if (prefs.contains("local_library") && !prefs.getBoolean("joitest_fixture",false))
            throw new AssertionError("Use a fresh emulator");
        prefs.edit().putBoolean("joitest_fixture",true).putString("local_library",library.toString()).commit();
        var open = c.getClassLoader().loadClass(PACKAGE+"meetune.MeeTune")
                .getDeclaredMethod("openOnReturn",String.class);
        open.setAccessible(true);
        open.invoke(null,"meetune:local:joi");
    }

    private static View find(View v, String description) {
        if (!v.isShown()) return null;
        if (description.equals(v.getContentDescription()) && v.isClickable()) return v;
        if (v instanceof android.widget.TextView && description.contentEquals(((android.widget.TextView)v).getText())) {
            View button = v;
            while (!button.isClickable() && button.getParent() instanceof View) button = (View)button.getParent();
            if (button.isClickable()) return button;
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = group.getChildCount()-1; i>=0; i--) {
                View found = find(group.getChildAt(i),description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void tap(Activity a, String description) {
        Log.i(TAG, "Waiting for " + description);
        long end = SystemClock.elapsedRealtime() + 120000;
        boolean[] result = {false};
        while (SystemClock.elapsedRealtime() < end) {
            runOnMainSync(() -> {
                View target = find(a.getWindow().getDecorView(),description);
                if (target != null && target.getWidth() > 0) result[0] = target.performClick();
            });
            if (result[0]) return;
            SystemClock.sleep(250);
        }
        throw new AssertionError("Control unavailable: "+description);
    }

    private void capture(String name) throws Exception {
        Log.i(TAG, "Capturing " + name);
        SystemClock.sleep(1400);
        Bitmap frame = getUiAutomation().takeScreenshot();
        if (frame == null) throw new AssertionError("No frame");
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name + ".png");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Check");
        var resolver = getTargetContext().getContentResolver();
        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (!frame.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new AssertionError("Capture failed");
        } finally { frame.recycle(); }
    }

    private void visible(String label, boolean click) {
        long until = SystemClock.elapsedRealtime()+120000;
        while (SystemClock.elapsedRealtime()<until) {
            var root = getUiAutomation().getRootInActiveWindow();
            if (root != null && APP.contentEquals(root.getPackageName())) {
                for (var node : root.findAccessibilityNodeInfosByText(label)) {
                    if (node.getText() == null || !label.contentEquals(node.getText())) continue;
                    if (!click) return;
                    while (node != null && !node.isClickable()) node = node.getParent();
                    if (node != null && node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return;
                }
            }
            SystemClock.sleep(600);
        }
        throw new AssertionError("Not visible: " + label);
    }

    private void mode(Activity music) throws Exception {
        Log.i(TAG, "Opening AETHER preferences in MeeTune");
        var settings = music.getClass().getDeclaredMethod("aetherSettings");
        settings.setAccessible(true);
        runOnMainSync(() -> {
            try { settings.invoke(music); }
            catch (Exception e) { throw new AssertionError(e); }
        });
        visible("Use AETHER",false);
        capture("mode-settings");
        ActivityMonitor unexpected = addMonitor("app.aether.MainActivity",null,true);
        tap(music,"Use AETHER");
        visible("A private room for music",false);
        capture("aether");
        boolean[] present = {false};
        runOnMainSync(() -> {
            View pane = music.getWindow().getDecorView().findViewWithTag("meetune.aether");
            present[0] = pane != null && pane.isShown() && music.hasWindowFocus();
        });
        if (!present[0] || unexpected.getHits()!=0) throw new AssertionError("AETHER left MeeTune");
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        visible("Use AETHER",false);
        capture("mode-restored");
        removeMonitor(unexpected);
    }

    private void verifyScreen(Activity music, String component, String text, String name) throws Exception {
        Intent intent = new Intent().setClassName(APP,component).putExtra("lighting.intro",false);
        runOnMainSync(() -> music.startActivity(intent));
        long until=SystemClock.elapsedRealtime()+120000;
        while (SystemClock.elapsedRealtime()<until) {
            SystemClock.sleep(350);
            var tree=getUiAutomation().getRootInActiveWindow();
            if (tree==null || !APP.contentEquals(tree.getPackageName())
                    || tree.findAccessibilityNodeInfosByText(text).isEmpty()) continue;
            capture(name);
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(800);
            return;
        }
        capture(name+"-error");
        throw new AssertionError("Missing "+text+" in "+component);
    }

    private void openOtt(Activity source) throws Exception {
        // Launch through the same router as a tap. A separate process has its own view tree.
        var launch = source.getClassLoader().loadClass("com.newtube.mobile.ott.MyOttActivity")
                .getMethod("open",Context.class);
        runOnMainSync(() -> {
            try { launch.invoke(null,source); }
            catch (Exception e) { throw new AssertionError(e); }
        });
        for (int attempt = 0; attempt < 240; attempt++) {
            SystemClock.sleep(400);
            var root = getUiAutomation().getRootInActiveWindow();
            if (root == null || !APP.contentEquals(root.getPackageName())) continue;
            var found = root.findAccessibilityNodeInfosByText("Continue as Guest");
            if (found.isEmpty()) continue;
            var button = found.get(0);
            while (button != null && !button.isClickable()) button = button.getParent();
            if (button == null) continue;
            SystemClock.sleep(1200);
            capture("ott-welcome");
            if (!button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                throw new AssertionError("Guest action failed");
            SystemClock.sleep(2000);
            capture("ott-profile");
            var next = getUiAutomation().getRootInActiveWindow();
            if (next == null || !APP.contentEquals(next.getPackageName())
                    || !next.findAccessibilityNodeInfosByText("Continue as Guest").isEmpty())
                throw new AssertionError("Guest action did not navigate");
            return;
        }
        throw new AssertionError("Embedded My OTT did not open");
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if (!Build.HARDWARE.contains("ranchu") && !Build.HARDWARE.contains("goldfish"))
                throw new AssertionError("Emulator only");
            Context c = getTargetContext();
            Log.i(TAG, "Starting " + stage);
            boolean play = stage.equals("play") || stage.equals("all");
            if (play || stage.equals("editor")) prepare(c);
            ActivityMonitor monitor = addMonitor(PACKAGE+"playback.MobilePlaybackActivity",null,false);
            Activity music = startActivitySync(new Intent().setClassName(APP,PACKAGE+"meetune.MeeTuneActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (stage.equals("mode")) mode(music);
            if (stage.equals("studio")) verifyScreen(music,"com.euthopiar.StudioActivity","Customize My OTT","studio");
            if (stage.equals("ott")) openOtt(music);
            if (stage.equals("editor") || stage.equals("all")) {
                visible("Joi editor",false);
                capture("album");
                tap(music,"Joi editor");
                visible("Cancel",false);
                capture("editor");
                visible("Cancel",true);
            }
            if (!play) {
                result.putString("outcome","PASS " + stage);
                finish(Activity.RESULT_OK,result);
                return;
            }
            tap(music,"Play");
            Activity player = waitForMonitorWithTimeout(monitor,120000);
            if (player == null) throw new AssertionError("Player did not open");
            SystemClock.sleep(3000);
            capture("artwork");
            long[] pos = {0};
            var get = player.getClass().getMethod("getPositionMs");
            for (int retry=0; retry<120 && pos[0]<=0; retry++) {
                SystemClock.sleep(500);
                runOnMainSync(() -> {
                    try { pos[0] = (long)get.invoke(player); }
                    catch (Exception e) { throw new AssertionError(e); }
                });
            }
            if (pos[0] <= 0) throw new AssertionError("Local audio did not advance");
            for (int i=0; i<5; i++) { tap(player,"Pause"); tap(player,"Play"); }
            tap(player,"Open Now Playing");
            capture("player");
            for (int i=0; i<5; i++) {
                tap(player,"Lyrics");
                if (i==0) capture("lyrics");
                SystemClock.sleep(300);
                tap(player,"Lyrics");
                SystemClock.sleep(300);
            }
            tap(player,"Up next");
            capture("queue");
            tap(player,"Up next");
            tap(player,"Show artwork");
            capture("restored");
            tap(player,"Back");
            capture("mini");
            if (stage.equals("all")) {
                mode(music);
                verifyScreen(music,"com.euthopiar.StudioActivity","Customize My OTT","studio");
                openOtt(music);
            }
            result.putString("outcome","PASS Joi playback " + pos[0]);
        } catch (Throwable t) {
            Log.e(TAG,"Joi instrumentation failed",t);
            try { capture("failed-" + stage); } catch (Exception ignored) {}
            result.putString("outcome","FAIL " + t);
        }
        finish(Activity.RESULT_OK, result);
    }
}
