package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import java.util.function.Supplier;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.Haptics;

/** Home-specific treatments. All dimensions are recalculated on layout, never during a draw. */
final class MeeTuneHome {
    private MeeTuneHome() {}

    /** Fade scrolling titles before they can compete with the dock, including the
     * clear gap between its buttons. The dock stays outside the list's draw pass. */
    static RecyclerView.ItemDecoration dockFade(Context context, Supplier<View> currentDock) {
        int background = context.getColor(R.color.mobile_color_background) & 0x00ffffff;
        int distance = Joi.dp(context, 38);
        Paint shade = new Paint(Paint.DITHER_FLAG);
        shade.setShader(new LinearGradient(0,0,0,distance,
                new int[]{background,background|0x37000000,background|0xd9000000,background|0xfa000000},
                new float[]{0f,.35f,.8f,1f}, Shader.TileMode.CLAMP));
        return new RecyclerView.ItemDecoration() {
            private final int[] at = new int[2];
            @Override public void onDrawOver(Canvas canvas, RecyclerView parent, RecyclerView.State state) {
                View dock=currentDock.get();
                if (dock==null || !dock.isShown() || dock.getHeight()==0 || dock.getAlpha()<=0f) return;
                dock.getLocationInWindow(at);
                int top=at[1];
                parent.getLocationInWindow(at);
                int start=top-at[1]-distance;
                if (start>=parent.getHeight()) return;
                shade.setAlpha(Math.round(255*dock.getAlpha()));
                int saved=canvas.save();
                canvas.translate(0,start);
                canvas.drawRect(0,0,parent.getWidth(),parent.getHeight()-start,shade);
                canvas.restoreToCount(saved);
            }
        };
    }

    static View hint(Context c, View hint, Runnable switchPlayer, Runnable seen) {
        // Reuse the localized, themed hint. Moving it into the feed gives the chip
        // bar its own hit area and keeps this tip out of the glass recording loop.
        if (hint.getParent() instanceof ViewGroup) ((ViewGroup) hint.getParent()).removeView(hint);
        FrameLayout slot = new FrameLayout(c);
        int gutter = Joi.dp(c, 16);
        slot.setPadding(gutter, 0, gutter, Joi.dp(c, 4));
        slot.setLayoutParams(new FrameLayout.LayoutParams(-1, -2));
        slot.addView(hint, new FrameLayout.LayoutParams(-1, -2));
        View close = hint.findViewById(R.id.meetune_meetube_hint_close);
        LinearLayout row = (LinearLayout) close.getParent();
        row.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
        int target = Joi.dp(c, 48);
        close.setLayoutParams(new LinearLayout.LayoutParams(target, target));
        int pad = Joi.dp(c, 15);
        close.setPadding(pad, pad, pad, pad);
        TextView title = (TextView) row.getChildAt(1);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) title.getLayoutParams();
        params.width = 0;
        params.weight = 1f;
        title.setLayoutParams(params);
        title.setMaxLines(3);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hint.setElevation(0f);
        hint.setVisibility(View.VISIBLE);
        hint.setOnClickListener(v -> switchPlayer.run());
        close.setOnClickListener(v -> {
            Haptics.click(v);
            slot.setVisibility(View.GONE);
        });
        slot.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                if (view.getVisibility() == View.VISIBLE) {
                    seen.run();
                    view.removeOnAttachStateChangeListener(this);
                }
            }
            @Override public void onViewDetachedFromWindow(View view) {}
        });
        return slot;
    }

    static void protectCaption(View card) {
        View scrim = card.findViewById(R.id.meetune_scrim);
        View label = (View) card.findViewById(R.id.meetune_title).getParent();
        // Many playlists already have their name typeset on the artwork. Cover
        // only the caption area, with a feather above the measured title block.
        scrim.getLayoutParams().height = ViewGroup.LayoutParams.MATCH_PARENT;
        CaptionShade shade = new CaptionShade(Joi.dp(card.getContext(), 68));
        scrim.setBackground(shade);
        label.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> shade.captionHeight(b-t));
    }

    private static final class CaptionShade extends Drawable {
        private final Paint ink = new Paint(Paint.DITHER_FLAG);
        private final int feather;
        private int height;
        CaptionShade(int feather) { this.feather = feather; }
        void captionHeight(int next) {
            if (height == next) return;
            height = next;
            onBoundsChange(getBounds());
            invalidateSelf();
        }
        @Override protected void onBoundsChange(Rect bounds) {
            int baseline = Math.max(1, bounds.bottom - height);
            ink.setShader(new LinearGradient(0,Math.max(0, baseline - feather),0,baseline,
                    new int[]{0x000a0a0c,0x550a0a0c,0xd00a0a0c,0xfc0a0a0c},
                    new float[]{0f,.36f,.72f,1f}, Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas canvas) { canvas.drawRect(getBounds(), ink); }
        @Override public void setAlpha(int alpha) { ink.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { ink.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
