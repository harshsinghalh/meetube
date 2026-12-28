package com.newtube.mobile.ui.common;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;

/** Small controls on a dark surface. Rebuild shaders only when the bounds change.
 * The rim catches light along opposite edges, without a blur pass or a running clock. */
public final class LensSurface extends Drawable {
    public static final int INK = 0xfff4f6fc, MINT = 0xffb6f5e2, NIGHT = 0xff091917;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final RectF box = new RectF();
    private final float radius, stroke;
    private final boolean dense, segment;
    private Shader body, rim, selected;
    private int alpha = 255;
    private boolean active, focused;

    private LensSurface(View host, float dp, boolean dense, boolean segment) {
        float scale = host.getResources().getDisplayMetrics().density;
        radius = dp * scale;
        stroke = Math.max(1f, scale * .85f);
        this.dense = dense;
        this.segment = segment;
    }

    public static Drawable panel(View host, float radius) {
        return new LensSurface(host, radius, true, false);
    }

    public static void control(TextView v, float radius, boolean segment) {
        Drawable lens = new LensSurface(v, radius, false, segment);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x389cddec), lens, null));
        v.setTextColor(new ColorStateList(new int[][]{
                {-android.R.attr.state_enabled}, {android.R.attr.state_selected}, {}
        }, new int[]{0xff999ea9, NIGHT, segment ? 0xffc5cbd5 : INK}));
    }

    @Override protected void onBoundsChange(Rect b) {
        box.set(b);
        box.inset(stroke, stroke);
        if (box.isEmpty()) return;
        int[] colors = dense ? new int[]{0xf5303641,0xf2191c23,0xf51d222b}
                             : new int[]{0x35f5faff,0x13ced9eb,0x20e1ecff};
        body = new LinearGradient(0, box.top, 0, box.bottom, colors, null, Shader.TileMode.CLAMP);
        rim = new LinearGradient(box.left, box.top, box.right, box.bottom,
                new int[]{0xa0ffffff,0x23e7f7ff,0x13c3cbf4,0x61cefffa},
                new float[]{0,.28f,.71f,1}, Shader.TileMode.CLAMP);
        selected = new LinearGradient(box.left, box.top, box.right, box.bottom,
                new int[]{0xffebfff9, MINT, 0xffa9deed}, null, Shader.TileMode.CLAMP);
    }

    @Override public boolean isStateful() { return true; }
    @Override protected boolean onStateChange(int[] states) {
        boolean next = false, focus = false;
        for (int s : states) {
            if (!dense && s == android.R.attr.state_selected) next = true;
            if (s == android.R.attr.state_focused) focus = true;
        }
        if (next == active && focused == focus) return false;
        active = next;
        focused = focus;
        invalidateSelf();
        return true;
    }

    @Override public void draw(Canvas canvas) {
        if (box.isEmpty() || (segment && !active && !focused)) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(active ? selected : body);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(box, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(focused ? stroke * 2 : stroke);
        paint.setShader(focused ? null : rim);
        paint.setColor(Color.WHITE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(box, radius, radius, paint);
    }

    @Override public void getOutline(Outline out) { out.setRoundRect(getBounds(), radius); }
    @Override public void setAlpha(int value) { alpha = value; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter value) { paint.setColorFilter(value); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
