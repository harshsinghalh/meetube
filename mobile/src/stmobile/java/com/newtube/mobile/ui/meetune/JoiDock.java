package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.common.GlassView;

import static com.newtube.mobile.ui.meetune.JoiButton.Icon;

/** Keeps the real mini-player below album navigation. Hold Home to jump directly to a destination. */
final class JoiDock extends LinearLayout {
    private final GlassView back, more, tabs;
    private final JoiButton left, menu, home, library, search;
    private JoiButton active;
    private Joi.Palette palette;
    private final JoiRail inside;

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
        com.newtube.mobile.ui.common.Prism.attach(tabs);
        addView(tabs, new LayoutParams(Math.min(Joi.dp(c, 180),
                Math.round(getResources().getDisplayMetrics().widthPixels * .51f)), edge));
        inside = new JoiRail(c);
        // Inset the lens when drawing, leaving the full dock height tappable.
        tabs.addView(inside, new FrameLayout.LayoutParams(-1,-1));
        home = new JoiButton(c, Icon.HOME, 23, goHome);
        if (Joi.Option.HOLD.value(c) == 1) {
            home.setOnLongClickListener(v -> { explore.run(); return true; });
        } else {
            new JoiSwitcher(home, goHome, goLibrary, goSearch);
        }
        library = new JoiButton(c, Icon.LIBRARY, 22, goLibrary);
        search = new JoiButton(c, Icon.SEARCH, 22, goSearch);
        for (JoiButton b : new JoiButton[]{home,library,search}) inside.addView(b, new LayoutParams(0,-1,1));
        active = library;
        setElevation(Joi.dp(c, 7));
    }

    private GlassView glass(View source) {
        GlassView glass = new GlassView(getContext());
        glass.setShape(Joi.dp(getContext(), 30), true);
        Glass.blur(glass, source);
        return glass;
    }

    void browse(int tab) {
        if (getContext() instanceof android.app.Activity && AetherMode.installed((android.app.Activity)getContext())) {
            menu.setOnLongClickListener(v -> { AetherMode.show((android.app.Activity)getContext()); return true; });
        }
        left.icon(Icon.EXPLORE);
        menu.icon(Icon.TUNE);
        select(tab, true);
    }

    void select(int tab, boolean browsing) {
        JoiButton next = tab == MeeTuneActivity.SEARCH ? search : tab == MeeTuneActivity.HOME ? home
                : tab == MeeTuneActivity.EXPLORE ? (browsing ? left : null) : library;
        if (active == next) return;
        active = next;
        if (palette != null) updateSelection();
        if (isAttachedToWindow() && Joi.animate(getContext()))
            com.newtube.mobile.ui.common.Prism.pulseAll();
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        int h = Math.min(Joi.dp(getContext(),48),MeasureSpec.getSize(hs));
        back.getLayoutParams().width = back.getLayoutParams().height = h;
        more.getLayoutParams().width = more.getLayoutParams().height = h;
        tabs.getLayoutParams().height = h;
        tabs.getLayoutParams().width = Math.max(1,Math.min(Joi.dp(getContext(),180),
                w - 2*h - Joi.dp(getContext(),18)));
        super.onMeasure(ws,hs);
    }

    void colour(Joi.Palette palette) {
        if (this.palette != null && this.palette.base == palette.base && this.palette.glass == palette.glass
                && this.palette.ink == palette.ink && this.palette.selected == palette.selected
                && this.palette.line == palette.line) return;
        this.palette = palette;
        int tint = androidx.core.graphics.ColorUtils.compositeColors(palette.glass, Joi.alpha(palette.base, 150));
        for (GlassView glass : new GlassView[]{back, more, tabs}) glass.setTint(tint);
        for (JoiButton b : new JoiButton[]{left, menu, home, library, search}) b.tint(palette.ink);
        updateSelection();
    }

    private void updateSelection() {
        inside.select(active == left ? null : active, palette.selected);
        for (JoiButton b : new JoiButton[]{left,home,library,search}) {
            b.setSelected(b == active);
            if (b != active || b != left) b.setBackground(null);
            else {
                android.graphics.drawable.GradientDrawable fill = palette.pill(getContext(), false);
                fill.setColor(palette.selected);
                b.setBackground(fill);
            }
        }
    }
}
