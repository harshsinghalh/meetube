package com.newtube.mobile.ui.aurora;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;
import com.newtube.mobile.ui.meetune.MeeTune;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;

import java.util.Locale;
import java.util.function.IntConsumer;

import static com.newtube.mobile.ui.aurora.ArtworkOptions.*;

/** Full-window settings with immediate application. No storage, network or microphone permission. */
public final class ArtworkSettings {
    public static void show(Activity activity) {
        var video = MiniPlayerBridge.getVideo();
        show(activity, video != null && MeeTune.isMusic(video) ? video.videoId : null);
    }

    public static void show(Activity activity, String trackId) {
        if (!activity.isFinishing() && !activity.isDestroyed()) new ArtworkSettings(activity, trackId).open();
    }

    private final Activity owner;
    private final Dialog dialog;
    private final String track;
    private final ArtworkOptions options;
    private final SharedPreferences prefs;
    private final ArtworkStore store;
    private ActivityResultLauncher<String[]> picker;
    private CancellationSignal importSignal;
    private ArtworkPreview preview;
    private HableViews ui;
    private GlassTheme theme;
    private ScrollView scroll;
    private LinearLayout page;
    private TextView status, usage, remove, choose;
    private boolean importing;
    private int generation;

    private ArtworkSettings(Activity owner, String id) {
        this.owner = owner;
        track = com.newtube.mobile.Profiles.hidesBackgroundWork() ? null : trackKey(id);
        dialog = new Dialog(owner, android.R.style.Theme_DeviceDefault_NoActionBar);
        options = new ArtworkOptions(owner);
        options.read(track);
        prefs = options.prefs;
        store = new ArtworkStore(owner, prefs);
    }

    private void open() {
        if (track != null && owner instanceof ComponentActivity activity) {
            String key = "aurora.document." + java.util.UUID.randomUUID();
            picker = activity.getActivityResultRegistry().register(key,
                    new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || !dialog.isShowing() || importing) return;
                importing = true;
                importSignal = new CancellationSignal();
                status.setText("Checking the selected video…");
                updateButtons();
                store.add(track, uri, importSignal, message -> {
                    if (!dialog.isShowing()) return;
                    importing = false;
                    status.setText(message);
                    maintain(false);
                });
            });
        }
        if (owner instanceof androidx.lifecycle.LifecycleOwner lifecycle) {
            androidx.lifecycle.DefaultLifecycleObserver observer = new androidx.lifecycle.DefaultLifecycleObserver() {
                @Override public void onDestroy(androidx.lifecycle.LifecycleOwner source) { dialog.dismiss(); }
            };
            lifecycle.getLifecycle().addObserver(observer);
            dialog.setOnDismissListener(d -> {
                lifecycle.getLifecycle().removeObserver(observer);
                dispose();
            });
        } else dialog.setOnDismissListener(d -> dispose());
        Window window = dialog.getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setStatusBarColor(Color.TRANSPARENT);
        build(0);
        dialog.show();
        window.setLayout(-1, -1);
    }

    private void dispose() {
        if (picker != null) picker.unregister();
        if (importSignal != null) importSignal.cancel();
    }

    private int dp(float n) { return Math.round(n * owner.getResources().getDisplayMetrics().density); }

    private void build(int position) {
        generation++;
        options.read(track);
        int mode = Math.max(0, Math.min(2, prefs.getInt("surface", GlassTheme.AMOLED)));
        theme = new GlassTheme(mode, Glass.isSolid(), !options.reduced, 1);
        ui = new HableViews(owner, theme, true);
        LinearLayout root = ui.box(true);
        root.setBackground(theme.wallpaper());
        var bars = WindowCompat.getInsetsController(dialog.getWindow(), dialog.getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(theme.light);
        bars.setAppearanceLightNavigationBars(theme.light);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            var edge = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int gutter = Math.max(0, (v.getWidth() - edge.left - edge.right - dp(612)) / 2);
            v.setPadding(edge.left + gutter, edge.top, edge.right + gutter, edge.bottom);
            return insets;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) ViewCompat.requestApplyInsets(v);
        });

        LinearLayout top = ui.box(false);
        top.setPadding(dp(20), dp(10), dp(16), dp(10));
        TextView title = heading("Animated Artwork", 23);
        ui.weight(top, title, 0);
        TextView done = ui.button("Done", dialog::dismiss);
        done.setSelected(true);
        top.addView(done);
        ui.add(root, top, 0);
        scroll = new ScrollView(owner);
        scroll.setVerticalScrollBarEnabled(false);
        page = ui.box(true);
        page.setPadding(dp(16), dp(4), dp(16), dp(36));
        scroll.addView(page, new FrameLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        preview = new ArtworkPreview(owner, options);
        preview.setBackground(ui.pane(26, true));
        preview.setClipToOutline(true);
        int height = Math.min(320, Math.max(150, (owner.getResources().getConfiguration().screenWidthDp - 32) * 5 / 8));
        page.addView(preview, new LinearLayout.LayoutParams(-1, dp(height)));
        LinearLayout main = card(null);
        toggle(main, "Animate album covers", "enabled", false);
        note(main, "Use local artwork in Now Playing. Turn off to restore MeeTune’s usual Canvas settings.");
        toggle(main, "Volume slider in full controls", "volume", true);
        ui.add(main, heading("Default scene", 16), 17);
        choice(main, EFFECTS, prefs.getInt("scene", 0), v -> set("scene", v));
        note(main, "Automatic uses each cover’s colours. Uncertain matches get soft ambient light.");

        if (track != null) track();
        LinearLayout layers = card("Layers");
        slider(layers, "Intensity", "intensity", options.intensity);
        slider(layers, "Leaf density", "density", options.density);
        toggle(layers, "Depth", "depth", true);
        toggle(layers, "Background motion", "back", true);
        toggle(layers, "Foreground motion", "front", true);
        toggle(layers, "Follow the bass", "reactive", false);
        note(layers, "Uses playback levels when available. No microphone needed.");

        LinearLayout motion = card("Motion");
        toggle(motion, "Pause with music", "pause", true);
        toggle(motion, "Reduce motion", "reduce", false);
        toggle(motion, "Save battery", "save", false);
        ui.add(motion, heading("Frame rate", 16), 15);
        choice(motion, new String[]{"Auto", "30 fps", "Up to 120"}, options.rate, v -> set("rate", v));
        note(motion, "Auto targets 60 fps. Battery saver and the 30 fps setting use lighter effects and skip video. Heat or reduced motion can stop all effects.");

        LinearLayout local = card("Local video");
        toggle(local, "Prefer imported loops", "local", true);
        note(local, "A saved video takes priority over the scene. Aurora never fetches a video from the internet. Choose a track’s menu to add or remove its loop.");
        usage = ui.text("Checking storage…", 15, theme.ink);
        ui.add(local, usage, 18);
        int size = prefs.getInt(CACHE, 128);
        choice(local, new String[]{"64 MB", "128 MB", "256 MB", "512 MB"},
                size == 64 ? 0 : size == 256 ? 2 : size == 512 ? 3 : 1, i -> {
                    set(CACHE, 64 << i);
                    maintain(false);
                });
        note(local, "Older loops are evicted first. Android can reclaim this cache when storage is low.");
        ui.add(local, ui.button("Clear artwork cache", () -> confirm("Remove all imported loops?",
                "Your original videos and scene preferences will stay on this device.", "Clear", () -> maintain(true))), 12);

        LinearLayout look = card("Settings appearance");
        choice(look, new String[]{"Midnight", "Sky", "AMOLED"}, mode, i -> {
            prefs.edit().putInt("surface", i).apply();
            build(scroll.getScrollY());
        });
        ui.add(page, ui.button("Reset artwork settings", () -> confirm("Restore defaults?",
                "Resets effects for every song and turns off Aurora. Saved videos stay in the cache.", "Reset", this::reset)), 18);
        dialog.setContentView(root);
        if (position > 0) scroll.post(() -> scroll.scrollTo(0, position));
        maintain(false);
    }

    private void track() {
        LinearLayout local = card("This track");
        String key = TRACK + track;
        String[] names = new String[EFFECTS.length + 1];
        names[0] = "Default";
        System.arraycopy(EFFECTS, 0, names, 1, EFFECTS.length);
        choice(local, names, prefs.getInt(key, -1) + 1, i -> {
            if (i == 0) {
                prefs.edit().remove(key).apply();
                changed();
            } else set(key, i - 1);
        });
        if (picker == null) return;
        status = ui.text(importing ? "Checking the selected video…" : "Choose a video you can use. MP4 up to 32 MB, 30 seconds and 1080p.", 14, theme.secondary);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(local, status, 10);
        choose = ui.button("Choose MP4", () -> {
            try { picker.launch(new String[]{"video/mp4"}); }
            catch (android.content.ActivityNotFoundException failure) { status.setText("No document picker is available."); }
        });
        ui.add(local, choose, 12);
        remove = ui.button("Remove this loop", () -> {
            prefs.edit().remove(MOVIE + track).apply();
            status.setText("Loop removed from this track.");
            maintain(false);
        });
        ui.add(local, remove, 6);
        updateButtons();
    }

    private void updateButtons() {
        if (choose == null) return;
        boolean saved = prefs.contains(MOVIE + track);
        choose.setText(importing ? "Importing…" : saved ? "Replace MP4" : "Choose MP4");
        choose.setEnabled(!importing);
        remove.setVisibility(saved && !importing ? View.VISIBLE : View.GONE);
    }

    private void maintain(boolean clear) {
        int seq = generation;
        store.maintain(clear, bytes -> {
            if (generation != seq || !dialog.isShowing()) return;
            usage.setText(String.format(Locale.getDefault(), "%.1f MB used", bytes / (float)ArtworkStore.MB));
            updateButtons();
            if (clear && status != null) status.setText("Imported loops cleared.");
        });
    }

    private void reset() {
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) if (!key.startsWith(MOVIE)) editor.remove(key);
        editor.apply();
        build(0);
    }

    private void confirm(String title, String description, String action, Runnable confirm) {
        new AlertDialog.Builder(owner).setTitle(title).setMessage(description)
                .setPositiveButton(action, (d, i) -> confirm.run()).setNegativeButton(android.R.string.cancel, null).show();
    }

    private TextView heading(String text, int size) {
        TextView label = ui.text(text, size, theme.ink);
        label.setTypeface(ui.strong);
        ViewCompat.setAccessibilityHeading(label, true);
        return label;
    }

    private LinearLayout card(String title) {
        LinearLayout pane = ui.box(true);
        pane.setPadding(dp(16),dp(14),dp(16),dp(17));
        pane.setBackground(ui.pane(25, false));
        if (title != null) ui.add(pane, heading(title, 19), 0);
        ui.add(page, pane, 14);
        return pane;
    }

    private void note(LinearLayout parent, String text) {
        TextView help = ui.text(text, 14, theme.secondary);
        help.setLineSpacing(dp(2), 1);
        ui.add(parent, help, 6);
    }

    private void changed() {
        options.read(track);
        preview.refresh();
    }

    private void set(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        changed();
    }

    private void toggle(LinearLayout parent, String label, String key, boolean fallback) {
        ui.add(parent, ui.switchControl(label, prefs.getBoolean(key, fallback), checked -> {
            prefs.edit().putBoolean(key, checked).apply();
            changed();
        }), 0);
    }

    private void choice(LinearLayout parent, String[] entries, int selected, IntConsumer change) {
        HableViews.Choices row = ui.choices(entries, () -> {}, change::accept);
        row.select(Math.max(0, Math.min(selected, entries.length - 1)));
        ui.add(parent, row, 10);
    }

    private void slider(LinearLayout parent, String label, String key, int current) {
        LinearLayout head = ui.box(false);
        ui.weight(head, ui.text(label, 15, theme.ink), 0);
        TextView value = ui.text(current + "%", 15, theme.secondary);
        value.setGravity(Gravity.END);
        head.addView(value);
        ui.add(parent, head, 15);
        SeekBar bar = new SeekBar(owner);
        bar.setContentDescription(label);
        bar.setMax(100);
        bar.setProgress(current);
        bar.setMinimumHeight(dp(48));
        ColorStateList color = ColorStateList.valueOf(theme.light ? theme.accentInk : theme.accent);
        bar.setProgressTintList(color);
        bar.setThumbTintList(color);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) {
                dragging = false;
                set(key, b.getProgress());
            }
            @Override public void onProgressChanged(SeekBar b, int n, boolean user) {
                if (!user) return;
                value.setText(n + "%");
                if (!dragging) set(key, n);
                else {
                    if ("intensity".equals(key)) options.intensity = n; else options.density = n;
                    preview.refresh();
                }
            }
        });
        ui.add(parent, bar, 0);
    }
}
