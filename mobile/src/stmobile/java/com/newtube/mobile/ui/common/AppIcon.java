package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * MEETUBE(app icon): the launcher icon picked in Settings > Customization. Each icon is an
 * {@code activity-alias} of SplashActivity (stmobile AndroidManifest, com.newtube.mobile.icon.*) and
 * exactly one is enabled. The in-app marks (Home's brand pill, the update sheet) follow the pick too;
 * the launch animation is the same for every icon (LaunchSplash). Only icons built into the APK can
 * be a launcher icon, so there is no upload-your-own (tried: it could only ever be a shortcut beside the real icon).
 *
 * <p>Disabling an alias makes Android close the task it started, and the system then refuses to
 * reopen the app from the background. So a pick is remembered here and applied either by the
 * Restart the pick offers ({@link #restart}: the app reopens through the new alias first, then the
 * old one is disabled) or once the app leaves the screen ({@link #applyPending}, from
 * onTrimMemory(UI_HIDDEN)).
 */
public final class AppIcon {
    /**
     * Alias names; the first is the default. The aliases keep their first names so a pick survives
     * updates; Settings shows the icons' own names.
     */
    public static final String DEFAULT = "Default";
    public static final String CLASSIC = "Classic";
    public static final String FANTASY = "Fantasy";
    public static final String GLASS_HEART = "GlassHeart";
    public static final String RUBY = "Ruby";
    public static final String PLAY = "Play";
    public static final String PLAY_DARK = "PlayDark";
    public static final String BLAZE = "Blaze";
    public static final String CHROME = "Chrome";
    public static final String RED_CRT = "RedCrt";
    public static final String PIXEL_PLAY = "PixelPlay";
    public static final String STARRY_NIGHT = "StarryNight";
    public static final String VICE_CITY = "ViceCity";
    private static final String[] ICONS = {DEFAULT, CLASSIC, FANTASY, GLASS_HEART, RUBY, PLAY, PLAY_DARK, BLAZE,
            RED_CRT, CHROME, PIXEL_PLAY, STARRY_NIGHT, VICE_CITY};
    // Per icon, in ICONS' order: launcher icon, brand-pill mark.
    private static final int[] LAUNCHERS = {R.mipmap.app_icon, R.mipmap.app_icon_classic, R.mipmap.app_icon_fantasy,
            R.mipmap.app_icon_glass_heart, R.mipmap.app_icon_ruby, R.mipmap.app_icon_play,
            R.mipmap.app_icon_play_dark, R.mipmap.app_icon_blaze, R.mipmap.app_icon_red_crt,
            R.mipmap.app_icon_chrome, R.mipmap.app_icon_pixel_play, R.mipmap.app_icon_starry_night,
            R.mipmap.app_icon_gta_vi};
    private static final int[] MARKS = {R.drawable.ic_meetube_mark_default, R.drawable.ic_meetube_mark_classic,
            R.drawable.ic_meetube_mark_art, R.drawable.ic_meetube_mark_glass_heart, R.drawable.ic_meetube_mark_ruby,
            R.drawable.ic_meetube_mark_play, R.drawable.ic_meetube_mark_play_dark, R.drawable.ic_meetube_mark_blaze,
            R.drawable.ic_meetube_mark_red_crt, R.drawable.ic_meetube_mark_chrome, R.drawable.ic_meetube_mark_pixel_play,
            R.drawable.ic_meetube_mark_starry_night, R.drawable.ic_meetube_mark_gta_vi};
    /**
     * Icon backgrounds, as alias suffixes; "" is Black, the default. Only the first {@link #PLAIN} icons
     * float on a background (each has an alias per background, e.g. RubyWhite); the rest are full pictures.
     */
    public static final String[] BACKGROUNDS = {"", "White", "Red", "Glass"};
    private static final int PLAIN = 8;
    private static final String[] ALIASES = new String[ICONS.length + PLAIN * (BACKGROUNDS.length - 1)];
    static {
        int n = 0;
        for (String icon : ICONS) {
            ALIASES[n++] = icon;
        }
        for (int i = 0; i < PLAIN; i++) {
            for (int b = 1; b < BACKGROUNDS.length; b++) {
                ALIASES[n++] = ICONS[i] + BACKGROUNDS[b];
            }
        }
    }
    private static final String PREFIX = "com.newtube.mobile.icon.";
    private static final String PREFS = "meetube_app_icon";
    private static final String KEY_REPAIR = "repair";
    private static final String KEY_PENDING = "pending";
    private static final String KEY_BACKGROUND = "background";
    /** Long enough for the relaunch to replace the old task's root before its alias goes. */
    private static final long DISABLE_DELAY_MS = 1_000;

    private AppIcon() {
    }

    /** The icon Settings shows: a pick waiting to be applied, else the enabled alias. */
    public static String current(Context context) {
        return base(currentAlias(context));
    }

    private static String currentAlias(Context context) {
        String pending = prefs(context).getString(KEY_PENDING, null);
        return valid(pending) ? pending : enabled(context);
    }

    /** The picked icon background, one of {@link #BACKGROUNDS}. */
    public static String background(Context context) {
        String background = prefs(context).getString(KEY_BACKGROUND, "");
        return java.util.Arrays.asList(BACKGROUNDS).contains(background) ? background : "";
    }

    public static void setBackground(Context context, String background) {
        if (!java.util.Arrays.asList(BACKGROUNDS).contains(background)) return;
        prefs(context).edit().putString(KEY_BACKGROUND, background).apply();
        setAlias(context, alias(current(context), background));
    }

    /** False for the full-picture icons, which have no background to change. */
    public static boolean hasBackground(Context context) {
        return index(current(context)) < PLAIN;
    }

    /** The picked icon as a launcher (adaptive) icon. */
    @DrawableRes
    public static int launcherIcon(Context context) {
        String alias = currentAlias(context);
        String bg = alias.substring(base(alias).length());
        int base = launcherIcon(base(alias));
        if (bg.isEmpty()) {
            return base;
        }
        Context app = context.getApplicationContext();
        return app.getResources().getIdentifier(app.getResources().getResourceEntryName(base) + "_"
                + bg.toLowerCase(java.util.Locale.ROOT), "mipmap", app.getPackageName());
    }

    @DrawableRes
    public static int launcherIcon(String icon) {
        return LAUNCHERS[index(icon)];
    }

    /** The picked icon's mark: the logo alone, without the launcher icon's square (widgets). */
    @DrawableRes
    public static int mark(Context context) {
        return MARKS[index(current(context))];
    }

    /**
     * The picked icon's mark, no background, as a notification's small icon. Stock Android draws its
     * outline in one colour; phones that draw small icons in colour show the mark itself.
     */
    public static androidx.core.graphics.drawable.IconCompat notificationIcon(Context context) {
        return androidx.core.graphics.drawable.IconCompat.createWithBitmap(android.graphics.BitmapFactory
                .decodeResource(context.getApplicationContext().getResources(), mark(context)));
    }

    /** Puts the picked icon in {@code view}: its mark ({@code mark}, the brand pill) or the launcher icon. */
    public static void show(ImageView view, boolean mark) {
        int i = index(current(view.getContext()));
        view.setImageResource(mark ? MARKS[i] : launcherIcon(view.getContext()));
    }

    public static void set(Context context, String icon) {
        setAlias(context, alias(icon, background(context)));
    }

    private static void setAlias(Context context, String icon) {
        if (!valid(icon) || icon.equals(currentAlias(context))) {
            return;
        }
        String pending = icon.equals(enabled(context)) ? null : icon;
        prefs(context).edit().putString(KEY_PENDING, pending).apply();
        if (context instanceof Activity) {
            syncTask((Activity) context);
        }
        if (pending != null && context instanceof Activity) {
            MobileSnackbar.show(context, context.getString(R.string.mobile_app_icon_pending),
                    context.getString(R.string.mobile_settings_restart), () -> restart((Activity) context));
        }
    }

    /**
     * Reopens the app through the picked alias and then disables the others. The relaunch must be
     * a NEW task rooted at the new alias: a task cleared and reused (CLEAR_TASK) keeps the old
     * alias as its origin, and the disable then closes it ("disabled-package").
     */
    public static void restart(Activity context) {
        String icon = prefs(context).getString(KEY_PENDING, null);
        if (!valid(icon) || !begin(context, icon)) return;
        PackageManager pm = context.getPackageManager();
        try {
            // Keep the old task's launcher enabled until Android roots the new task.
            pm.setComponentEnabledSetting(component(context, icon),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            sEnabled = icon;
            context.startActivity(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(component(context, icon))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
            context.finishAndRemoveTask();
        } catch (android.content.ActivityNotFoundException | SecurityException | IllegalArgumentException failed) {
            // Keep the launchable entry. Retry reconciliation on the next background transition.
            return;
        }
        Context app = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> reconcile(app, icon), DISABLE_DELAY_MS);
    }

    private static boolean valid(String icon) {
        return java.util.Arrays.asList(ALIASES).contains(icon);
    }

    /** Persist before changing the launcher. This runs only for an actual change. */
    private static boolean begin(Context context, String icon) {
        return prefs(context).edit().putString(KEY_REPAIR, icon).remove(KEY_PENDING).commit();
    }

    public static void recover(Context context) {
        String interrupted = prefs(context).getString(KEY_REPAIR, null);
        if (valid(interrupted)) reconcile(context, interrupted);
    }

    public static void applyPending(Context context) {
        String icon = prefs(context).getString(KEY_PENDING, null);
        if (valid(icon)) {
            if (begin(context, icon)) reconcile(context, icon);
        } else if (prefs(context).contains(KEY_REPAIR)) {
            recover(context);
        } else {
            syncCar(context, enabled(context), false);
        }
    }

    private static void reconcile(Context context, String icon) {
        // A delayed callback from the last relaunch must not undo a later pick.
        if (!icon.equals(prefs(context).getString(KEY_REPAIR, null))) return;
        PackageManager pm = context.getPackageManager();
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                AtomicSwitch.apply(context, icon);
            } else {
                pm.setComponentEnabledSetting(component(context, icon),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
                for (String other : ALIASES) {
                    if (!other.equals(icon)) pm.setComponentEnabledSetting(component(context, other),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                }
            }
            sEnabled = icon;
            syncCar(context, icon, true);
            prefs(context).edit().remove(KEY_REPAIR).apply();
        } catch (SecurityException | IllegalArgumentException unsupported) {
            // Leave the journal intact. No fallback that disables the old alias first.
        }
    }

    @android.annotation.TargetApi(33)
    private static final class AtomicSwitch {
        static void apply(Context context, String icon) {
            java.util.List<PackageManager.ComponentEnabledSetting> settings = new java.util.ArrayList<>();
            for (String other : ALIASES) {
                int state = other.equals(icon) ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
                settings.add(new PackageManager.ComponentEnabledSetting(component(context, other), state,
                        PackageManager.DONT_KILL_APP));
            }
            context.getPackageManager().setComponentEnabledSettings(settings);
        }
    }

    /**
     * Android Auto shows the car service's own icon (stmobile AndroidManifest, CarMediaService.*), so
     * the service copy with the picked icon is enabled and the rest disabled. The default icon keeps
     * MeeTune's; the car shows a full-colour icon without the picked background.
     */
    private static void syncCar(Context context, String alias, boolean reconcile) {
        int pick = index(base(alias));
        PackageManager pm = context.getPackageManager();
        int state = pm.getComponentEnabledSetting(car(context, pick));
        // After interruption the correct service and a previous service can both be enabled.
        if (!reconcile && (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || (pick == 0 && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT))) {
            return;
        }
        pm.setComponentEnabledSetting(car(context, pick),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (int i = 0; i < ICONS.length; i++) {
            if (i != pick) {
                pm.setComponentEnabledSetting(car(context, i),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            }
        }
    }

    private static ComponentName car(Context context, int icon) {
        String service = com.newtube.mobile.car.CarMediaService.class.getName();
        return new ComponentName(context.getPackageName(), icon == 0 ? service : service + "$" + ICONS[icon]);
    }

    /**
     * Recents and the task switcher show the picked icon. Without this they take the manifest's
     * application icon - the default one - for every task not started from the launcher alias.
     */
    @SuppressWarnings("deprecation")
    public static void syncTask(Activity activity) {
        if (Build.VERSION.SDK_INT >= 28) {
            activity.setTaskDescription(new ActivityManager.TaskDescription(null, launcherIcon(activity)));
        }
    }

    /** True for one of the built-in icons (an imported settings file names one). */
    public static boolean exists(String icon) {
        return java.util.Arrays.asList(ICONS).contains(icon);
    }

    /** {@code icon}'s place in ICONS; an unknown name (a pick from a later version) is the default. */
    private static int index(String icon) {
        for (int i = 0; i < ICONS.length; i++) {
            if (ICONS[i].equals(icon)) {
                return i;
            }
        }
        return 0;
    }

    /** {@code icon}'s alias on {@code background}; a full-picture icon has only its own. */
    private static String alias(String icon, String background) {
        return index(icon) < PLAIN && exists(icon) ? icon + background : icon;
    }

    /** The icon an alias shows, without its background suffix. */
    private static String base(String alias) {
        for (int b = 1; b < BACKGROUNDS.length; b++) {
            String rest = alias.endsWith(BACKGROUNDS[b])
                    ? alias.substring(0, alias.length() - BACKGROUNDS[b].length()) : null;
            if (rest != null && exists(rest)) {
                return rest;
            }
        }
        return alias;
    }

    /**
     * MEETUBE: the enabled alias, asked once per process. Each ask was a binder call per alias, ~200 ms
     * of the main thread in every activity's onCreate (the player's too, as a song opened).
     */
    private static volatile String sEnabled;

    private static String enabled(Context context) {
        if (sEnabled != null) {
            return sEnabled;
        }
        PackageManager pm = context.getPackageManager();
        for (String icon : ALIASES) {
            int state = pm.getComponentEnabledSetting(component(context, icon));
            if (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ? DEFAULT.equals(icon)
                    : state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return sEnabled = icon;
            }
        }
        return sEnabled = DEFAULT;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static ComponentName component(Context context, String icon) {
        return new ComponentName(context.getPackageName(), PREFIX + icon);
    }
}
