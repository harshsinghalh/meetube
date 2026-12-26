package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

/** Keep normal tap, keyboard and long-click behaviour. A horizontal drag commits only on release. */
final class JoiRail extends LinearLayout {
    private final Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop;
    private float x, y, center;
    private View candidate, active;
    private float resting = Float.NaN;
    private int tint;
    private android.animation.ValueAnimator settle;

    void select(View child, int color) {
        tint = color;
        if (active != child && !dragging) {
            if (settle != null) settle.cancel();
            float start = active == null ? Float.NaN : position();
            active = child;
            glide(start);
        } else active = child;
        invalidate();
    }

    private float position() {
        return Float.isNaN(resting) ? (active.getLeft()+active.getRight())*.5f : resting;
    }

    private void glide(float from) {
        if (settle != null) settle.cancel();
        resting = Float.NaN;
        if (active == null || !isLaidOut() || !Joi.animate(getContext()) || Float.isNaN(from)) return;
        float to = position();
        if (Math.abs(to-from)<1) return;
        resting = from;
        settle = android.animation.ValueAnimator.ofFloat(from, to).setDuration(185);
        settle.setInterpolator(new android.view.animation.PathInterpolator(.19f, .95f, .24f, 1f));
        settle.addUpdateListener(v -> {
            resting = v.getAnimatedFraction() >= 1f ? Float.NaN : (float)v.getAnimatedValue();
            invalidate();
        });
        settle.start();
    }

    private boolean dragging, cancelled, chooser;

    JoiRail(Context context) {
        super(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        highlight.setColor(0x55ffffff);
    }

    void chooser(boolean open) { chooser = open; }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (chooser) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                clear();
                x = e.getX();
                y = e.getY();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelled = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(e.getX()-x), dy = Math.abs(e.getY()-y);
                if (!cancelled && dx > slop && dx > dy) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    track(e);
                    return true;
                }
                break;
        }
        return false;
    }

    private void track(MotionEvent e) {
        float px = e.getX(), py = e.getY();
        View next = null;
        if (!cancelled && py >= -slop && py < getHeight()+slop) {
            for (int i=0; i<getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == VISIBLE && child.isEnabled()
                        && px >= child.getLeft() && px < child.getRight()) next = child;
            }
        }
        if (next != null && candidate != next && Joi.Option.HAPTIC.on(getContext()))
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        candidate = next;
        if (next != null) {
            float half = next.getWidth()*.5f;
            center = Math.max(half, Math.min(getWidth()-half, px));
        }
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!dragging && !cancelled) return super.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelled = true;
                break;
            case MotionEvent.ACTION_CANCEL:
                clear();
                glide(center);
                return true;
            case MotionEvent.ACTION_UP:
                track(e);
                View selected = candidate;
                clear();
                if (selected != null && isAttachedToWindow()) selected.performClick();
                if (isAttachedToWindow()) glide(center);
                return true;
        }
        track(e);
        return true;
    }

    private void clear() {
        if (candidate != null) invalidate();
        candidate = null;
        dragging = cancelled = false;
    }

    @Override protected void onDetachedFromWindow() {
        clear();
        if (settle != null) settle.cancel();
        resting = Float.NaN;
        super.onDetachedFromWindow();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        View lens = candidate != null ? candidate : active;
        if (lens != null && lens.getWidth() > 0) {
            float inset = Math.max(1, getPaddingTop());
            float half = lens.getWidth()*(candidate != null ? .53f : .5f);
            float x = candidate != null ? center : position();
            float l = Math.max(inset,x-half), r = Math.min(getWidth()-inset,x+half);
            float h = getHeight()-inset;
            highlight.setStyle(Paint.Style.FILL);
            highlight.setColor(candidate != null ? 0x64ffffff : tint);
            canvas.drawRoundRect(l,inset,r,h,h,h,highlight);
            highlight.setStyle(Paint.Style.STROKE);
            highlight.setStrokeWidth(Math.max(1f, inset*.38f));
            highlight.setColor(candidate != null ? 0xa0ffffff : 0x42ffffff);
            canvas.drawRoundRect(l,inset,r,h,h,h,highlight);
        }
        super.dispatchDraw(canvas);
    }
}
