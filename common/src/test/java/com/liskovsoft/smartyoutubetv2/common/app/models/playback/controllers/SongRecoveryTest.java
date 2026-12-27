package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import static org.junit.Assert.*;
import android.app.Application;
import android.content.Context;
import android.os.Looper;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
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
