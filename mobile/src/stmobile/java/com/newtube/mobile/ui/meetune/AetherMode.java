package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;

/** Route only deliberate music launches. Links and existing sessions stay with their original player. */
final class AetherMode {
    private static final String[] FLAGS = {"preferred", "intro", "fast", "reduce"};
    private static final boolean[] INITIAL = {false, true, true, false};
    private static Intent target(Activity a) {
        return new Intent().setClassName(a, "app.aether.MainActivity");
    }
    static boolean installed(Activity a) {
        return android.os.Build.VERSION.SDK_INT >= 29 && target(a).resolveActivityInfo(a.getPackageManager(), 0) != null;
    }
    static boolean preferred(Activity a) {
        return MeeTune.prefs(a).getBoolean("aether.preferred", false) && installed(a);
    }
    static void show(Activity a) {
        SharedPreferences prefs = MeeTune.prefs(a);
        boolean[] values = new boolean[FLAGS.length];
        for (int i = 0; i < FLAGS.length; ++i) values[i] = prefs.getBoolean("aether." + FLAGS[i], INITIAL[i]);
        new android.app.AlertDialog.Builder(a).setTitle("AETHER  ·  3.2")
            .setMultiChoiceItems(new String[]{"Open by default from MeeTube", "Opening film", "High refresh rate", "Reduce motion"},
                values, (dialog, i, checked) -> values[i] = checked)
            .setPositiveButton("Open AETHER", (d,w) -> { save(prefs,values); if (AetherModels.available(a)) open(a); else AetherModels.offer(a); })
            .setNeutralButton("Save", (d,w) -> save(prefs,values))
            .setNegativeButton(android.R.string.cancel,null).show();
    }
    private static void save(SharedPreferences prefs, boolean[] values) {
        SharedPreferences.Editor edit = prefs.edit();
        for (int i = 0; i < FLAGS.length; i++) edit.putBoolean("aether." + FLAGS[i], values[i]);
        edit.apply();
    }
    static void open(Activity a) {
        if (!installed(a)) return;
        Intent intent = target(a);
        for (int i=1; i<FLAGS.length; ++i) intent.putExtra("lighting." + FLAGS[i],
                MeeTune.prefs(a).getBoolean("aether." + FLAGS[i], INITIAL[i]));
        androidx.media3.common.Player player = MiniPlayerBridge.getPlayer();
        if (player != null) player.pause();
        a.startActivity(intent);
    }
}
