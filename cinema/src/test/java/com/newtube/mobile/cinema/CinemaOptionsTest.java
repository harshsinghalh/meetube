package com.newtube.mobile.cinema;

import android.app.Application;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import static org.junit.Assert.*;

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class CinemaOptionsTest {
    @Test public void settingsRowsUseTheirOwnSwitch() {
        Application app = RuntimeEnvironment.getApplication();
        FrameLayout row = new FrameLayout(app);
        TextView title = new TextView(app);
        title.setId(R.id.settings_row_title);
        row.addView(title);
        row.setClickable(true);
        Cinema.prefs(app).edit().putBoolean("switches",false).commit();
        SakugaMotion.tap(row);
        assertNull(row.getAnimation());
        Cinema.prefs(app).edit().putBoolean("switches",true).putBoolean("buttons",false).commit();
        SakugaMotion.tap(row);
        assertTrue(row.getAnimation() instanceof SakugaMotion);
        row.clearAnimation();
        Cinema.prefs(app).edit().putBoolean("safe",true).commit();
        SakugaMotion.tap(row);
        assertNull(row.getAnimation());
        assertTrue(Cinema.prefs(app).getBoolean("switches",false));
    }

    @Test public void noCaptureIfNeitherEdgeIsEnabled() {
        Application app = RuntimeEnvironment.getApplication();
        FrameLayout host = new FrameLayout(app);
        Cinema.prefs(app).edit().putBoolean("left",false).putBoolean("right",false).commit();
        assertNull(LightStrip.attach(host, host, () -> null, () -> true));
        assertEquals(0,host.getChildCount());
    }
}
