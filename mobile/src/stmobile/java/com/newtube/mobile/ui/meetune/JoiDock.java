package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.GlassView;

import static com.newtube.mobile.ui.meetune.JoiButton.Icon;

/** Keeps the real mini-player below album navigation. Long-press Home for Explore. */
final class JoiDock extends LinearLayout {
    private final GlassView back, more, tabs;
    private final JoiButton left, menu, home, library, search;

    JoiDock(Context c, View source, Runnable close, View.OnClickListener options, Runnable goHome,
            Runnable goLibrary, Runnable goSearch, Runnable explore) {
        super(c);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int edge = Joi.dp(c, 48);
        back = glass(source);
        addView(back, new LayoutParams(edge, edge));
        left = new JoiButton(c, Icon.BACK, 22, close);
        back.addView(left);
        more = glass(source);
        LayoutParams lp = new LayoutParams(edge, edge);
        lp.leftMargin = Joi.dp(c, 8);
        addView(more, lp);
        menu = new JoiButton(c, Icon.MORE, 19, () -> options.onClick(more));
        more.addView(menu);
        addView(new View(c), new LayoutParams(0, 1, 1));
        tabs = glass(source);
        addView(tabs, new LayoutParams(Math.min(Joi.dp(c, 180),
                Math.round(getResources().getDisplayMetrics().widthPixels * .51f)), edge));
        LinearLayout inside = new LinearLayout(c);
        int pad = Joi.dp(c, 2);
        inside.setPadding(pad, pad, pad, pad);
        tabs.addView(inside, new FrameLayout.LayoutParams(-1,-1));
        home = new JoiButton(c, Icon.HOME, 23, goHome);
        home.setOnLongClickListener(v -> { explore.run(); return true; });
        library = new JoiButton(c, Icon.LIBRARY, 22, goLibrary);
        search = new JoiButton(c, Icon.SEARCH, 22, goSearch);
        for (JoiButton b : new JoiButton[]{home,library,search}) inside.addView(b, new LayoutParams(0,-1,1));
        setElevation(Joi.dp(c, 7));
    }

    private GlassView glass(View source) {
        GlassView glass = new GlassView(getContext());
        glass.setShape(Joi.dp(getContext(), 30), true);
        Glass.blur(glass, source);
        return glass;
    }

    void colour(Joi.Palette palette) {
        int tint = androidx.core.graphics.ColorUtils.compositeColors(palette.glass, Joi.alpha(palette.base, 150));
        for (GlassView glass : new GlassView[]{back, more, tabs}) glass.setTint(tint);
        for (JoiButton b : new JoiButton[]{left, menu, home, library, search}) b.tint(palette.ink);
        library.setBackground(palette.pill(getContext(), false));
        ((android.graphics.drawable.GradientDrawable)library.getBackground()).setColor(palette.selected);
        library.setSelected(true);
    }
}
