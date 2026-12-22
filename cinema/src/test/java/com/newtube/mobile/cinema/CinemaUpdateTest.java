package com.newtube.mobile.cinema;

import android.app.Application;
import android.content.pm.Signature;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class CinemaUpdateTest {
    @Test public void onlyForkManifest() {
        assertArrayEquals(new String[]{"https://github.com/harshsinghalh/meetube/releases/latest/download/cinema.json"},
                RuntimeEnvironment.getApplication().getResources().getStringArray(R.array.update_urls));
    }

    @Test public void onlyNewMatchingPackageVersionAndCertificate() {
        Signature[] ours = {new Signature(new byte[]{1,2,3})};
        Signature[] foreign = {new Signature(new byte[]{2,3,4})};
        String name = CinemaUpdate.PACKAGE;
        assertTrue(CinemaUpdate.accepts(name, 1, 2, 2, ours, ours.clone()));
        assertFalse(CinemaUpdate.accepts("io.yash.meetube", 1, 2, 2, ours, ours));
        assertFalse(CinemaUpdate.accepts(name, 2, 2, 2, ours, ours));
        assertFalse(CinemaUpdate.accepts(name, 3, 2, 2, ours, ours));
        assertFalse(CinemaUpdate.accepts(name, 1, 2, 3, ours, ours));
        assertFalse(CinemaUpdate.accepts(name, 1, 2, 2, ours, foreign));
        assertFalse(CinemaUpdate.accepts(name, 1, 2, 2, null, null));
        assertFalse(CinemaUpdate.accepts(name, 1, 2, 2, ours, null));
    }
}
