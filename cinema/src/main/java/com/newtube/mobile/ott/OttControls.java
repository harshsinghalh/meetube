package com.newtube.mobile.ott;

import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import androidx.media3.common.Player;
import androidx.media3.ui.DefaultTimeBar;
import androidx.media3.ui.PlayerControlView;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.R;
import androidx.media3.ui.TimeBar;
import com.newtube.mobile.cinema.SakugaTimeline;

/** Media3 retains input, accessibility, buffering and seek commits for the local file player. */
final class OttControls extends Drawable implements TimeBar.OnScrubListener {
    private final DefaultTimeBar bar;
    private final PlayerView view;
    private final SakugaTimeline timeline;
    private final float dp;
    private final boolean glow, motion;
    private long position, until;
    private boolean held;

    static void install(PlayerView view, SharedPreferences options) {
        if (options.getBoolean("glass",true)) {
            buttons(view.findViewById(R.id.exo_basic_controls));
            buttons(view.findViewById(R.id.exo_extra_controls));
        }
        View progress = view.findViewById(R.id.exo_progress);
        PlayerControlView controls = view.findViewById(R.id.exo_controller);
        if (controls != null && progress instanceof DefaultTimeBar)
            new OttControls(view,controls,(DefaultTimeBar)progress,options);
    }

    private static void buttons(ViewGroup row) {
        if (row == null) return;
        int inset = Math.round(5*row.getResources().getDisplayMetrics().density);
        for (int i=0;i<row.getChildCount();i++) {
            View icon = row.getChildAt(i);
            int l=icon.getPaddingLeft(), t=icon.getPaddingTop(), r=icon.getPaddingRight(), b=icon.getPaddingBottom();
            GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0x7cffffff,0x48212938,0x66141c28,0x4cffffff});
            glass.setShape(GradientDrawable.OVAL);
            glass.setStroke(Math.max(1,inset/6),0x78ffffff);
            icon.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff),
                    new InsetDrawable(glass,inset),null));
            icon.setPadding(l,t,r,b);
        }
    }

    private OttControls(PlayerView view, PlayerControlView controls, DefaultTimeBar bar, SharedPreferences settings) {
        this.view = view;
        this.bar = bar;
        dp = view.getResources().getDisplayMetrics().density;
        timeline = new SakugaTimeline(settings);
        glow = settings.getBoolean("progress",true);
        motion = settings.getBoolean("motion",true) && settings.getBoolean("timeline",true)
                && ValueAnimator.areAnimatorsEnabled();
        bar.setPlayedColor(settings.getBoolean("redTrack",true) ? 0xffff4242 : Color.WHITE);
        bar.setScrubberColor(Color.TRANSPARENT);
        bar.addListener(this);
        bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> setBounds(0,0,r-l,b-t));
        bar.getOverlay().add(this);
        controls.setProgressUpdateListener((time,buffered) -> {
            if (!held) { position = time; invalidateSelf(); }
        });
    }

    @Override public void onScrubStart(TimeBar bar,long ms) {
        held = true;
        onScrubMove(bar,ms);
    }
    @Override public void onScrubMove(TimeBar bar,long ms) { position = ms; invalidateSelf(); }
    @Override public void onScrubStop(TimeBar bar,long ms,boolean cancelled) {
        held = false;
        until = SystemClock.uptimeMillis()+460;
        onScrubMove(bar,cancelled && view.getPlayer()!=null ? view.getPlayer().getCurrentPosition() : ms);
    }
    @Override public void draw(Canvas canvas) {
        Player player = view.getPlayer();
        if (player == null || player.getDuration() <= 0 || !bar.isEnabled()) return;
        float fraction = Math.min(1,Math.max(0,position/(float)player.getDuration()));
        float left = bar.getPaddingLeft()+8*dp;
        float x = left + fraction*(bar.getWidth()-bar.getPaddingRight()-8*dp-left);
        timeline.draw(canvas,bar.getWidth(),bar.getHeight(),dp,x,(held?8:6)*dp,held,glow,motion);
        if (motion && bar.isShown() && (held || SystemClock.uptimeMillis()<until)) bar.postInvalidateOnAnimation();
    }
    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
