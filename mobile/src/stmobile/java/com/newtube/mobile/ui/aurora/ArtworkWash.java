package com.newtube.mobile.ui.aurora;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Reuse the outgoing shader during a track change. A change in text polarity cuts immediately. */
public final class ArtworkWash {
    private final Paint paint = new Paint(Paint.DITHER_FLAG);
    private long start;
    private int ink;

    public void remember(Paint previous, int textColour) {
        paint.setShader(previous.getShader());
        start = SystemClock.uptimeMillis();
        ink = textColour;
    }

    public void draw(Canvas canvas, View target, int top, int nextInk) {
        if (paint.getShader() == null) return;
        int alpha = remaining(start, 360);
        if (ink != nextInk || alpha == 0 || !target.hasWindowFocus()) {
            paint.setShader(null);
            return;
        }
        paint.setAlpha(alpha);
        canvas.drawRect(0, top, target.getWidth(), target.getHeight(), paint);
        target.postInvalidateOnAnimation();
    }

    static int remaining(long start, int ms) {
        float t = Math.min(1, Math.max(0, (SystemClock.uptimeMillis() - start) / (float)ms));
        return Math.round(255 * (1 - t * t * (3 - 2 * t)));
    }
}
