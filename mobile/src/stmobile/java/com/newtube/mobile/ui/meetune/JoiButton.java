package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import androidx.core.graphics.PathParser;

import static com.newtube.mobile.ui.meetune.Joi.dp;

/** The symbol can be smaller than its touch target. All paths are in a 24 unit square. */
public final class JoiButton extends View {
    public enum Icon {
        PLAY("Play", true, "M5,3 Q5,1 7,2 L22,11 Q23,12 22,13 L7,22 Q5,23 5,21 Z"),
        PAUSE("Pause", true, "M4.5,3 Q4.5,2 6,2 H9 Q10.5,2 10.5,3 V21 Q10.5,22 9,22 H6 Q4.5,22 4.5,21 Z M13.5,3 Q13.5,2 15,2 H18 Q19.5,2 19.5,3 V21 Q19.5,22 18,22 H15 Q13.5,22 13.5,21 Z"),
        NEXT("Next track", true, "M1,6.7 Q1,5.4 2.3,6.1 L11.5,11.4 V6.7 Q11.5,5.4 12.8,6.1 L22.8,11.4 Q23.7,12 22.8,12.6 L12.8,17.9 Q11.5,18.6 11.5,17.3 V12.6 L2.3,17.9 Q1,18.6 1,17.3 Z"),
        PREV("Previous track", true, NEXT.path),
        MORE("More options", true, "M2,12 a2,2 0,1 0,4,0 a2,2 0,1 0,-4,0 M10,12 a2,2 0,1 0,4,0 a2,2 0,1 0,-4,0 M18,12 a2,2 0,1 0,4,0 a2,2 0,1 0,-4,0"),
        STAR("Favourite", false, "M12,2 L15,9 L22,9 L16.5,13.7 L18.3,21 L12,16.7 L5.7,21 L7.5,13.7 L2,9 L9,9 Z"),
        STARRED("Remove favourite", true, STAR.path),
        ADD("Add to playlist", false, "M12,5 V19 M5,12 H19"),
        CHECK("Saved in phone playlist. Add to another playlist", false, "M5,12 L10,17 L19,6"),
        BACK("Back", false, "M15,5 L8,12 L15,19"),
        DOWN("Minimize player", false, "M5,9 L12,16 L19,9"),
        SHUFFLE("Shuffle", false, "M2,6 H5 C10,6 13,18 18,18 H22 M19,15 L22,18 L19,21 M2,18 H5 Q7,18 10,14 M14,9 Q16,6 18,6 H22 M19,3 L22,6 L19,9"),
        REPEAT("Repeat track", false, "M3,12 V11 Q3,6 8,6 H19 M16,3 L19,6 L16,9 M21,12 V13 Q21,18 16,18 H5 M8,15 L5,18 L8,21"),
        ONE("Repeat track on. Tap to stop after track", false, "M3,12 V11 Q3,6 8,6 H12 M21,12 V13 Q21,18 16,18 H5 M8,15 L5,18 L8,21 M17,5 L19,3 V9"),
        STOP("Stop after track on. Tap for autoplay", true, "M5,5 H19 V19 H5 Z"),
        QUEUE("Up next", false, "M3,5 H4 M9,5 H21 M3,12 H4 M9,12 H21 M3,19 H4 M9,19 H21"),
        LYRICS("Lyrics", false, "M5,4 H19 Q22,4 22,7 V15 Q22,18 19,18 H10 L6,22 V18 H5 Q2,18 2,15 V7 Q2,4 5,4 Z M8,10 H10 L9,13 M14,10 H16 L15,13"),
        ROUTE("Audio output", false, "M12,18 H3 V4 H21 V9 M7,21 H12 M9.5,18 V21 M16,11 H22 V21 H16 Z M19,18 H19.1"),
        EXPLORE("Explore", false, "M12,2 A10,10 0,1 0,12,22 A10,10 0,1 0,12,2 M16.5,7.5 L13.5,13.5 L7.5,16.5 L10.5,10.5 Z"),
        TUNE("Customize Joi", false, "M3,6 H7 M11,6 H21 M3,12 H14 M18,12 H21 M3,18 H6 M10,18 H21 M7,4 V8 H11 V4 Z M14,10 V14 H18 V10 Z M6,16 V20 H10 V16 Z"),
        HOME("Home", true, "M2,11 L12,2 L22,11 V21 H15 V14 H9 V21 H2 Z"),
        LIBRARY("Library", true, "M2,6 H3.5 V18 H2 Z M6,4 H7.5 V20 H6 Z M10,2 L22,5 V19 L10,22 Z"),
        SEARCH("Search", false, "M17,10 a7,7 0,1 0,-14,0 a7,7 0,1 0,14,0 M15,15 L22,22");

        final String title, path;
        final boolean fill;
        final Path shape;
        Icon(String title, boolean fill, String path) {
            this.title = title;
            this.fill = fill;
            this.path = path;
            shape = PathParser.createPathFromPathData(path);
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint response = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Icon icon;
    private final int size;
    public JoiButton(Context c, Icon glyph, int units, Runnable action) {
        super(c);
        size = dp(c, units);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.15f);
        icon(glyph);
        setFocusable(true);
        setOnClickListener(v -> {
            Joi.feedback(v);
            action.run();
        });
    }

    public void icon(Icon glyph) {
        if (glyph == icon) return;
        icon = glyph;
        setContentDescription(glyph.title);
        invalidate();
    }

    public void tint(int colour) {
        if (paint.getColor() == colour) return;
        paint.setColor(colour);
        invalidate();
    }

    public void style(Joi.Palette palette, boolean active, boolean circle) {
        tint(active ? palette.base : palette.accent);
        setBackground(active || circle ? palette.pill(getContext(), active) : null);
        setSelected(active);
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }

    @Override protected void onDraw(Canvas canvas) {
        if (isPressed() || isFocused() && !isInTouchMode()) {
            response.setColor(Joi.alpha(paint.getColor(), isPressed() ? 56 : 90));
            canvas.drawCircle(getWidth()*.5f, getHeight()*.5f, Math.min(getWidth(),getHeight())*.49f,response);
        }
        float unit = Math.min(size, Math.min(getWidth(), getHeight())) / 24f;
        canvas.save();
        canvas.translate(getWidth() * .5f, getHeight() * .5f);
        canvas.scale(icon == Icon.PREV ? -unit : unit, unit);
        canvas.translate(-12, -12);
        paint.setStyle(icon.fill ? Paint.Style.FILL : Paint.Style.STROKE);
        canvas.drawPath(icon.shape, paint);
        canvas.restore();
    }
}
