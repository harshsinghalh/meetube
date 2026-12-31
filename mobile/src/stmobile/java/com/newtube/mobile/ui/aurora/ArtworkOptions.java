package com.newtube.mobile.ui.aurora;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static com.newtube.mobile.ui.aurora.ArtworkScene.Effect;

/** Aurora owns this file. Existing artwork and player settings are left intact on rollback. */
final class ArtworkOptions {
    static final String[] EFFECTS = {"Auto", "Ambient", "Autumn", "Ocean", "Static"};
    static final String CACHE = "cacheMb", MOVIE = "movie.", TRACK = "scene.";
    final SharedPreferences prefs;
    boolean volume, enabled, depth, back, front, pause, reactive, save, reduced, local;
    int intensity, density, rate;
    Effect effect;
    String digest;

    ArtworkOptions(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(
                com.newtube.mobile.Profiles.file("aurora_art"), Context.MODE_PRIVATE);
        read(null);
    }

    void read(String key) {
        enabled = prefs.getBoolean("enabled", false);
        volume = prefs.getBoolean("volume", true);
        depth = prefs.getBoolean("depth", true);
        back = prefs.getBoolean("back", true);
        front = prefs.getBoolean("front", true);
        pause = prefs.getBoolean("pause", true);
        reactive = prefs.getBoolean("reactive", false);
        save = prefs.getBoolean("save", false);
        reduced = prefs.getBoolean("reduce", false);
        local = prefs.getBoolean("local", true);
        intensity = clamp(prefs.getInt("intensity", 65), 100);
        density = clamp(prefs.getInt("density", 55), 100);
        rate = clamp(prefs.getInt("rate", 0), 2);
        int which = prefs.getInt("scene", 0);
        if (key != null) which = prefs.getInt(TRACK + key, which);
        effect = Effect.values()[clamp(which, EFFECTS.length - 1)];
        digest = key == null ? null : prefs.getString(MOVIE + key, null);
    }

    private static int clamp(int n, int max) { return Math.max(0, Math.min(n, max)); }

    boolean motion() { return enabled && !reduced && effect != Effect.STILL; }

    boolean video() { return motion() && local && !save && rate != 1; }

    static String trackKey(String id) {
        if (id == null || id.isEmpty()) return null;
        return key(sha().digest(id.getBytes(StandardCharsets.UTF_8)));
    }

    static MessageDigest sha() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    static String key(byte[] digest) {
        return Base64.encodeToString(digest, Base64.NO_WRAP | Base64.NO_PADDING | Base64.URL_SAFE);
    }
}
