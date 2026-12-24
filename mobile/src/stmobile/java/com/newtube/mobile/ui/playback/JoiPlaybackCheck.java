package com.newtube.mobile.ui.playback;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.Window;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Measures this window only, on request. Does not capture audio, images or track metadata. */
final class JoiPlaybackCheck implements Window.OnFrameMetricsAvailableListener, Runnable {
    private final Activity activity;
    private final IntConsumer step;
    private final Runnable restore;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Sample steady = new Sample(), changes = new Sample();
    private Sample sample;
    private int index = -2;
    private boolean stopped;
    private long start, split;
    private float hz;

    JoiPlaybackCheck(Activity host, IntConsumer step, Runnable restore) {
        this.activity = host;
        this.step = step;
        this.restore = restore;
    }

    void start() {
        activity.getWindow().addOnFrameMetricsAvailableListener(this, main);
        step.accept(4);
        if (!stopped) main.postDelayed(this, 1000);
    }

    @Override public void run() {
        if (stopped) return;
        if (activity.isFinishing() || activity.isDestroyed()) { stop(false); return; }
        if (++index == -1) {
            hz = activity.getWindowManager().getDefaultDisplay().getRefreshRate();
            start = SystemClock.uptimeMillis();
            sample = steady;
            main.postDelayed(this, 6000);
        } else if (index < 15) {
            if (index == 0) {
                split = SystemClock.uptimeMillis();
                sample = changes;
            }
            step.accept(index % 5);
            if (!stopped) main.postDelayed(this, 950);
        } else stop(true);
    }

    @Override public void onFrameMetricsAvailable(Window w, FrameMetrics f, int lost) {
        if (sample == null || stopped) return;
        long deadline = Build.VERSION.SDK_INT >= 31 ? f.getMetric(FrameMetrics.DEADLINE) : 0;
        sample.add(f.getMetric(FrameMetrics.TOTAL_DURATION), deadline, lost);
    }

    void stop(boolean done) {
        if (stopped) return;
        stopped = true;
        main.removeCallbacks(this);
        activity.getWindow().removeOnFrameMetricsAvailableListener(this);
        restore.run();
        if (!done || activity.isFinishing() || activity.isDestroyed()) return;
        String report = "MeeTune Joi · Android " + Build.VERSION.SDK_INT + " · " + Math.round(hz)
                + " Hz at start\n\nArtwork  " + steady.line(split - start)
                + "\n\n15 transitions  " + changes.line(0)
                + "\n\nWindow callbacks include other UI work. Delivered frames on the panel can differ.";
        new AlertDialog.Builder(activity).setTitle("Joi smoothness").setMessage(report)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton("Copy report", (d,i) -> activity.getSystemService(ClipboardManager.class)
                        .setPrimaryClip(ClipData.newPlainText("Joi smoothness",report))).show();
    }

    static final class Sample {
        private final long[] durations = new long[6000];
        private int count, dropped, missed, known;
        void add(long duration, long deadline, int lost) {
            dropped += lost;
            if (duration <= 0 || count >= durations.length) { dropped++; return; }
            durations[count++] = duration;
            if (deadline > 0) {
                known++;
                if (duration > deadline) missed++;
            }
        }

        String line(long ms) {
            if (count == 0) return "No frame data";
            Arrays.sort(durations,0,count);
            double p95 = durations[(count * 95 - 1) / 100] / 1000000d;
            return String.format(Locale.ROOT,"%d samples · %.1f ms p95",count,p95)
                    + (ms > 0 ? String.format(Locale.ROOT," · %.1f frames/s recorded",count*1000d/ms) : "")
                    + (known == 0 ? "" : "\n" + missed + "/" + known + " late")
                    + "\n" + dropped + " missing samples";
        }
    }
}
