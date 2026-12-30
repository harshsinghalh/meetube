package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import androidx.activity.OnBackPressedCallback;
import androidx.media3.common.Player;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One activity and back stack. The optional AAR supplies its real Compose tree and player. */
final class AetherMode {
    private static final String ENTRY = "app.aether.LightingPane";
    private static Method control;
    private static boolean ownsQueue;
    private final MeeTuneActivity activity;
    private final OnBackPressedCallback back = new OnBackPressedCallback(true) {
        @Override public void handleOnBackPressed() { close(true); }
    };
    private View pane;
    private float oldRate;

    AetherMode(MeeTuneActivity activity) { this.activity = activity; }

    static boolean installed(Activity a) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        try { Class.forName(ENTRY, false, a.getClassLoader()); return true; }
        catch (ClassNotFoundException | LinkageError missing) { return false; }
    }

    static boolean preferred(Activity a) {
        return MeeTune.prefs(a).getBoolean("aether.preferred", false) && installed(a);
    }

    static void show(Activity a) {
        if (a instanceof MeeTuneActivity) ((MeeTuneActivity)a).aetherSettings();
    }

    static Bundle settings(Context context, Bundle patch) {
        try {
            return (Bundle)Class.forName(ENTRY).getMethod("settings", Context.class, Bundle.class)
                    .invoke(null, context, patch);
        } catch (ReflectiveOperationException | LinkageError failure) {
            android.util.Log.e("MeeTune","AETHER settings unavailable", failure);
            return null;
        }
    }

    static void open(Activity a) {
        if (a instanceof MeeTuneActivity) ((MeeTuneActivity)a).aether.mount(false);
        else a.startActivity(new android.content.Intent(a, MeeTuneActivity.class)
                .putExtra("lighting.mode", true));
    }

    static Bundle command(String action) {
        if (control == null) return null;
        try { return (Bundle)control.invoke(null, action); }
        catch (ReflectiveOperationException | LinkageError failure) {
            android.util.Log.e("MeeTune","AETHER playback unavailable", failure);
            return null;
        }
    }

    static void hostPlaying() {
        if (control != null) {
            ownsQueue = false;
            command("host");
        }
    }

    static Runnable observe(Runnable update) {
        if (!ownsQueue || control == null) return null;
        try { return (Runnable)control.getDeclaringClass().getMethod("observe", Runnable.class).invoke(null, update); }
        catch (ReflectiveOperationException | LinkageError failure) {
            android.util.Log.e("MeeTune", "Could not follow player", failure);
            return null;
        }
    }

    static Bundle mini() { return ownsQueue ? command("state") : null; }

    static List<Bundle> songs() {
        List<Bundle> queue = new ArrayList<>();
        Video current = MiniPlayerBridge.getVideo();
        if (current == null || !MeeTune.isMusic(current)) return queue;
        append(queue, current);
        Playlist list = Playlist.instance();
        Video selected = list.getCurrent();
        if (selected != null && java.util.Objects.equals(selected.videoId, current.videoId)) {
            List<Video> next = list.getAllAfterCurrent();
            if (next != null) for (Video video : next) append(queue, video);
        }
        return queue;
    }

    private static void append(List<Bundle> queue, Video video) {
        if (video == null || video.videoId == null) return;
        MusicApi.Item item = MeeTune.item(video);
        Bundle track = new Bundle();
        track.putString("id", item.videoId);
        track.putString("title", item.title);
        track.putString("artist", item.subtitle);
        track.putString("art", item.art);
        queue.add(track);
    }

    boolean visible() { return pane != null; }

    void mount(boolean now) {
        if (visible()) {
            if (now) command("now");
            return;
        }
        if (!installed(activity) || activity.isFinishing() || activity.isDestroyed()) return;
        var prefs = MeeTune.prefs(activity);
        Bundle flags = new Bundle();
        flags.putBoolean("intro", prefs.getBoolean("aether.intro", false));
        flags.putBoolean("now", now);
        oldRate = activity.getWindow().getAttributes().preferredRefreshRate;
        try {
            Class<?> entry = Class.forName(ENTRY);
            control = entry.getMethod("control", String.class);
            Player player = now || ownsQueue ? null : MiniPlayerBridge.getPlayer();
            Supplier<List<Bundle>> queue = AetherMode::songs;
            Consumer<String> actions = action -> {
                switch (action) {
                    case "next": MiniPlayerBridge.next(); break;
                    case "previous": MiniPlayerBridge.previous(); break;
                    case "back": close(true); break;
                    case "lyrics": LyricsStudio.show(activity, null); break;
                    case "settings": close(true); show(activity); break;
                }
            };
            pane = (View) entry.getMethod("mount", Activity.class, Bundle.class,
                    Player.class, Supplier.class, Consumer.class).invoke(null, activity, flags, player, queue, actions);
            activity.getOnBackPressedDispatcher().addCallback(back);
            activity.setMusicPaneVisible(true);
            pane.setTag("meetune.aether");
            activity.addContentView(pane, new ViewGroup.LayoutParams(-1, -1));
            if (prefs.getBoolean("aether.fast", true)) {
                var display = activity.getWindowManager().getDefaultDisplay();
                var power = activity.getSystemService(android.os.PowerManager.class);
                if (display != null && power != null && !power.isPowerSaveMode()) {
                    var current = display.getMode();
                    float rate = current.getRefreshRate();
                    for (var mode : display.getSupportedModes()) {
                        if (mode.getPhysicalHeight() == current.getPhysicalHeight()
                                && mode.getPhysicalWidth() == current.getPhysicalWidth())
                            rate = Math.max(rate, mode.getRefreshRate());
                    }
                    rate(rate);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            android.util.Log.e("MeeTune","Could not mount AETHER", failure);
            close(true);
            activity.setMusicPaneVisible(false);
            android.widget.Toast.makeText(activity,"AETHER couldn't open. Your queue is safe.",
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void rate(float value) {
        var attributes = activity.getWindow().getAttributes();
        if (attributes.preferredRefreshRate == value) return;
        attributes.preferredRefreshRate = value;
        activity.getWindow().setAttributes(attributes);
    }

    void close(boolean restore) {
        if (pane == null) return;
        Bundle state = command("state");
        ownsQueue = state != null;
        back.remove();
        if (pane.getParent() instanceof ViewGroup) ((ViewGroup)pane.getParent()).removeView(pane);
        pane = null;
        rate(oldRate);
        if (restore) activity.setMusicPaneVisible(false);
    }
}
