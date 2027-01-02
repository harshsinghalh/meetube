package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import static org.junit.Assert.*;
import android.app.Application;
import android.content.Context;
import android.os.Looper;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.misc.VideoDownloads;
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
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SongRecoveryTest {
    @Test public void failedLookupUsesOnlyAPresentDownloadAndDoesNotReshowSpinner() {
        VideoDownloads.Handler previous = ReflectionHelpers.getStaticField(VideoDownloads.class, "sHandler");
        List<String> events = new ArrayList<>();
        PlaybackView player = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    events.add(method.getName() + " " + args[0]);
                    return null;
                });
        VideoLoaderController loader = new VideoLoaderController() {
            @Override public PlaybackView getPlayer() { return player; }
        };
        ReflectionHelpers.setField(loader, "mErrorFixerController", new ErrorFixerController() {
            @Override public void runFormatErrorAction(Throwable error) { events.add("retry"); }
        });
        try {
            VideoDownloads.setHandler((VideoDownloads.Handler) Proxy.newProxyInstance(
                    VideoDownloads.Handler.class.getClassLoader(), new Class<?>[]{VideoDownloads.Handler.class},
                    (proxy, method, args) -> {
                        if ("localUriFor".equals(method.getName())) return "content://owned/" + args[0];
                        if ("dropIfGone".equals(method.getName())) return args[0].equals("content://owned/missing");
                        throw new AssertionError(method.getName());
                    }));
            for (String id : new String[]{"available", "missing"}) {
                Runnable spinner = ReflectionHelpers.getField(loader, "mShowProgressBar");
                com.liskovsoft.smartyoutubetv2.common.utils.Utils.post(spinner);
                ReflectionHelpers.callInstanceMethod(loader, "formatLookupFailed",
                        ReflectionHelpers.ClassParameter.from(Video.class, Video.from(id)),
                        ReflectionHelpers.ClassParameter.from(Throwable.class, new SongResolution.Exhausted("fixture")));
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertEquals(java.util.Arrays.asList("showProgressBar false", "openUrlList [content://owned/available]",
                    "showProgressBar false", "retry"), events);
        } finally {
            VideoDownloads.setHandler(previous);
        }
    }

    @Test public void noRoutePollsOnlyForPremieresAndLiveEvents() {
        Video video = Video.from("song");
        assertFalse(VideoLoaderController.isScheduledSong(video, metadata(false, false, 0)));
        assertTrue(VideoLoaderController.isScheduledSong(video, metadata(true, false, 0)));
        assertTrue(VideoLoaderController.isScheduledSong(video, metadata(false, true, 0)));
        assertTrue(VideoLoaderController.isScheduledSong(video, metadata(false, false, 1000)));
        video.isUpcoming = true;
        assertTrue(VideoLoaderController.isScheduledSong(video, metadata(false, false, 0)));
    }

    private MediaItemFormatInfo metadata(boolean live, boolean liveContent, long start) {
        return (MediaItemFormatInfo) Proxy.newProxyInstance(MediaItemFormatInfo.class.getClassLoader(),
                new Class<?>[]{MediaItemFormatInfo.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isLive": return live;
                        case "isLiveContent": return liveContent;
                        case "getStartTimeMs": return start;
                        case "getStartTimestamp": return null;
                        default: throw new AssertionError(method.getName());
                    }
                });
    }

    @Test public void exhaustedSelectionShowsRetryImmediatelyOnAValidatedLink() {
        List<String> notices = new ArrayList<>();
        PlaybackView player = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    if ("showPlaybackNotice".equals(method.getName())) notices.add((String) args[0]);
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) return false;
                    if (type == long.class) return 0L;
                    if (type == int.class) return 0;
                    return null;
                });
        ErrorFixerController controller = new ErrorFixerController() {
            @Override public Context getContext() { return RuntimeEnvironment.getApplication(); }
            @Override public PlaybackView getPlayer() { return player; }
            @Override boolean hasValidatedNetwork() { return true; }
        };
        controller.runFormatErrorAction(new SongResolution.Exhausted("Song lookup deadline reached"));
        assertEquals(1, notices.size());
        assertTrue((boolean) ReflectionHelpers.getField(controller, "mErrorCapped"));
        assertEquals(0, (int) ReflectionHelpers.getField(controller, "mConsecutiveAutoFixCount"));
        assertNull(ReflectionHelpers.getField(controller, "mNetworkCallback"));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(3));
        assertEquals(1, notices.size());
    }
}
