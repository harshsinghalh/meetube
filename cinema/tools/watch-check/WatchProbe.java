package check;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Runs against the installed release without rebuilding it or enabling debug mode.
 * Only for disposable emulators. Uses the watch page's normal local playback path. */
public final class WatchProbe extends Instrumentation {
    private static final String TAG = "LightingCheck";
    private static final String APP = "io.github.harshsinghalh.meetube.lighting";
    private Activity watch;
    private String phase;
    private ClassLoader loader;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase = args.getString("phase", "upgrade");
        start();
    }

    private Class<?> type(String name) throws Exception {
        return Class.forName(name, true, loader);
    }

    private void ui(Runnable action) {
        Throwable[] error = {null};
        runOnMainSync(() -> {
            try { action.run(); } catch (Throwable t) { error[0] = t; }
        });
        if (error[0] != null) throw new AssertionError(error[0]);
    }

    private Object player(String method, Object... args) {
        try {
            Class<?>[] params = new Class<?>[args.length];
            if (args.length != 0) params[0] = args[0] instanceof Boolean ? boolean.class
                    : args[0] instanceof Integer ? int.class : long.class;
            return watch.getClass().getMethod(method, params).invoke(watch, args);
        } catch (Exception e) { throw new AssertionError(e); }
    }

    private void open(Context app, boolean clip) throws Exception {
        File file = File.createTempFile("lighting-", ".mp4", app.getCacheDir());
        try (InputStream in = clip ? app.getResources().openRawResource(
                app.getResources().getIdentifier("tide","raw",APP)) : getContext().getAssets().open("pattern.mp4");
             OutputStream out = new FileOutputStream(file)) {
            byte[] buffer = new byte[16384];
            for (int n; (n = in.read(buffer)) > 0;) out.write(buffer,0,n);
        }
        Class<?> video = type("com.liskovsoft.smartyoutubetv2.common.app.models.data.Video");
        Class<?> presenter = type("com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter");
        Object item = video.getMethod("from",String.class).invoke(null,"cinema_test");
        video.getField("title").set(item, clip ? "Afterglow" : "Edge pattern");
        video.getField("localUri").set(item,Uri.fromFile(file).toString());
        ui(() -> {
            try {
                Object instance = presenter.getMethod("instance",Context.class).invoke(null,app);
                presenter.getMethod("onNewVideo",video).invoke(instance,item);
            } catch (Exception e) { throw new AssertionError(e); }
        });
        watch = startActivitySync(new Intent().setClassName(APP,
                "com.newtube.mobile.ui.playback.MobilePlaybackActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ui(() -> {
            watch.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            player("setResizeMode",0);
            player("setPlayWhenReady",true);
            player("showControls",false);
        });
    }

    private static int step(int a, int b) {
        return Math.max(Math.abs(Color.red(a)-Color.red(b)), Math.max(
                Math.abs(Color.blue(a)-Color.blue(b)), Math.abs(Color.green(a)-Color.green(b))));
    }

    private void save(Bitmap b, String name) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME,phase+"-"+name+".png");
        v.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Lighting");
        var resolver = getTargetContext().getContentResolver();
        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (!b.compress(Bitmap.CompressFormat.PNG,100,out)) throw new AssertionError("screenshot failed");
        }
    }

    // Look for light on both sides, opposite colours, then measure the largest
    // adjacent-row step in three columns of each margin. Skip system bars.
    private void inspect(String name, boolean old) throws Exception {
        int hits = 0;
        long deadline = SystemClock.elapsedRealtime()+25000;
        long[] pos = {0};
        while (hits < 4 && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(260);
            ui(() -> {
                pos[0] = (long)player("getPositionMs");
                player("showControls",false);
            });
            Bitmap b = getUiAutomation().takeScreenshot();
            if (b == null) continue;
            try {
                int w = b.getWidth(), h = b.getHeight(), margin = (w-h*16/9)/2;
                if (margin < 30) continue;
                int left = b.getPixel(margin*9/10,h*2/5), right = b.getPixel(w-1-margin*9/10,h*2/5);
                if (Color.red(left)-Color.blue(left)<50 || Color.blue(right)-Color.red(right)<50) continue;
                int[] max = new int[2];
                for (int side = 0; side < 2; side++) {
                    for (int part : new int[]{2,5,9}) {
                        int x = margin*part/10;
                        if (side == 1) x = w-1-x;
                        for (int y = h/10; y < h*9/10; y++) {
                            max[side] = Math.max(max[side],step(b.getPixel(x,y),b.getPixel(x,y-1)));
                        }
                    }
                }
                Log.i(TAG,phase+" "+name+" t="+pos[0]+" left="+max[0]+" right="+max[1]);
                if (hits == 0) save(b,name);
                if (old ? Math.min(max[0],max[1]) >= 100 : Math.max(max[0],max[1]) <= 9) hits++;
            } finally { b.recycle(); }
        }
        if (hits < 4) throw new AssertionError("Insufficient matching frames at "+name+" t="+pos[0]);
    }

    private void motion() throws Exception {
        long[] pos = {0};
        boolean first = false, second = false;
        long deadline = SystemClock.elapsedRealtime()+35000;
        while (!second && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(300);
            ui(() -> {
                pos[0] = (long)player("getPositionMs");
                player("showControls",false);
            });
            Bitmap b = getUiAutomation().takeScreenshot();
            if (b == null) continue;
            try {
                int w=b.getWidth(), h=b.getHeight(), m=(w-h*16/9)/2;
                if (m<30) continue;
                int a=b.getPixel(m*9/10,h/4), c=b.getPixel(w-1-m*9/10,h/4);
                int l=Color.red(a)-Color.green(a), r=Color.red(c)-Color.green(c);
                Log.i(TAG,"motion t="+pos[0]+" L="+l+" R="+r);
                if (!first && pos[0]>500 && pos[0]<5500 && l>18 && r< -18) {
                    save(b,"pink-left");
                    first=true;
                }
                if (first && pos[0]>6500 && pos[0]<10300 && l< -18 && r>18) {
                    save(b,"blue-left");
                    second=true;
                }
            } finally { b.recycle(); }
        }
        if (!second) throw new AssertionError("Missed colour reversal");
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context app = getTargetContext();
            if (!APP.equals(app.getPackageName()) || !("ranchu".equals(Build.HARDWARE)
                    || "goldfish".equals(Build.HARDWARE))) throw new AssertionError("Emulator only");
            loader = app.getClassLoader();
            boolean old = phase.equals("before"), clip = phase.equals("motion");
            var prefs = app.getSharedPreferences("meetube_cinema",0);
            if (old) prefs.edit().putBoolean("segments",true).putBoolean("individual_leds",true).commit();
            if (!prefs.getBoolean("individual_leds",false)) throw new AssertionError("Lost LED preference");
            open(app,clip);
            if (clip) motion();
            else {
                inspect("initial",old);
                if (!old) {
                    for (int i=0; i<64; i++) {
                        long position = (i*997L)%9000;
                        ui(() -> {
                            player("setPlayWhenReady",false);
                            player("setPositionMs",position);
                            player("setPlayWhenReady",true);
                        });
                        SystemClock.sleep(60);
                    }
                    ui(() -> player("setPositionMs",0L));
                    inspect("after64",false);
                }
            }
            result.putString("outcome","PASS "+phase);
            finish(Activity.RESULT_OK,result);
        } catch (Throwable t) {
            Log.e(TAG,"Failure",t);
            result.putString("outcome","FAIL "+phase+" "+t);
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
