package com.newtube.mobile.ui.common;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,34},application=Application.class)
public class AppIconSwitchTest {
    @Test public void repeatedSwitchAndInterruptedRelaunch() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        var prefs = app.getSharedPreferences("meetube_app_icon",0);
        var field = AppIcon.class.getDeclaredField("ALIASES");
        field.setAccessible(true);
        String[] aliases = (String[]) field.get(null);
        for (int step=0; step < 2*aliases.length; step++) {
            String alias = aliases[step % aliases.length];
            if (step % 2 == 0) {
                prefs.edit().putString("pending",alias).apply();
                AppIcon.applyPending(app);
            } else {
                prefs.edit().putString("repair",alias).apply();
                AppIcon.recover(app);
            }
            assertFalse(prefs.contains("repair"));
            for (String entry : aliases) {
                ComponentName cn = new ComponentName(app.getPackageName(),"com.newtube.mobile.icon."+entry);
                assertEquals(entry,alias.equals(entry) ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,app.getPackageManager().getComponentEnabledSetting(cn));
            }
        }
        AppIcon.setBackground(app, "");
        AppIcon.set(app, AppIcon.DEFAULT);
        AppIcon.applyPending(app);
        prefs.edit().putString("pending","Invalid").apply();
        assertEquals(AppIcon.DEFAULT,AppIcon.current(app));
    }

    @Test public void interruptedSwitchDisablesOldCarService() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        var method = AppIcon.class.getDeclaredMethod("car", Context.class, int.class);
        method.setAccessible(true);
        ComponentName old = (ComponentName) method.invoke(null, app, 1);
        ComponentName selected = (ComponentName) method.invoke(null, app, 0);
        PackageManager pm = app.getPackageManager();
        pm.setComponentEnabledSetting(old, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        pm.setComponentEnabledSetting(selected, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        app.getSharedPreferences("meetube_app_icon", 0).edit().putString("repair", AppIcon.DEFAULT).apply();
        AppIcon.recover(app);
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(old));
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(selected));
    }
}
