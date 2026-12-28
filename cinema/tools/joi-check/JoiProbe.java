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
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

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

    private boolean cached() { return stage.equals("cached") || stage.equals("classic"); }
    private volatile boolean consumed;

    // The fixture is in the instrumentation APK only. Go through format lookup and
    // openProgressive, using the same generated tone for the resolved content URI.
    // This deliberately does not exercise the network or a provider's CDN.
    private void seedFormat(String id, String source) throws Exception {
        ClassLoader loader = getTargetContext().getClassLoader();
        Class<?> service = loader.loadClass("com.liskovsoft.youtubeapi.service.YouTubeMediaItemService");
        Class<?> type = loader.loadClass("com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo");
        Object info = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{type},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getVideoId": return id;
                        case "getTitle": return "Chime";
                        case "containsUrlFormats":
                        case "isCacheActual":
                        case "containsMedia": return true;
                        case "createUrlList":
                            consumed = true;
                            return java.util.Collections.singletonList(source);
                        case "hashCode": return System.identityHashCode(proxy);
                        case "equals": return proxy == args[0];
                        case "toString": return "Synthetic progressive audio";
                    }
                    Class<?> t = method.getReturnType();
                    if (t == boolean.class) return false;
                    if (t == int.class) return 0;
                    if (t == long.class) return 0L;
                    if (t == float.class) return 0f;
                    if (t == double.class) return 0d;
                    return null;
                });
        var seed = service.getDeclaredMethod("setCachedFormatInfo",String.class,type,String.class);
        seed.setAccessible(true);
        Object manager = service.getMethod("instance").invoke(null);
        seed.invoke(manager, id, info, null);
        var read = service.getDeclaredMethod("getCachedFormatInfo",String.class);
        read.setAccessible(true);
        if (read.invoke(manager, id) != info) throw new AssertionError("Missing controlled format");
        Log.i(TAG, "Verified controlled format before Play");
    }

    private void prepare(Context c) throws Exception {
        // A deliberately nonexistent remote ID exercises the real failed-source path
        // on a disconnected emulator. Never count this as successful online playback.
        String local = stage.equals("failure") ? "JoiFail0000"
                : cached() ? "JoiTest0000" : "local:" + sample(true).getLastPathSegment();
        String image = sample(false).toString();
        JSONObject song = new JSONObject().put("v",local).put("t","Chime").put("a","Studio").put("art",image);
        JSONObject playlist = new JSONObject().put("id","joi").put("name","Night drive")
                .put("songs",new JSONArray().put(song));
        JSONObject library = new JSONObject().put("playlists",new JSONArray().put(playlist));
        var prefs = c.getSharedPreferences("meetune",0);
        if (prefs.contains("local_library") && !prefs.getBoolean("joitest_fixture",false))
            throw new AssertionError("Use a fresh emulator");
        prefs.edit().putInt("joi_player", stage.equals("classic") ? 0 : 1)
                .putBoolean("joitest_fixture",true).putString("local_library",library.toString()).commit();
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

    private static boolean same(String label, CharSequence value) {
        return value != null && label.equalsIgnoreCase(value.toString().trim());
    }

    // Some Android versions skip Compose virtual descendants in findAccessibilityNodeInfosByText.
    private AccessibilityNodeInfo match(AccessibilityNodeInfo root, String label, int depth) {
        if (root == null || depth > 64) return null;
        if (root.isVisibleToUser() &&
                (same(label,root.getText()) || same(label,root.getContentDescription()))) return root;
        for (int i=0; i<root.getChildCount(); ++i) {
            var child = match(root.getChild(i),label,depth+1);
            if (child != null) return child;
        }
        return null;
    }

    private AccessibilityNodeInfo locate(String label) {
        var root = getUiAutomation().getRootInActiveWindow();
        if (root == null || !APP.equals(String.valueOf(root.getPackageName()))) return null;
        for (var node : root.findAccessibilityNodeInfosByText(label)) {
            if (node.isVisibleToUser() &&
                    (same(label,node.getText()) || same(label,node.getContentDescription()))) return node;
        }
        return match(root,label,0);
    }

    private void visible(String label, boolean click) {
        Log.i(TAG, (click ? "Click " : "Verify ") + label);
        long until = SystemClock.elapsedRealtime()+210000;
        while (SystemClock.elapsedRealtime()<until) {
            var node = locate(label);
            if (node != null) {
                if (!click) return;
                while (node != null && !node.isClickable()) node = node.getParent();
                if (node != null && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
            }
            SystemClock.sleep(800);
        }
        throw new AssertionError("Not visible: " + label);
    }

    // A cold Compose tree can still be mounting when performClick returns. Wait for
    // two draws before querying Android's accessibility service on a software AVD.
    private void awaitFrames(Activity activity) throws Exception {
        var ready = new java.util.concurrent.CountDownLatch(1);
        runOnMainSync(() -> {
            View root = activity.getWindow().getDecorView();
            root.postOnAnimation(() -> root.postOnAnimation(() -> root.post(ready::countDown)));
        });
        if (!ready.await(180,java.util.concurrent.TimeUnit.SECONDS))
            throw new AssertionError("No frame callbacks in " + activity.getClass().getSimpleName());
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
        awaitFrames(music);
        visible("A private room for music",false);
        capture("aether");
        var manager = music.getSystemService(android.app.ActivityManager.class);
        for (var item : manager.getRunningServices(Integer.MAX_VALUE)) {
            if ("app.aether.player.PlaybackService".equals(item.service.getClassName()))
                throw new AssertionError("AETHER service started during first-run welcome");
        }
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

    private static final String CC = "Always show caption button";

    private boolean captionChecked() {
        var node = locate(CC);
        while (node != null && !node.isCheckable()) node = node.getParent();
        if (node == null) throw new AssertionError("Missing CC switch");
        return node.isChecked();
    }

    private void openStudio(Activity music) {
        Intent intent = new Intent().setClassName(APP,"com.euthopiar.StudioActivity");
        runOnMainSync(() -> music.startActivity(intent));
        visible("Customize My OTT",false);
    }

    private void pins(Activity music) throws Exception {
        openStudio(music);
        capture("studio");
        visible("Player",true);
        visible("Pinned audio language",false);
        visible("Pinned caption language",false);
        visible("Pinned server",false);
        visible(CC,false);
        boolean initial = captionChecked();
        visible(CC,true);
        long until = SystemClock.elapsedRealtime()+30000;
        while (SystemClock.elapsedRealtime()<until && captionChecked()==initial) SystemClock.sleep(300);
        if (captionChecked()==initial) throw new AssertionError("CC did not change");
        visible("Save",true);
        long end = SystemClock.elapsedRealtime()+45000;
        while (!music.hasWindowFocus() && SystemClock.elapsedRealtime()<end) SystemClock.sleep(300);
        if (!music.hasWindowFocus()) throw new AssertionError("Did not return to MeeTune");
        openStudio(music);
        visible("Player",true);
        visible(CC,false);
        if (captionChecked()==initial) throw new AssertionError("CC not saved");
        Log.i(TAG, "CC persisted after reopening My OTT");
        capture("player-preferences");
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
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

    // Android can time out waiting for the click response while opening the next
    // window. Never replay a command after sending it. Every caller verifies its
    // actual postcondition (a new control, host focus or the media clock).
    private void sendOnce(String label) {
        long until=SystemClock.elapsedRealtime()+90000;
        while (SystemClock.elapsedRealtime()<until) {
            var node=locate(label);
            while (node!=null && !node.isClickable()) node=node.getParent();
            if (node!=null && node.isEnabled()) {
                boolean acknowledged=node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                Log.i(TAG,"Sent "+label+" once. Acknowledged="+acknowledged);
                return;
            }
            SystemClock.sleep(300);
        }
        throw new AssertionError("Missing button "+label);
    }

    private void waitForFocus(Activity owner) {
        long until=SystemClock.elapsedRealtime()+150000;
        boolean[] focused={false};
        while (SystemClock.elapsedRealtime()<until) {
            runOnMainSync(()->focused[0]=owner.hasWindowFocus());
            if (focused[0]) return;
            SystemClock.sleep(500);
        }
        throw new AssertionError("Window did not regain focus");
    }

    private void openHable(Activity owner) {
        waitForFocus(owner);
        if (locate("Hable · tap to type, hold for settings") != null || locate("Hable command") != null)
            throw new AssertionError("Hable must be hidden before the gesture");
        gesture(owner);
        visible("Hable command",false);
    }

    private void gesture(Activity owner) {
        runOnMainSync(() -> {
            MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[2];
            MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[2];
            View screen = owner.getWindow().getDecorView();
            for(int i=0;i<2;i++) {
                pp[i]=new MotionEvent.PointerProperties(); pp[i].id=i;pp[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
                pc[i]=new MotionEvent.PointerCoords(); pc[i].x=screen.getWidth()*(.4f+i*.2f);pc[i].y=screen.getHeight()*.39f;
                pc[i].pressure=1;pc[i].size=.1f;
            }
            long first=SystemClock.uptimeMillis()-220;
            int[] actions={0,261,262,1};
            for(long start:new long[]{first,first+140})for(int i=0;i<4;i++) {
                MotionEvent e=MotionEvent.obtain(start,start+i*22,actions[i],i==0||i==3?1:2,
                    pp,pc,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
                try{owner.getWindow().getCallback().dispatchTouchEvent(e);}finally{e.recycle();}
            }
        });
    }

    // Isolate the installed command controls from UiAutomation's full-tree scans.
    // Dispatch the same gesture, then drive the focused dialog through actual views.
    // No direct access to the assistant, its timer or the player's setters.
    private void playerControl(Activity owner, String command) {
        waitForFocus(owner);
        long start=SystemClock.elapsedRealtime();
        runOnMainSync(() -> {
            for (View root:android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                if (find(root,"Hable command")!=null) throw new AssertionError("Already visible");
            }
        });
        gesture(owner);
        boolean[] submitted={false};
        while(SystemClock.elapsedRealtime()-start<180000) {
            runOnMainSync(() -> {
                for (View root:android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                    if(!root.hasWindowFocus()) continue;
                    View input=find(root,"Hable command");
                    if(!(input instanceof android.widget.EditText) || input.getWidth()==0) continue;
                    View go=find(root,"Go");
                    if(go==null || !go.isEnabled() || go.getWidth()==0) continue;
                    ((android.widget.EditText)input).setText(command);
                    if(!go.performClick()) throw new AssertionError("Command button did not accept click");
                    submitted[0]=true;
                    Log.i(TAG,command+" click after gesture ms "+(SystemClock.elapsedRealtime()-start));
                    return;
                }
            });
            if(submitted[0]) return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("No focused Hable controls");
    }


    // The system picker is replaced with a controlled content URI, never a path
    // inside the app. Everything after the callback runs in the installed APK.
    private void document(String button, String action, Uri uri) throws Exception {
        android.content.IntentFilter filter = new android.content.IntentFilter(action);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("*/*");
        var response = new ActivityResult(Activity.RESULT_OK, new Intent().setData(uri));
        ActivityMonitor monitor = addMonitor(filter, response, true);
        try {
            visible(button,true);
            long deadline=SystemClock.elapsedRealtime()+30000;
            while (monitor.getHits()==0 && SystemClock.elapsedRealtime()<deadline) SystemClock.sleep(100);
            if (monitor.getHits()!=1) throw new AssertionError("Document requests " + monitor.getHits());
        } finally {
            removeMonitor(monitor);
        }
    }

    private Uri emptyDocument(String name,boolean photo) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,photo?"image/png":"application/octet-stream");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,photo?"Pictures/Check":"Download/Check");
        return getTargetContext().getContentResolver().insert(photo?
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
    }

    private String displayName(Uri uri) {
        String key=android.provider.OpenableColumns.DISPLAY_NAME;
        try (var cursor = getTargetContext().getContentResolver().query(uri,new String[]{key},null,null,null)) {
            if (cursor==null || !cursor.moveToFirst()) throw new AssertionError("Missing document name");
            return cursor.getString(0);
        }
    }

    private Activity studio() throws Exception {
        Activity screen=startActivitySync(new Intent().setClassName(APP,PACKAGE+"vision.VisionStudio")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitFrames(screen);
        visible("MeeVision",false);
        return screen;
    }

    private void applyAndClose(Activity screen) {
        visible("Use in all players", true);
        long deadline = SystemClock.elapsedRealtime()+120000;
        while (!screen.isDestroyed() && SystemClock.elapsedRealtime()<deadline) SystemClock.sleep(250);
        if (!screen.isDestroyed()) throw new AssertionError("Apply did not close the editor");
    }

    private void customLut() throws Exception {
        Context c = getTargetContext();
        if (new java.io.File(c.getNoBackupFilesDir(),"meevision-v1").exists())
            throw new AssertionError("Use an emulator with no saved grade");
        Uri cube = emptyDocument("Channel swap.cube",false);
        Uri source = emptyDocument("Swatches.png",true);
        Uri destination = emptyDocument("Transformed.png",true);
        var docs = c.getContentResolver();
        // Red and blue exchange places. Green and alpha are unchanged.
        try (OutputStream out = docs.openOutputStream(cube)) {
            String data="LUT_3D_SIZE 2\n0 0 0\n0 0 1\n0 1 0\n0 1 1\n1 0 0\n1 0 1\n1 1 0\n1 1 1\n";
            out.write(data.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
        int w=192,h=108;
        int[] pixels = new int[w*h];
        for(int i=0;i<pixels.length;i++) {
            int x=i%w,y=i/w;
            pixels[i]=android.graphics.Color.rgb(255*x/(w-1),255*y/(h-1),255-255*x/(w-1));
        }
        Bitmap bitmap=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        try(OutputStream out=docs.openOutputStream(source)){
            if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out)) throw new AssertionError("Source PNG");
        } finally {bitmap.recycle();}
        String title=displayName(cube);
        Activity editor=studio();
        visible("Library",true);
        document("Import a 3D .cube",Intent.ACTION_OPEN_DOCUMENT,cube);
        visible(title,false);
        visible(title+"  ·  Test chart  ·  Drag to compare",false);
        capture("vision-imported");
        applyAndClose(editor);
        editor=studio();
        visible(title+"  ·  Test chart  ·  Drag to compare",false);
        visible("Export",true);
        document("Choose target",Intent.ACTION_OPEN_DOCUMENT,source);
        visible("Export photo",false);
        visible(title+"  ·  "+displayName(source)+"  ·  Drag to compare",false);
        capture("vision-comparison");
        document("Export photo",Intent.ACTION_CREATE_DOCUMENT,destination);
        long deadline=SystemClock.elapsedRealtime()+180000;
        Bitmap result=null;
        while (result==null && SystemClock.elapsedRealtime()<deadline) {
            SystemClock.sleep(1000);
            try(InputStream in=docs.openInputStream(destination)){
                result=android.graphics.BitmapFactory.decodeStream(in);
            }
        }
        if(result==null || result.getWidth()!=w || result.getHeight()!=h)
            throw new AssertionError("Wrong output size or missing PNG");
        int[] actual=new int[w*h];
        result.getPixels(actual,0,w,0,0,w,h);
        result.recycle();
        int max=0;
        for(int i=0;i<actual.length;i++){
            if((actual[i]>>>24)!=255)throw new AssertionError("Lost alpha");
            for(int j=0;j<3;j++)
                max=Math.max(max,Math.abs((actual[i]>>(j*8)&255)-(pixels[i]>>((2-j)*8)&255)));
        }
        Log.i(TAG,"Verified PNG pixels "+pixels.length+" max channel error "+max);
        if(max>1)throw new AssertionError("Channels not exchanged");
        visible("Reset",false);
        visible("Reset",true);
        applyAndClose(editor);
        editor=studio();
        visible("Original  ·  Test chart  ·  Drag to compare",false);
        visible("Library",true);
        visible(title,false);
        runOnMainSync(editor::finish);
    }


    // Compare the same installed UI and frame workload on both builds.
    // Never assumes an advertised display rate is the delivered frame rate.
    private void glass(Bundle result) throws Exception {
        Activity studio=startActivitySync(new Intent().setClassName(APP,PACKAGE+"vision.VisionStudio")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitFrames(studio);
        waitForFocus(studio);
        tap(studio,"Manual");
        tap(studio,"Nature Ultra");
        SystemClock.sleep(1800);
        android.view.Window window=studio.getWindow();
        float hz=window.getWindowManager().getDefaultDisplay().getRefreshRate();
        android.os.HandlerThread thread=new android.os.HandlerThread("GlassMeasurements");
        thread.start();
        android.os.Handler handler=new android.os.Handler(thread.getLooper());
        StringBuilder frames=new StringBuilder();
        java.util.concurrent.atomic.AtomicInteger phase=new java.util.concurrent.atomic.AtomicInteger(0);
        android.view.Window.OnFrameMetricsAvailableListener listener=(w,m,lost)->{
            long duration=m.getMetric(android.view.FrameMetrics.TOTAL_DURATION);
            long stamp=m.getMetric(android.view.FrameMetrics.INTENDED_VSYNC_TIMESTAMP);
            frames.append(phase.get()).append(',').append(stamp).append(',')
                .append(duration).append(',').append(lost).append('|');
        };
        runOnMainSync(()->window.addOnFrameMetricsAvailableListener(listener,handler));
        try {
            String[] targets={"Match","Library","Adjust","Looks","Manual","Analog Film","Nature Ultra"};
            for(int cycle=0;cycle<4;cycle++){
                for(String t:targets) {
                    tap(studio,t);
                    SystemClock.sleep(135);
                }
            }
            SystemClock.sleep(1800);
            phase.set(1);
            java.util.concurrent.CountDownLatch end=new java.util.concurrent.CountDownLatch(1);
            runOnMainSync(()->{
                View v=find(window.getDecorView(),"Original on left, grade on right. Drag to compare. Double tap for zoom.");
                if(v==null||v.getWidth()==0) return;
                android.view.Choreographer.getInstance().postFrameCallback(new android.view.Choreographer.FrameCallback(){
                    int step;
                    final long start=SystemClock.uptimeMillis();
                    public void doFrame(long ns) {
                        int action=step==0?MotionEvent.ACTION_DOWN:step==120?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
                        float x=(.1f+.8f*Math.abs(step%40-20)/20f)*v.getWidth();
                        MotionEvent event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,x,v.getHeight()/2f,0);
                        v.dispatchTouchEvent(event);
                        event.recycle();
                        if(++step<=120) android.view.Choreographer.getInstance().postFrameCallback(this);
                        else end.countDown();
                    }
                });
            });
            if(!end.await(240,java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Comparison drag timed out");
            SystemClock.sleep(1600);
        } finally {
            runOnMainSync(()->window.removeOnFrameMetricsAvailableListener(listener));
            thread.quitSafely();
            thread.join();
            runOnMainSync(studio::finish);
        }
        result.putString("hz",String.valueOf(hz));
        result.putString("frames",frames.toString());
        if(frames.indexOf("1,")<0||!frames.toString().contains("|1,"))throw new AssertionError("Missing render metrics");
        result.putString("outcome","PASS 28 control clicks and 121 drag events (timings reported separately)");
    }


    private void vision() throws Exception {
        Activity studio=startActivitySync(new Intent().setClassName(APP,PACKAGE+"vision.VisionStudio")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitFrames(studio);
        visible("MeeVision",false);
        visible("Manual",true);
        visible("Nature Ultra",true);
        capture("vision-looks");
        visible("Match",true);
        visible("Choose target",false);
        capture("vision-match");
        visible("Library",true);
        visible("Import a 3D .cube",false);
        capture("vision-library");
        visible("Adjust",true);
        visible("Strength",false);
        capture("vision-adjust");
        // Leave the installation's saved look intact.
        runOnMainSync(studio::finish);
    }

    // Drive the signed app's own dialog and check the player, not the reply string.
    private void command(Activity owner, String text, boolean screenshot) throws Exception {
        long started = SystemClock.elapsedRealtime();
        openHable(owner);
        if (screenshot) capture("hable-panel");
        Bundle value = new Bundle();
        value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        var field = locate("Hable command");
        if (field == null) throw new AssertionError("No command field");
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, value))
            throw new AssertionError("Could not enter the command");
        visible(text, false);
        sendOnce("Go");
        Log.i(TAG, "Gesture and submit elapsed ms " + (SystemClock.elapsedRealtime() - started));
    }

    private void checkHableSettings(Activity host) throws Exception {
        waitForFocus(host);
        openHable(host);
        visible("Hable command",false);
        if (stage.equals("hable-direct")) capture("hable-panel");
        var lens=locate("Hable · tap to type, hold for settings");
        if(lens==null || !lens.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
            throw new AssertionError("Cannot open Hable settings");
        visible("Appearance",false);
        visible("Aurora",false);
        capture("hable-settings");
        sendOnce("Done");
        waitForFocus(host);
        if(locate("Hable command")!=null)throw new AssertionError("Idle panel");
    }

    private void assertPlayer(Activity player, boolean expected) throws Exception {
        var playing = player.getClass().getMethod("getPlayWhenReady");
        long until = SystemClock.elapsedRealtime() + 40000;
        boolean[] value = {!expected};
        do {
            runOnMainSync(() -> {
                try { value[0] = (boolean) playing.invoke(player); }
                catch (Exception e) { throw new AssertionError(e); }
            });
            if (value[0] == expected) return;
            SystemClock.sleep(300);
        } while (SystemClock.elapsedRealtime() < until);
        throw new AssertionError("Expected playWhenReady=" + expected);
    }

    private Activity launchMusic(Context context, Intent intent) {
        var opened = addMonitor(PACKAGE+"meetune.MeeTuneActivity",null,false);
        context.startActivity(intent);
        Activity activity = waitForMonitorWithTimeout(opened,240000);
        if (activity == null) throw new AssertionError("MeeTune did not open");
        return activity;
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if (!Build.HARDWARE.contains("ranchu") && !Build.HARDWARE.contains("goldfish"))
                throw new AssertionError("Emulator only");
            Context c = getTargetContext();
            Log.i(TAG, "Starting " + stage);
            if(stage.equals("glass")){
                glass(result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(stage.equals("vision-lut")){
                customLut();
                result.putString("outcome","PASS custom LUT import, re-open, PNG export, pixel check and reset");
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(stage.equals("vision")){
                vision();
                result.putString("outcome","PASS vision, manual looks, match, library and adjustments");
                finish(Activity.RESULT_OK,result);
                return;
            }
            // Keep the post-resume stress path. The alternate order exercises
            // the same settings round trip on the album before audio starts.
            boolean direct = stage.equals("hable-direct");
            boolean early = stage.equals("hable-album") || direct;
            boolean controls = stage.equals("hable-controls");
            boolean hable = early || stage.equals("hable") || controls;
            boolean play = hable || cached() || stage.equals("failure") || stage.equals("play") || stage.equals("all");
            boolean editor = stage.equals("editor") || stage.equals("journey") || stage.equals("all");
            if (play || editor) prepare(c);
            ActivityMonitor monitor = addMonitor(PACKAGE+"playback.MobilePlaybackActivity",null,false);
            Intent entry = new Intent().setClassName(APP,PACKAGE+"meetune.MeeTuneActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity music = hable ? launchMusic(c,entry) : startActivitySync(entry);
            if (hable) awaitFrames(music);
            if (hable && !controls) {
                visible("Joi editor",false);
                if(locate("Hable command")!=null)throw new AssertionError("Idle panel");
                SystemClock.sleep(5000);
                capture("hable-dock");
                // Separate screen capture from the command on slow emulators.
                // Never renew the application's 45 s deadline or replay a command.
                if (direct) checkHableSettings(music);
                command(music,"Open Joi editor",!direct);
                visible("Cancel",false);
                capture("hable-editor");
                sendOnce("Cancel");
                waitForFocus(music);
                if(locate("Hable command")!=null)throw new AssertionError("Idle panel");
                if (!direct) visible("Joi editor",false);
                if (early && !direct) checkHableSettings(music);
            }
            if (stage.equals("mode")) mode(music);
            if (stage.equals("studio")) pins(music);
            if (stage.equals("ott")) openOtt(music);
            if (editor) {
                awaitFrames(music);
                visible("Joi editor",false);
                capture("album");
                tap(music,"Joi editor");
                visible("Cancel",false);
                capture("editor");
                visible("Cancel",true);
            }
            if (stage.equals("journey")) {
                visible("Joi editor",false);
                mode(music);
                pins(music);
            }
            if (!play) {
                result.putString("outcome","PASS " + stage);
                finish(Activity.RESULT_OK,result);
                return;
            }
            // Application setup enables the mobile format cache after process
            // creation. Preparing it before the activity opens can fill the legacy
            // cache and leave the actual player waiting on the network.
            if (cached()) seedFormat("JoiTest0000",sample(true).toString());
            tap(music,"Play");
            Activity player = waitForMonitorWithTimeout(monitor,120000);
            if (player == null) throw new AssertionError("Player did not open");
            SystemClock.sleep(3000);
            if (stage.equals("failure")) {
                visible("Retry song",false);
                capture("song-error");
                tap(player,"Retry song");
                Log.i(TAG, "Tapped retry in the music player");
                result.putString("outcome","PASS visible song recovery action");
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (!cached() && !controls) capture("artwork");
            long[] pos = {0};
            var get = player.getClass().getMethod("getPositionMs");
            for (int retry=0; retry<120 && pos[0]<=0; retry++) {
                SystemClock.sleep(500);
                runOnMainSync(() -> {
                    try { pos[0] = (long)get.invoke(player); }
                    catch (Exception e) { throw new AssertionError(e); }
                });
            }
            if (pos[0] <= 0) throw new AssertionError(!cached() ? "Local audio did not advance"
                    : consumed ? "Resolved source did not advance" : "Controlled format was not consumed");
            if (hable) {
                assertPlayer(player,true);
                Log.i(TAG,"Playing at "+pos[0]);
                if (controls) playerControl(player,"Pause");
                else command(player,"Pause",false);
                assertPlayer(player,false);
                waitForFocus(player);
                long[] paused = {0};
                runOnMainSync(() -> {
                    try { paused[0] = (long)get.invoke(player); }
                    catch (Exception e) { throw new AssertionError(e); }
                });
                Log.i(TAG,"Paused at "+paused[0]);
                if (controls) playerControl(player,"Play");
                else command(player,"Play",false);
                assertPlayer(player,true);
                long[] resumed = {0};
                for (int retry=0; retry<60 && resumed[0] <= paused[0]; retry++) {
                    SystemClock.sleep(500);
                    runOnMainSync(() -> {
                        try { resumed[0] = (long)get.invoke(player); }
                        catch (Exception e) { throw new AssertionError(e); }
                    });
                }
                if (resumed[0] <= paused[0]) throw new AssertionError("Player clock did not advance");
                Log.i(TAG,"Resumed at "+resumed[0]);
                if (!early && !controls) checkHableSettings(player);
                String checks = controls ? " pause and play" : " editor, pause and play, settings";
                result.putString("outcome","PASS " + stage + checks + ". Local audio ms "
                        + pos[0]+" paused "+paused[0]+" resumed "+resumed[0]);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (cached()) {
                if (!consumed) throw new AssertionError("Player bypassed the controlled format");
                capture("progressive-" + stage);
                result.putString("outcome","PASS " + stage + " controlled progressive audio " + pos[0]);
                finish(Activity.RESULT_OK,result);
                return;
            }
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
                pins(music);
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
