package com.newtube.mobile.cinema;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;

/** Persistent, fork-owned preferences. Never rewrite the upstream player's settings. */
public final class Cinema {
    // Give upgrades the continuous strip, even if the old "segments" switch was on.
    // The old choice stays stored. Only a new, explicit opt-in draws blocks.
    public static final String LED_SEGMENTS = "individual_leds";

    private Cinema() {}

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("meetube_cinema", Context.MODE_PRIVATE);
    }

    public static boolean enabled(SharedPreferences p, String option) {
        return !p.getBoolean("safe", false) && p.getBoolean(option, true);
    }

    public static boolean motion(Context c, String group) {
        SharedPreferences p = prefs(c);
        return enabled(p, "motion") && p.getBoolean(group, true) && animations(c);
    }

    static boolean animations(Context c) {
        return Build.VERSION.SDK_INT >= 26 ? ValueAnimator.areAnimatorsEnabled()
                : Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0;
    }

    public static boolean conserve(Context c) {
        PowerManager power = c.getSystemService(PowerManager.class);
        return power.isPowerSaveMode() || (Build.VERSION.SDK_INT >= 29 &&
                power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE);
    }

    public static boolean lowMemory(Context c) {
        return c.getSystemService(ActivityManager.class).isLowRamDevice();
    }

    @SuppressWarnings("deprecation")
    public static Display display(Context c) {
        return c.getSystemService(WindowManager.class).getDefaultDisplay();
    }

    public static String capabilities(Context c) {
        Display d = display(c);
        boolean wide = Build.VERSION.SDK_INT >= 26 && d.isWideColorGamut();
        return Math.round(d.getRefreshRate()) + " Hz · " + (wide ? "Wide gamut" : "Standard gamut")
                + (d.getHdrCapabilities().getSupportedHdrTypes().length == 0 ? " · SDR" : " · HDR capable")
                + (conserve(c) ? " · Power limits active" : "");
    }
}
