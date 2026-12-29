package com.newtube.mobile.ui.designsystem;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Build;
import android.widget.LinearLayout;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.GlassSource;
import com.newtube.mobile.ui.common.GlassView;
import com.newtube.mobile.ui.common.NavLens;

/** MeeTube's search lens. The host page supplies an existing UI render node.
 * Players with a SurfaceView and pages with private content use the dialog's
 * own light layer instead. No screenshot, PixelCopy or stored bitmap. */
public final class CommandGlass extends GlassView {
    private final float dp;
    private final GlassTheme theme;
    private final Path shape = new Path();
    private final Paint coat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearLayout row;
    private final GlassSource backdrop;
    private ValueAnimator reveal;

    public CommandGlass(Activity host, GlassSource light, LinearLayout content,
                        GlassTheme theme) {
        super(host);
        this.theme = theme;
        this.row = content;
        dp = getResources().getDisplayMetrics().density;
        boolean live = !theme.solid && Build.VERSION.SDK_INT >= 31 && Glass.isLiquid(host)
                && host.getWindow().getDecorView().isHardwareAccelerated() && !NavLens.lowEnd(host);
        if (live) {
            GlassSource source = host.findViewById(R.id.mobile_blur_target);
            if (source == null) source = host.findViewById(R.id.meetune_blur);
            if (source == null) source = host.findViewById(R.id.mobile_search_glass_source);
            backdrop = source != null && source.isShown() ? source : light;
        } else {
            backdrop = null;
        }
        setShape(60 * dp, live);
        setRim(false); // one specular outline, including the software fallback
        setBlur(8);
        setLensDownscale(3);
        setTint(theme.light ? 0xbcffffff : theme.amoled ? 0xc80b0b0d : 0xbe1a1b3a);
        setElevation(dp * 5);
        setClickable(true); // a tap on the rim must not dismiss the panel
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(Math.round(358 * dp),
                MeasureSpec.getSize(w)), MeasureSpec.EXACTLY), h);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w <= 0 || h <= 0) return;
        shape.rewind();
        shape.addRoundRect(0, 0, w, h, h * .5f, h * .5f, Path.Direction.CW);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(dp);
        rim.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{theme.rim, theme.amoled ? 0x0affffff : 0x0fffffff,
                        theme.light ? 0x26ffffff : theme.amoled ? 0x0affffff : 0x1affffff},
                new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
        if (theme.solid || Glass.isSolid()) {
            coat.setColor(theme.surface | 0xff000000);
        } else {
            coat.setShader(new LinearGradient(0, 0, 0, h,
                    theme.light ? 0x54ffffff : theme.amoled ? 0x0cffffff : 0x21e2efff,
                    theme.light ? 0x10232c54 : 0x19000000, Shader.TileMode.CLAMP));
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!theme.solid && !Glass.isSolid()) {
            int save = canvas.save();
            if (!canvas.isHardwareAccelerated()) canvas.clipPath(shape);
            super.onDraw(canvas);
            canvas.restoreToCount(save);
        }
        canvas.drawPath(shape, coat);
        float s = dp * .5f, r = getHeight() * .5f;
        canvas.drawRoundRect(s, s, getWidth() - s, getHeight() - s, r, r, rim);
    }

    /** Open symmetrically from the orb. The row fades in as the two ends
     * separate, so the cursor never stretches from a single compressed pixel. */
    public void open() {
        if (getVisibility() == VISIBLE) return;
        setSource(backdrop);
        setVisibility(VISIBLE);
        if (!theme.animate || !ValueAnimator.areAnimatorsEnabled()) {
            pose(1);
            return;
        }
        pose(0);
        reveal = ValueAnimator.ofFloat(0, 1);
        reveal.setDuration(theme.popMs);
        reveal.setInterpolator(theme.bounce);
        reveal.addUpdateListener(a -> pose((float) a.getAnimatedValue()));
        reveal.start();
    }

    private void pose(float t) {
        float stretch = 12 * dp / Math.max(1, getWidth());
        setScaleX(Math.min(1 + stretch, .18f + .82f * t));
        setScaleY(.80f + .20f * t);
        setAlpha(Math.min(1, t * 3));
        row.setAlpha(Math.min(1, Math.max(0, (t - .65f) / .35f)));
    }

    public void hide() {
        if (reveal != null) { reveal.cancel(); reveal = null; }
        setVisibility(GONE);
        setSource(null); // no pre-draw tracking while only the orb is shown
        pose(1);
    }

    @Override protected void onDetachedFromWindow() {
        hide();
        super.onDetachedFromWindow();
    }
}
