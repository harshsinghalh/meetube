package com.newtube.mobile.stems;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.newtube.mobile.Profiles;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.ThemeMode;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Foreground-only mixer for user-selected, already separated stems. The same
 * worker owns import, seek, output and cleanup, including during rapid scrubs. */
public final class StemPlayerActivity extends Activity {
    private static final int PICK = 71;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final CancellationSignal cancellation = new CancellationSignal();
    private Future<?> loading;
    private StemBundle bundle; // worker only
    private volatile int generation, mix = StemMix.ALL;
    private int frames, rate, position;
    private boolean playing, dragging, registered;
    private String profile;
    private TextView play, open, status, time;
    private LinearLayout mixer;
    private SeekBar seek;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) pause();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        profile = Profiles.file("");
        if (Profiles.needsUnlock(this)) { finish(); return; }
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(change -> { if (change < 0) pause(); }, main)
                .build();
        makeViews();
        if (state == null) choose();
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private void makeViews() {
        int mode = ThemeMode.isLight(this) ? GlassTheme.SKY : GlassTheme.MIDNIGHT;
        GlassTheme theme = new GlassTheme(mode, Glass.isSolid(), true, 1);
        HableViews ui = new HableViews(this, theme, false);
        var bars = androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(theme.light);
        bars.setAppearanceLightNavigationBars(theme.light);
        FrameLayout stage = new FrameLayout(this);
        stage.setBackground(theme.wallpaper());
        stage.setFitsSystemWindows(true);
        ScrollView scroll = new ScrollView(this) {
            @Override protected void onMeasure(int width, int height) {
                if (MeasureSpec.getSize(width) > dp(620)) width = MeasureSpec.makeMeasureSpec(dp(620), MeasureSpec.EXACTLY);
                super.onMeasure(width, height);
            }
        };
        stage.addView(scroll, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        LinearLayout root = ui.box(true);
        root.setPadding(dp(16), dp(12), dp(16), dp(28));
        scroll.addView(root);
        LinearLayout header = ui.box(false);
        TextView title = ui.text("StemFusion", 25, theme.ink);
        title.setTypeface(ui.strong);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        ui.weight(header, title, 0);
        header.addView(ui.button("Close", this::finish));
        ui.add(root, header, 0);

        LinearLayout deck = ui.box(true);
        deck.setPadding(dp(18), dp(18), dp(18), dp(18));
        deck.setBackground(ui.pane(30, true));
        status = ui.text("Choose a .stemfusion file with four separated tracks.", 16, theme.ink);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(deck, status, 0);
        time = ui.text("", 14, theme.secondary);
        time.setGravity(Gravity.CENTER);
        ui.add(deck, time, 14);
        seek = new SeekBar(this);
        seek.setContentDescription("Playback position");
        seek.setMinimumHeight(dp(48));
        seek.setProgressTintList(ColorStateList.valueOf(theme.accent));
        seek.setThumbTintList(ColorStateList.valueOf(theme.ink));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                jump(bar.getProgress());
            }
            @Override public void onProgressChanged(SeekBar bar, int frame, boolean user) {
                if (!user) return;
                if (dragging) clock(frame);
                else jump(frame); // D-pad, keyboard and accessibility actions
            }
        });
        ui.add(deck, seek, 0);
        LinearLayout actions = ui.box(false);
        open = ui.button("Open file", this::choose);
        play = ui.button("Play", () -> { if (playing) pause(); else start(); });
        play.setSelected(true);
        ui.weight(actions, open, 0);
        ui.weight(actions, play, 10);
        ui.add(deck, actions, 4);
        ui.add(root, deck, 16);

        mixer = ui.box(true);
        mixer.setBackground(ui.pane(28, false));
        mixer.setPadding(dp(18), dp(8), dp(18), dp(16));
        StemPanel.controls(this, ui, mixer, true, mix, value -> mix = value);
        ui.add(root, mixer, 14);
        ui.add(root, ui.text("Mixing stays on this device. Closing the studio discards this mix and leaves your file unchanged.",
                14, theme.secondary), 16);
        ready(false);
        setContentView(stage);
    }

    private void ready(boolean available) {
        seek.setVisibility(available ? View.VISIBLE : View.GONE);
        time.setVisibility(available ? View.VISIBLE : View.GONE);
        play.setVisibility(available ? View.VISIBLE : View.GONE);
        mixer.setVisibility(available ? View.VISIBLE : View.GONE);
        open.setEnabled(true);
    }

    private void choose() {
        pause();
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), PICK);
        } catch (RuntimeException unavailable) {
            status.setText("No file picker is available.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != RESULT_OK || isFinishing()) return;
        Uri uri = data == null ? null : data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            status.setText("Choose a document from the system file picker.");
            return;
        }
        ready(false);
        frames = position = 0;
        open.setEnabled(false);
        status.setText("Checking four audio tracks…");
        loading = worker.submit(() -> load(uri));
    }

    private void load(Uri uri) {
        discard();
        try (var handle = getContentResolver().openAssetFileDescriptor(uri, "r", cancellation)) {
            if (handle == null) throw new IOException();
            InputStream input = handle.createInputStream();
            bundle = StemBundle.open(input, getCacheDir());
        } catch (IOException | RuntimeException error) {
            discard();
            main.post(() -> {
                if (isDestroyed()) return;
                status.setText(error instanceof StemBundle.LowSpace ? "Free up storage, then open the file again."
                        : "Couldn’t read a complete StemFusion v1 mix. Choose a file exported by the packer.");
                ready(false);
            });
            return;
        }
        StemBundle loaded = bundle;
        main.post(() -> {
            if (isDestroyed()) return;
            rate = loaded.rate;
            frames = loaded.frames;
            seek.setMax(frames);
            jump(0);
            String source = loaded.model.equals("user") ? "Imported stems" : "Stem Fission " + loaded.model;
            status.setText(source + "   ·   " + rate + " Hz");
            ready(true);
        });
    }

    private void discard() {
        if (bundle != null) {
            try { bundle.close(); } catch (IOException ignored) {}
            bundle = null;
        }
    }

    private static String elapsed(int seconds) {
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }

    private void clock(int frame) {
        time.setText(elapsed(frame / rate) + "   /   " + elapsed(frames / rate));
    }

    private void jump(int frame) {
        position = frame;
        seek.setProgress(frame);
        clock(frame);
        if (frame == frames) pause();
        else if (playing) stream();
    }

    private void start() {
        if (frames == 0) return;
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            status.setText("Audio is busy. Try Play again.");
            return;
        }
        if (position == frames) jump(0);
        playing = true;
        play.setText("Pause");
        status.setText("Playing   ·   " + rate + " Hz");
        stream();
    }

    private void pause() {
        if (!playing) return;
        ++generation;
        playing = false;
        play.setText("Play");
        status.setText("Paused   ·   " + rate + " Hz");
        audio.abandonAudioFocusRequest(focus);
    }

    private void stream() {
        int token = ++generation;
        int first = position;
        worker.execute(() -> {
            if (generation != token) return;
            boolean success;
            try {
                output(token, first);
                success = true;
            } catch (IOException | RuntimeException failed) {
                success = false;
            }
            boolean completed = success;
            main.post(() -> {
                if (token != generation) return;
                pause();
                if (completed) {
                    jump(frames);
                    status.setText("Finished   ·   " + rate + " Hz");
                } else status.setText("Audio output unavailable. Check the output device or try a different sample rate.");
            });
        });
    }

    private void output(int token, int first) throws IOException {
        int hz = bundle.rate, total = bundle.frames;
        int minimum = AudioTrack.getMinBufferSize(hz, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) throw new IOException();
        int block = Math.max(128, hz / 80);
        byte[][] channels = new byte[4][block * 4];
        short[] samples = new short[block * 2];
        StemMix processor = new StemMix(hz);
        processor.prime(mix);
        AudioTrack track = new AudioTrack.Builder().setAudioAttributes(attributes)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(minimum, 4 * block * 4)).build();
        try {
            if (Build.VERSION.SDK_INT >= 31 && total - first < track.getBufferSizeInFrames()) {
                track.setStartThresholdInFrames(total - first);
            }
            track.play();
            int next = first;
            long last = 0, deadline = Long.MAX_VALUE;
            while (generation == token) {
                if (next < total) {
                    int n = Math.min(block, total - next);
                    bundle.read(next, n, channels);
                    processor.separated(channels, samples, n, mix);
                    // A disconnected or stalled output must never hold up a
                    // newer seek, the next document or release on shutdown.
                    long stalledSince = 0;
                    for (int offset = 0; offset < n * 2 && generation == token;) {
                        int written = track.write(samples, offset, n * 2 - offset, AudioTrack.WRITE_NON_BLOCKING);
                        if (written < 0) throw new IOException();
                        if (written == 0) {
                            long now = SystemClock.uptimeMillis();
                            if (stalledSince == 0) stalledSince = now;
                            if (now - stalledSince >= 3000) throw new IOException();
                            SystemClock.sleep(4);
                            continue;
                        }
                        stalledSince = 0;
                        offset += written;
                    }
                    next += n;
                    if (next == total) deadline = SystemClock.uptimeMillis() + 3000;
                } else SystemClock.sleep(10);
                // Report what passed the playback head, not the prefilled buffer.
                int heard = Math.min(total, first + track.getPlaybackHeadPosition());
                if (heard == total) return;
                long now = SystemClock.uptimeMillis();
                if (now > deadline) throw new IOException();
                if (now - last >= 100) {
                    last = now;
                    main.post(() -> {
                        if (generation != token || dragging) return;
                        if (heard / rate != position / rate) clock(heard);
                        position = heard;
                        seek.setProgress(heard);
                    });
                }
            }
        } finally {
            try { track.pause(); track.flush(); } finally { track.release(); }
        }
    }

    @Override protected void onStart() {
        super.onStart();
        if (Profiles.needsUnlock(this) || !profile.equals(Profiles.file(""))) { finish(); return; }
        IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy, filter);
        registered = true;
    }

    @Override protected void onStop() {
        pause();
        if (registered) { unregisterReceiver(noisy); registered = false; }
        super.onStop();
    }

    @Override protected void onDestroy() {
        pause();
        cancellation.cancel();
        if (loading != null) loading.cancel(true);
        worker.execute(this::discard);
        worker.shutdown();
        super.onDestroy();
    }
}
