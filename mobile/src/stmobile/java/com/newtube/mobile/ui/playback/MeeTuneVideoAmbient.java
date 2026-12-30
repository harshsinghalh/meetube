package com.newtube.mobile.ui.playback;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.TextureView;
import android.view.WindowManager;

import com.newtube.mobile.ui.common.SheetGlass;

import java.util.function.Consumer;

/**
 * Read the visible music video at ambient resolution and blur it away from the
 * UI thread. At most one frame is in flight. Never let a detached player or a
 * previous song replace the current artwork.
 */
final class MeeTuneVideoAmbient {
    private static final class Worker {
        static final Handler handler;
        static {
            HandlerThread thread = new HandlerThread("MeeTune ambient", Process.THREAD_PRIORITY_BACKGROUND);
            thread.start();
            handler = new Handler(thread.getLooper());
        }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private int generation;
    private boolean busy;
    private Bitmap last;
    private int lastHeight;

    void reset() {
        generation++;
        last = null;
    }

    private static boolean eligible(TextureView view) {
        if (!view.isShown() || !view.isAvailable() || view.getWindowVisibility() != TextureView.VISIBLE) return false;
        if (view.getContext() instanceof Activity a)
            return (a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) == 0;
        return true;
    }

    void sample(TextureView view, int height, Consumer<Bitmap> accept) {
        if (busy || !eligible(view)) return;
        SurfaceTexture texture = view.getSurfaceTexture();
        if (texture == null) return;
        int token = generation;
        Bitmap previous = lastHeight == height ? last : null;
        busy = true;
        Handler worker = Worker.handler;
        worker.post(() -> {
            Bitmap sample = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
            Surface surface = null;
            try {
                surface = new Surface(texture);
                Surface source = surface;
                PixelCopy.request(source, sample, status -> {
                    source.release();
                    Bitmap ready = null;
                    try {
                        if (status == PixelCopy.SUCCESS && (previous == null || !sample.sameAs(previous)))
                            ready = prepare(sample, height);
                    } finally {
                        Bitmap result = ready;
                        main.post(() -> {
                            busy = false;
                            if (result == null || token != generation || !eligible(view)
                                    || view.getSurfaceTexture() != texture) return;
                            last = sample;
                            lastHeight = height;
                            accept.accept(result);
                        });
                    }
                }, worker);
            } catch (RuntimeException detached) {
                // The player released its surface between the visibility check and the copy.
                if (surface != null) surface.release();
                main.post(() -> busy = false);
            }
        });
    }

    static Bitmap prepare(Bitmap sample, int height) {
        int width = 72;
        float fit = Math.max((float)width / sample.getWidth(), (float)height / sample.getHeight());
        int w = Math.round(sample.getWidth() * fit), h = Math.round(sample.getHeight() * fit);
        int x = (width - w) / 2, y = (height - h) / 2;
        Bitmap bg = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        new Canvas(bg).drawBitmap(sample, null, new Rect(x,y,x+w,y+h), new Paint(Paint.FILTER_BITMAP_FLAG));
        SheetGlass.blur(bg, 5);
        return bg;
    }
}
