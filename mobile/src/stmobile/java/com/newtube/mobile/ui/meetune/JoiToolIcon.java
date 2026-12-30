package com.newtube.mobile.ui.meetune;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import androidx.core.graphics.PathParser;

/** Vector glyphs for the editing controls, independent of system emoji and font coverage. */
final class JoiToolIcon extends Drawable {
    // The data comes only from the finite list of glyphs below. Cache geometry,
    // never a mutable drawable, tint, or Activity.
    private static final java.util.concurrent.ConcurrentMap<String, Path> PATHS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path;

    private JoiToolIcon(String data) {
        ink.setColor(Color.WHITE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(1.8f);
        path = PATHS.computeIfAbsent(data, PathParser::createPathFromPathData);
    }
    static Drawable forTool(String label) {
        String d;
        switch (label) {
            case "Undo": d="M9 4L3 10L9 16 M3 10H15A5 5 0 0 1 15 20H12"; break;
            case "Redo": d="M15 4L21 10L15 16 M21 10H9A5 5 0 0 0 9 20H12"; break;
            case "More design options": d="M4 12h.5 M12 12h.5 M20 12h.5"; break;
            case "Wrap": d="M3 6H21 M3 12H17a4 4 0 0 1 0 8H10 M13 17L10 20L13 23 M3 18H5"; break;
            case "Style": d="M6 5H13A3.5 3.5 0 1 1 13 12H6Z M6 12H15A3.5 3.5 0 1 1 15 19H6Z"; break;
            case "Font": d="M4 9V5H20V9 M12 5V19 M8 19H16"; break;
            case "Artwork": d="M3 5H21V19H3Z M3 16L9 10L15 16L18 13L21 16 M16 8h.5"; break;
            case "Filter": d="M12 12a5 5 0 1 0 0 -10a5 5 0 0 0 0 10 M8 20a5 5 0 1 0 0 -10a5 5 0 0 0 0 10 M16 20a5 5 0 1 0 0 -10a5 5 0 0 0 0 10"; break;
            case "Adjust": d=JoiButton.Icon.TUNE.path; break;
            case "Motion": d="M2 7H11 M2 12H9 M4 17H11 M13 5L22 12L13 19Z"; break;
            case "Spatial": d="M2 8L12 3L22 8L12 13Z M3 12L12 17L21 12 M3 16L12 21L21 16"; break;
            case "Photo": d=JoiButton.Icon.ADD.path; break;
            case "Color": d="M12 2Q5 10 5 14A7 7 0 1 0 19 14Q19 10 12 2Z M9 15Q9 17 11 17"; break;
            case "Position": d="M3 12H21 M6 9L3 12L6 15 M18 9L21 12L18 15 M12 3V21 M9 6L12 3L15 6 M9 18L12 21L15 18"; break;
            case "Logo": d="M4 20L6 12L16 2L22 8L12 18Z M4 20L11 13 M14 5L19 10"; break;
            case "Effects": case "Automatic": case "Looks":
                d="M10 4Q11 11 18 12Q11 13 10 20Q9 13 2 12Q9 11 10 4Z M19 2V7 M16.5 4.5H21.5 M19 16V20 M17 18H21"; break;
            case "Size": d="M3 6H15 M9 6V19 M6 19H12 M18 5V19 M16 7L18 5L20 7 M16 17L18 19L20 17"; break;
            case "Spacing": d="M3 5V19 M21 5V19 M6 12H18 M9 9L6 12L9 15 M15 9L18 12L15 15"; break;
            case "Blend": d="M9 18a6 6 0 1 1 0 -12a6 6 0 1 1 0 12 M15 18a6 6 0 1 1 0 -12a6 6 0 1 1 0 12"; break;
            case "Align": d="M3 5H21 M6 10H18 M3 15H21 M7 20H17"; break;
            case "Show": d="M2 12Q12 -2 22 12Q12 26 2 12Z M12 15a3 3 0 1 1 0 -6a3 3 0 1 1 0 6"; break;
            case "Wash": d="M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18 M4 11H20 M6 15H18 M9 18H15"; break;
            case "Feather": d="M2 7Q7 3 12 7T22 7 M2 12Q7 8 12 12T22 12 M2 17Q7 13 12 17T22 17"; break;
            case "Focus": d="M3 8V3H8 M16 3H21V8 M21 16V21H16 M8 21H3V16 M12 16a4 4 0 1 1 0 -8a4 4 0 1 1 0 8"; break;
            case "Zoom": d=JoiButton.Icon.SEARCH.path+" M7 10H13 M10 7V13"; break;
            default: return null;
        }
        JoiToolIcon icon=new JoiToolIcon(d);
        if ("More design options".equals(label)) icon.ink.setStrokeWidth(3f);
        return icon;
    }

    @Override public void draw(Canvas c) {
        Rect b=getBounds();
        float scale=Math.min(b.width(),b.height())/48f;
        int save=c.save();
        c.translate(b.exactCenterX(),b.exactCenterY());
        c.scale(scale,scale);
        c.translate(-12,-12);
        c.drawPath(path,ink);
        c.restoreToCount(save);
    }
    @Override public void setTint(int color) { ink.setColor(color); invalidateSelf(); }
    @Override public void setAlpha(int alpha) { ink.setAlpha(alpha);invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { ink.setColorFilter(filter);invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
