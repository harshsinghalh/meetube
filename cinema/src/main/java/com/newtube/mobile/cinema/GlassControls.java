package com.newtube.mobile.cinema;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** Restores the same views and listeners when switching styles. */
public final class GlassControls {
    private final Drawable background;
    private final ColorStateList ink;
    private final int width, l, t, r, b;

    private GlassControls(View view) {
        background = view.getBackground();
        ink = view instanceof ImageView ? ((ImageView) view).getImageTintList()
                : view instanceof TextView ? ((TextView) view).getTextColors() : null;
        width = view.getLayoutParams().width;
        l = view.getPaddingLeft();
        r = view.getPaddingRight();
        t = view.getPaddingTop();
        b = view.getPaddingBottom();
    }

    public static int[] barColours(android.content.Context context, int[] original) {
        SharedPreferences p = Cinema.prefs(context);
        if (p.getBoolean("safe", false)) return original;
        int style = p.getInt("style", 1);
        if (style == 1) return new int[]{0xff9f8fff, 0xffb7abf7};
        if (style == 2) return new int[]{0xffab9dff, 0xff61dcec};
        return original;
    }

    public static void style(View... controls) {
        View first = null;
        for (View view : controls) {
            if (view != null) { first = view; break; }
        }
        if (first == null) return;
        SharedPreferences p = Cinema.prefs(first.getContext());
        int style = p.getBoolean("safe", false) ? 0 : p.getInt("style", 1);
        for (View view : controls) {
            if (view == null) continue;
            GlassControls base = (GlassControls) view.getTag(R.id.cinema_chrome);
            if (base == null) {
                if (style == 0) continue;
                base = new GlassControls(view);
                view.setTag(R.id.cinema_chrome, base);
            }
            base.apply(view, style);
        }
    }

    private void apply(View view, int style) {
        float d = view.getResources().getDisplayMetrics().density;
        boolean centre = view.getId() == R.id.mobile_player_play_pause;
        boolean solid = style == 1;
        boolean panel = view.getId() == R.id.mobile_player_bottom_row;
        int text = solid ? 0xff1b1642 : Color.WHITE;
        Drawable draw = background;
        if (style != 0) {
            int inset = panel ? 0 : Math.round(3 * d);
            int offset = solid && !panel ? Math.round(3 * d) : 0;
            float radius = d * (centre || panel ? 14 : 10);
            GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    panel ? new int[]{0x55303155, 0x8820253a} : solid ? new int[]{0xffffffff, 0xfff6f4ff}
                            : new int[]{0x60424c7f, 0x8f10152a});
            face.setCornerRadius(radius);
            face.setStroke(Math.max(1, Math.round((solid && !panel ? 1.5f : .8f) * d)),
                    solid && !panel ? 0xff1b1642 : 0x95ffffff);
            GradientDrawable shadow = new GradientDrawable();
            shadow.setColor(offset > 0 ? 0xffb7abf7 : Color.TRANSPARENT);
            shadow.setCornerRadius(radius);
            LayerDrawable layers = new LayerDrawable(new Drawable[]{shadow, face});
            layers.setLayerInset(0, inset + offset, inset + offset, inset, inset);
            layers.setLayerInset(1, inset, inset, inset + offset, inset + offset);
            if (centre) layers.addLayer(new Caption(view, text, d));
            draw = panel ? layers : new RippleDrawable(ColorStateList.valueOf(0x448c86ee), layers, null);
        }
        view.setBackground(draw);
        ColorStateList tint = style == 0 ? ink : ColorStateList.valueOf(text);
        if (view instanceof ImageView) ((ImageView) view).setImageTintList(tint);
        if (view instanceof TextView && tint != null) ((TextView) view).setTextColor(tint);
        if (centre && style != 0) {
            view.getLayoutParams().width = Math.round(124 * d);
            view.setPadding(Math.round(17 * d), Math.round(16 * d), Math.round(77 * d), Math.round(19 * d));
        } else {
            view.getLayoutParams().width = width;
            view.setPadding(l, t, r, b);
        }
        view.requestLayout();
    }

    private static final class Caption extends Drawable {
        private final View view;
        private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);

        Caption(View view, int color, float density) {
            this.view = view;
            label.setColor(color);
            label.setTextAlign(Paint.Align.CENTER);
            label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD_ITALIC));
            label.setTextSize(density * 15);
        }

        @Override public void draw(Canvas canvas) {
            CharSequence description = view.getContentDescription();
            String word = view.getResources().getString(R.string.mobile_player_pause).contentEquals(
                    description == null ? "" : description) ? "PAUSE" :
                    view.getResources().getString(R.string.mobile_player_replay).contentEquals(
                            description == null ? "" : description) ? "REPLAY" : "PLAY";
            Rect box = getBounds();
            canvas.drawText(word, box.left + box.width() * .60f,
                    box.exactCenterY() - (label.ascent() + label.descent()) / 2 - box.height() * .02f, label);
        }

        @Override public void setAlpha(int a) { label.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter filter) { label.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
