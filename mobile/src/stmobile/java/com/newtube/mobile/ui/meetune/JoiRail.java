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
    private final int slop, edge, maxStretch;
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.view.animation.Interpolator curve =
            new android.view.animation.PathInterpolator(.19f,.95f,.24f,1f);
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
        settle.setInterpolator(curve);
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
        edge = Math.max(1, Joi.dp(context, 2));
        maxStretch = Joi.dp(context, 6);
        highlight.setColor(0x55ffffff);
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        if (h <= 0) return;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
        rim.setShader(new android.graphics.LinearGradient(0,0,0,h,
                new int[]{0xe5ffffff,0x29ffffff,0x0cffffff,0x88ffffff},null,android.graphics.Shader.TileMode.CLAMP));
        if(settle!=null)settle.cancel();
        resting=Float.NaN;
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
                if (dy > slop && dy > dx && (e.getY() < 0 || e.getY() >= getHeight())) {
                    cancelled = true;
                    return true;
                }
                if (!cancelled && dx > slop && dx > dy) {
                    if (settle != null) settle.cancel();
                    resting = Float.NaN;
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
                boolean wasDragging = dragging;
                clear();
                if (wasDragging) glide(center);
                return true;
            case MotionEvent.ACTION_UP:
                track(e);
                View selected = candidate;
                // The synchronous destination callback updates active. Keep the
                // drag alive until then so it cannot start a second animation.
                boolean released = dragging;
                if (selected != null && isAttachedToWindow()) selected.performClick();
                clear();
                if (released && isAttachedToWindow()) glide(center);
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
            float inset = Math.max(edge, getPaddingTop());
            float half = lens.getWidth()*.5f;
            if (candidate != null) half += Math.min(maxStretch, lens.getWidth()*.05f);
            float x = candidate != null ? center : position();
            float l = Math.max(inset,x-half), r = Math.min(getWidth()-inset,x+half);
            float h = getHeight()-inset;
            highlight.setStyle(Paint.Style.FILL);
            highlight.setColor(candidate != null ? 0x64ffffff : tint);
            canvas.drawRoundRect(l,inset,r,h,h,h,highlight);
            rim.setAlpha(candidate != null ? 245 : 173);
            canvas.drawRoundRect(l,inset,r,h,h,h,rim);
        }
        super.dispatchDraw(canvas);
    }
}
