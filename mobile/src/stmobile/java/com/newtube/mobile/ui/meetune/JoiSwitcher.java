package com.newtube.mobile.ui.meetune;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/** A long press opens a keyboard-accessible chooser. Dragging up selects in the same gesture. */
final class JoiSwitcher implements View.OnTouchListener, View.OnAttachStateChangeListener {
    private final View anchor;
    private final Runnable[] routes;
    private final TextView[] items = new TextView[3];
    private final int[] location = new int[2];
    private PopupWindow popup;
    private int selected = -1;
    private boolean moved;

    JoiSwitcher(View anchor, Runnable home, Runnable library, Runnable search) {
        this.anchor = anchor;
        routes = new Runnable[]{home, library, search};
        anchor.setOnLongClickListener(v -> open());
        anchor.setOnTouchListener(this);
        anchor.addOnAttachStateChangeListener(this);
    }

    private boolean open() {
        if (!anchor.isAttachedToWindow() || popup != null) return false;
        android.content.Context c = anchor.getContext();
        LinearLayout row = new LinearLayout(c);
        int p = Joi.dp(c, 5);
        row.setPadding(p,p,p,p);
        GradientDrawable glass = new GradientDrawable();
        glass.setColor(0xfa171925);
        glass.setCornerRadius(p*6f);
        glass.setStroke(Math.max(1,p/5),0x42ffffff);
        row.setBackground(glass);
        int width = Math.min(Joi.dp(c,276),anchor.getRootView().getWidth()-4*p);
        if (width <= 0) return false;
        int height = Joi.dp(c,60);
        String[] names = {"Home","Library","Search"};
        for (int i = 0; i < items.length; i++) {
            int index = i;
            TextView item = items[i] = new TextView(c);
            item.setText(names[i]);
            item.setTextSize(14);
            item.setTextColor(0xffffffff);
            item.setGravity(Gravity.CENTER);
            item.setFocusable(true);
            item.setOnFocusChangeListener((v, on) -> { if (on) select(index); });
            item.setOnClickListener(v -> finish(index));
            row.addView(item,new LinearLayout.LayoutParams(0,-1,1));
        }
        selected = -1;
        moved = false;
        popup = new PopupWindow(row,width,height,true);
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        popup.setOutsideTouchable(true);
        popup.setElevation(2*p);
        popup.setOnDismissListener(() -> {
            popup = null;
            if (anchor.getParent() instanceof JoiRail) ((JoiRail)anchor.getParent()).chooser(false);
            if (anchor.getParent() != null) anchor.getParent().requestDisallowInterceptTouchEvent(false);
        });
        if (anchor.getParent() instanceof JoiRail) ((JoiRail)anchor.getParent()).chooser(true);
        anchor.getParent().requestDisallowInterceptTouchEvent(true);
        popup.showAsDropDown(anchor,(anchor.getWidth()-width)/2,-anchor.getHeight()-height-2*p);
        if (Joi.animate(c)) {
            row.setTranslationY(2*p);
            row.setAlpha(.6f);
            row.animate().translationY(0).alpha(1).setDuration(145).start();
        }
        return true;
    }

    private void select(int index) {
        if (selected == index) return;
        if (selected >= 0) items[selected].setBackground(null);
        selected = index;
        if (index < 0) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Joi.dp(anchor.getContext(),28));
        bg.setColor(0x5557aaff);
        items[index].setBackground(bg);
        if (Joi.Option.HAPTIC.on(anchor.getContext()))
            anchor.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    private void finish(int index) {
        if (popup == null) return;
        popup.dismiss();
        if (index >= 0) routes[index].run();
    }

    @Override public boolean onTouch(View view, MotionEvent event) {
        if (popup == null) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            finish(-1);
        } else if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            int index = -1;
            for (int i = 0; i < items.length; i++) {
                items[i].getLocationOnScreen(location);
                float x = event.getRawX()-location[0], y = event.getRawY()-location[1];
                if (x >= 0 && y >= 0 && x < items[i].getWidth() && y < items[i].getHeight()) index = i;
            }
            // Fingers often slide along the icons themselves instead of up to the popup.
            // A stationary long-press still leaves the chooser open for a second tap.
            if (index < 0 && anchor.getParent() instanceof JoiRail) {
                JoiRail rail = (JoiRail)anchor.getParent();
                rail.getLocationOnScreen(location);
                float x = event.getRawX()-location[0], y = event.getRawY()-location[1];
                if (y >= 0 && y < rail.getHeight()) {
                    for (int i = 0; i < rail.getChildCount(); i++) {
                        View tab = rail.getChildAt(i);
                        if ((tab != anchor || moved) && x >= tab.getLeft() && x < tab.getRight()) index = i;
                    }
                }
            }
            select(index);
            moved |= index >= 0;
            if (action == MotionEvent.ACTION_UP && moved) finish(index);
        }
        // Let View finish its own long-press state and clear the pressed drawable.
        return false;
    }

    @Override public void onViewAttachedToWindow(View v) {}
    @Override public void onViewDetachedFromWindow(View v) { finish(-1); }
}
