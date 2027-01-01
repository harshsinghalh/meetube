package com.newtube.mobile.ui.playback;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

import android.app.Application;
import android.os.SystemClock;

import androidx.media3.exoplayer.ExoPlayer;

import com.newtube.mobile.player.Media3PlayerController;
import com.newtube.mobile.player.Media3SeekBufferingTest;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Proxy;

/** Exercise the last overlap tick before automatic advance, with no media I/O. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE, application = Application.class,
        shadows = Media3SeekBufferingTest.OfflineSources.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class MeeTuneCrossfadeTest {
    private boolean requested = true;
    private int advances;
    private float gain = 0.5f;
    private Media3PlayerController controller;
    private MeeTuneCrossfade crossfade;

    @Before public void setup() {
        Application app = RuntimeEnvironment.getApplication();
        controller = new Media3PlayerController(app, null) {
            @Override public boolean getPlayWhenReady() { return requested; }
            @Override public void setFadeGain(float value) { gain = value; }
        };
        MeeTuneCrossfade.Host host = (MeeTuneCrossfade.Host) Proxy.newProxyInstance(
                MeeTuneCrossfade.Host.class.getClassLoader(), new Class<?>[]{MeeTuneCrossfade.Host.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "controller": return controller;
                        case "playEnd": advances++; return null;
                        case "mainBass": return null;
                        default: throw new AssertionError(method.getName());
                    }
                });
        crossfade = new MeeTuneCrossfade(app, host);
        int fading = ReflectionHelpers.getStaticField(MeeTuneCrossfade.class, "FADING");
        ReflectionHelpers.setField(crossfade, "mState", fading);
        ReflectionHelpers.setField(crossfade, "mSongId", "outgoing");
        ReflectionHelpers.setField(crossfade, "mHandoffMs", 90_000L);
        ReflectionHelpers.setField(crossfade, "mOverlapAt", SystemClock.uptimeMillis());
        SystemClock.sleep(500);
    }

    @Test public void automaticAdvanceStillRunsForOwner() {
        tick("outgoing", 90_500);
        assertEquals(1, advances);
        assertEquals(0f, gain, 0.001f);
    }

    @Test public void manualSongPickIsNotSkipped() {
        tick("picked", 90_500);
        assertCancelled();
    }

    @Test public void pauseStopsTheHandoff() {
        requested = false;
        tick("outgoing", 90_500);
        assertCancelled();
    }

    @Test public void seekBackStopsTheHandoff() {
        tick("outgoing", 30_000);
        assertCancelled();
    }

    private void assertCancelled() {
        assertEquals(0, advances);
        assertEquals(1f, gain, 0f);
        assertEquals(0L, (long) ReflectionHelpers.getField(crossfade, "mOverlapAt"));
    }

    private void tick(String id, long position) {
        ReflectionHelpers.callInstanceMethod(crossfade, "stepState",
                from(Media3PlayerController.class, controller), from(ExoPlayer.class, null),
                from(long.class, position), from(String.class, id));
    }
}
