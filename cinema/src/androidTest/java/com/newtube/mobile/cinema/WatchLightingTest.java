package com.newtube.mobile.cinema;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.newtube.mobile.ui.playback.MobilePlaybackActivity;
import com.newtube.mobile.ui.playback.AmbientGlow;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.function.Supplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Play the fixture as a download through the watch page and its real Media3 decoder. */
@RunWith(AndroidJUnit4.class)
public class WatchLightingTest {
    @Test public void watchPage() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        Context app = inst.getTargetContext();
        assertEquals(CinemaUpdate.PACKAGE + ".debug",app.getPackageName());
        File file = File.createTempFile("cinema-watch-", ".mp4", app.getCacheDir());
        try (InputStream input=app.getResources().openRawResource(R.raw.tide);
             FileOutputStream output=new FileOutputStream(file)) {
            byte[] buf = new byte[16384];
            for (int n; (n=input.read(buf))>0;) output.write(buf,0,n);
        }
        Video video = Video.from("cinema_test");
        video.title = "Afterglow";
        video.localUri = Uri.fromFile(file).toString();
        inst.runOnMainSync(() -> PlaybackPresenter.instance(app).onNewVideo(video));
        Field ambient = AmbientGlow.class.getDeclaredField("sTextureCopyFails");
        ambient.setAccessible(true);
        int original = ambient.getInt(null);
        try (ActivityScenario<MobilePlaybackActivity> scenario = ActivityScenario.launch(MobilePlaybackActivity.class)) {
            scenario.onActivity(a -> a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
            // Reproduce the old process-wide failure without interfering with the video decoder.
            ambient.setInt(null,3);
            scenario.onActivity(a -> a.setResizeMode(0));
            verifyScenes(scenario,"ambient disabled");
            LightStrip[] lighting = new LightStrip[1];
            scenario.onActivity(a -> {
                ViewGroup area = a.findViewById(R.id.mobile_video_area);
                for (int i=0; i<area.getChildCount(); i++) {
                    if (area.getChildAt(i) instanceof LightStrip) lighting[0]=(LightStrip)area.getChildAt(i);
                }
            });
            assertNotNull(lighting[0]);
            // Hide the producer from the strip only, keeping the decoder and TextureView live.
            Field source = LightStrip.class.getDeclaredField("source");
            source.setAccessible(true);
            Object saved = source.get(lighting[0]);
            try {
                replaceSource(scenario,source,lighting[0],(Supplier<Surface>)() -> null);
                verifyScenes(scenario,"texture fallback");
                Field buffer = LightStrip.class.getDeclaredField("textureFrame");
                buffer.setAccessible(true);
                assertNotNull(buffer.get(lighting[0]));
            } finally {
                replaceSource(scenario,source,lighting[0],saved);
            }
            for (int n=0; n<24; n++) {
                int target = n%2==0 ? 1300 : 6500;
                scenario.onActivity(a -> {
                    a.setPlayWhenReady(false);
                    a.setPositionMs(target);
                    a.setPlayWhenReady(true);
                });
                SystemClock.sleep(60);
            }
            verifyScenes(scenario,"after 24 seeks and pauses");
            if ("true".equals(InstrumentationRegistry.getArguments().getString("recordWatch"))) {
                recordWatch(scenario);
            }
        } finally {
            ambient.setInt(null,original);
            file.delete();
        }
    }

    // Optional evidence on a disposable emulator. Runs after all assertions.
    private static void recordWatch(ActivityScenario<MobilePlaybackActivity> scenario) throws Exception {
        scenario.onActivity(a -> {
            a.setPlayWhenReady(false);
            a.setPositionMs(0);
            a.showControls(false);
        });
        SystemClock.sleep(900);
        try (var pipe = InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(
                "screenrecord --bit-rate 5000000 --time-limit 10 /sdcard/cinema-watch.mp4");
             var input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(pipe)) {
            SystemClock.sleep(400);
            scenario.onActivity(a -> {
                a.setPlayWhenReady(true);
                a.showControls(false);
            });
            byte[] data = new byte[1024];
            while (input.read(data) != -1) { /* Wait for screenrecord to finish the file. */ }
        }
    }

    private static void replaceSource(ActivityScenario<MobilePlaybackActivity> scenario, Field field,
                                      LightStrip strip, Object value) {
        scenario.onActivity(a -> {
            try { field.set(strip,value); }
            catch (IllegalAccessException e) { throw new AssertionError(e); }
        });
    }

    private static void verifyScenes(ActivityScenario<MobilePlaybackActivity> scenario, String phase) {
        // Play through the colour change. A seek into the first GOP can snap to 0
        // on this player, so repeated seeks can prevent the reversed scene appearing.
        scenario.onActivity(a -> {
            a.getSharedPlayer().setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_ONE);
            a.setPositionMs(0);
            a.setPlayWhenReady(true);
            a.showControls(false);
        });
        int first = 0, reversed = 0;
        long deadline = SystemClock.elapsedRealtime()+30000;
        long[] position = new long[1];
        var inst = InstrumentationRegistry.getInstrumentation();
        while (SystemClock.elapsedRealtime()<deadline && (first<2 || reversed<2)) {
            SystemClock.sleep(300);
            scenario.onActivity(a -> position[0] = a.getPositionMs());
            Bitmap b = inst.getUiAutomation().takeScreenshot();
            if (b == null) continue;
            try {
                int margin = (b.getWidth()-b.getHeight()*16/9)/2;
                boolean pink = margin>20 && matches(b,margin,false,false) && matches(b,margin,true,true);
                boolean blue = margin>20 && matches(b,margin,false,true) && matches(b,margin,true,false);
                if (pink && position[0] >= 500 && position[0]<5500) first++;
                if (blue && position[0] >= 6500 && position[0]<10300) reversed++;
                Log.i("WatchLighting",phase+" t="+position[0]+" pinkLeft="+pink+" blueLeft="+blue);
                if ("true".equals(InstrumentationRegistry.getArguments().getString("recordWatch"))
                        && ((first==2 && pink) || (reversed==2 && blue))) {
                    String name = "watch-" + phase.split(" ")[0] + (pink ? "-pink.png" : "-blue.png");
                    try (FileOutputStream output = inst.getTargetContext().openFileOutput(name,0)) {
                        b.compress(Bitmap.CompressFormat.PNG,100,output);
                    } catch (java.io.IOException e) { throw new AssertionError(e); }
                }
            } finally { b.recycle(); }
        }
        Log.i("WatchLighting",phase+" matched frames="+first+"/"+reversed);
        assertTrue(phase+" pink on the left",first>=2);
        assertTrue(phase+" blue on the left",reversed>=2);
    }

    private static boolean matches(Bitmap b, int margin, boolean right, boolean blue) {
        int origin = right ? b.getWidth()-1 : 0;
        int step = right ? -1 : 1;
        int hits = 0;
        for (int y=b.getHeight()/5; y<b.getHeight()/2; y+=4) {
            int near = b.getPixel(origin+step*(margin*9/10),y);
            int mid = b.getPixel(origin+step*(margin/2),y);
            int far = b.getPixel(origin+step*(margin/10),y);
            int tint = Color.red(near)-Color.green(near);
            int inner = blue ? Color.blue(near) : Color.red(near);
            int middle = blue ? Color.blue(mid) : Color.red(mid);
            int outer = blue ? Color.blue(far) : Color.red(far);
            if ((blue ? tint < -18 : tint > 18) && inner > 70 && middle < inner*.84f
                    && outer < middle*.8f && outer > inner*.18f) hits++;
        }
        if (hits < 4) return false;
        // Across the skyline, a held LED row used to end in a jump of 100+
        // channel values. Read consecutive pixels inside the margin, clear
        // of the player's title and controls. Allow for compositor rounding.
        int x = origin + step * (margin * 9 / 10);
        int top = b.getHeight() * 3 / 10;
        int previous = b.getPixel(x, top);
        for (int y = top + 1; y < b.getHeight() * 7 / 10; y++) {
            int next = b.getPixel(x, y);
            if (Math.abs(Color.red(next) - Color.red(previous)) > 12 ||
                    Math.abs(Color.green(next) - Color.green(previous)) > 12 ||
                    Math.abs(Color.blue(next) - Color.blue(previous)) > 12) return false;
            previous = next;
        }
        return true;
    }
}
