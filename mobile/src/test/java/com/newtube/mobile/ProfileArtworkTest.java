package com.newtube.mobile;

import android.app.Application;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ProfileArtworkTest {
    @Test public void wipeOnlyDeletesTheChosenProfilesArtwork() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        File root = app.getCacheDir();
        for (String scope : new String[]{"", "p1~", "p11~"}) {
            File folder = new File(root,scope+"mee-motion-v1");
            assertTrue(folder.mkdirs() || folder.isDirectory());
            assertTrue(new File(folder,"clip.mp4").createNewFile());
        }
        ProfileData.wipe(app,"");
        ProfileData.wipe(app,"p1~");
        assertFalse(new File(root,"p1~mee-motion-v1").exists());
        assertTrue(new File(root,"mee-motion-v1/clip.mp4").isFile());
        assertTrue(new File(root,"p11~mee-motion-v1/clip.mp4").isFile());
    }
}
