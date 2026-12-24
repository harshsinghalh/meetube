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
    private View candidate;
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
                return true;
            case MotionEvent.ACTION_UP:
                track(e);
                View selected = candidate;
                clear();
                if (selected != null && isAttachedToWindow()) selected.performClick();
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
        super.onDetachedFromWindow();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (candidate == null) return;
        float half = candidate.getWidth() * .49f;
        float r = getHeight()*.5f;
        canvas.drawRoundRect(center-half,1,center+half,getHeight()-1,r,r,highlight);
    }
}
