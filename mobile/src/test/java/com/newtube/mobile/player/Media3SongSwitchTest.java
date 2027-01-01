package com.newtube.mobile.player;

import static org.junit.Assert.*;

import android.app.Application;
import android.os.Looper;

import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;
import com.newtube.mobile.ui.meetune.MeeTune;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Proxy;
import java.time.Duration;

/** Real controller + main looper, with a recording ExoPlayer in place of audio hardware. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE, application = Application.class,
        shadows = Media3SeekBufferingTest.OfflineSources.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class Media3SongSwitchTest {
    private final Video song = Video.from("test-song-switch");
    private Media3PlayerController controller;
    private boolean playing = true;
    private int items = 1;
    private int prepares;
    private int clears;
    private MediaSource source;
    private float volume = 1f;

    @Before public void setup() {
        MeeTune.keep(song);
        song.pendingPosMs = 1; // no saved-position lookup
        PlayerEventListener listener = (PlayerEventListener) Proxy.newProxyInstance(
                PlayerEventListener.class.getClassLoader(), new Class<?>[]{PlayerEventListener.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("onEngineError")) fail("Unexpected source failure");
                    return null;
                });
        controller = new Media3PlayerController(RuntimeEnvironment.getApplication(), listener);
        controller.setVideo(song);
        ExoPlayer player = (ExoPlayer) Proxy.newProxyInstance(ExoPlayer.class.getClassLoader(),
                new Class<?>[]{ExoPlayer.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getMediaItemCount": return items;
                        case "getPlaybackState": return items == 0 ? Player.STATE_IDLE : Player.STATE_READY;
                        case "getPlayWhenReady":
                        case "isPlaying": return playing;
                        case "setPlayWhenReady": playing = (boolean) args[0]; break;
                        case "setVolume": volume = (float) args[0]; break;
                        case "stop": playing = false; break;
                        case "clearMediaItems": clears++; items = 0; source = null; break;
                        case "setMediaSource": items = 1; source = (MediaSource) args[0]; break;
                        case "prepare": prepares++; break;
                        case "removeListener":
                        case "removeAnalyticsListener":
                        case "clearVideoSurface":
                        case "release": break;
                        case "createMessage": throw new IllegalStateException("No video renderer");
                        default: throw new AssertionError(method.getName());
                    }
                    return null;
                });
        ReflectionHelpers.setField(controller, "mPlayer", player);
    }

    @Test public void replacementWaitsForItsOwnResetThenBecomesAudible() {
        MediaSource next = open();
        assertEquals(0, prepares);
        advance(1000);
        assertSame(next, source);
        assertEquals(1, clears);
        assertEquals(1, prepares);
        assertEquals(0f, volume, 0f);
        playing = true;
        controller.onIsPlayingChanged(true);
        advance(1500);
        assertTrue(volume > 0.99f);
        assertSame(next, source);
        assertEquals(1, clears);
    }

    @Test public void lateAutomixDoesNotSwallowLatestRequest() {
        open();
        advance(100);
        controller.setFadeGain(0f);
        for (int i = 0; i < 100; i++) open();
        MediaSource latest = open();
        advance(1500);
        assertSame(latest, source);
        assertEquals(1, clears);
        assertEquals(1, prepares);
    }

    @Test public void newUnresolvedSelectionCancelsOldContinuation() {
        open();
        controller.resetPlayerState();
        advance(1200);
        assertEquals(0, prepares);
        assertEquals(0, items);
    }

    @Test public void newerSourceBuildKeepsItsGenerationWhileTheOldSongStops() {
        open();
        SourceBuildGeneration builds = ReflectionHelpers.getField(controller, "mOpenGeneration");
        int latest = builds.next();
        advance(1200);
        assertEquals(0, prepares);
        assertEquals(latest, builds.current());
    }

    @Test public void playDuringPauseFadeRestoresAnExternallyPausedEngine() {
        controller.setPlayWhenReady(false);
        advance(160);
        assertFalse(controller.getPlayWhenReady());
        playing = false;
        controller.setPlayWhenReady(true);
        advance(1000);
        assertTrue(controller.getPlayWhenReady());
        assertTrue(volume > 0.99f);
    }

    @Test public void releaseDuringAutomixDropsMuteButKeepsVoiceOverMix() {
        controller.setOriginalGain(0.4f);
        controller.setFadeGain(0f);
        assertEquals(0f, volume, 0f);
        controller.release();
        assertFalse((boolean) ReflectionHelpers.getField(controller, "mExternalFade"));
        assertEquals(1f, (float) ReflectionHelpers.getField(controller, "mFadeGain"), 0f);
        assertEquals(0.4f, (float) ReflectionHelpers.getField(controller, "mOriginalGain"), 0f);
    }

    private MediaSource open() {
        MediaSource next = (MediaSource) Proxy.newProxyInstance(MediaSource.class.getClassLoader(),
                new Class<?>[]{MediaSource.class}, (proxy, method, args) -> null);
        ReflectionHelpers.callInstanceMethod(controller, "openMediaSource",
                ReflectionHelpers.ClassParameter.from(MediaSource.class, next),
                ReflectionHelpers.ClassParameter.from(String.class, "progressive"));
        return next;
    }

    private void advance(long millis) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }
}
