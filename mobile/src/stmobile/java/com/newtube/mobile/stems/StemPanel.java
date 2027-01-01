package com.newtube.mobile.stems;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.newtube.mobile.ui.hable.HableViews;

import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.function.IntConsumer;

/** The live mix is local to its player and session. Icon visibility survives a restart. */
public final class StemPanel {
    public static final int TUBE = 0, TUNE = 1, OTT = 2;
    private static final AtomicIntegerArray mixes = new AtomicIntegerArray(
            new int[]{StemMix.ALL, StemMix.ALL, StemMix.ALL});
    private StemPanel() {}

    static int levels(int owner) { return mixes.get(owner); }
    public static void reset(int owner) { mixes.set(owner, StemMix.ALL); }
    public static boolean tubeButton(Context c) {
        return c.getSharedPreferences("stemfusion_video", 0).getBoolean("shortcut", true);
    }
    public static void tubeButton(Context c, boolean visible) {
        c.getSharedPreferences("stemfusion_video", 0).edit().putBoolean("shortcut",visible).apply();
        if (!visible) reset(TUBE);
    }

    private static int dp(Context c, int n) {
        return Math.round(c.getResources().getDisplayMetrics().density * n);
    }

    public static View button(Activity activity, int owner) {
        ImageButton icon = new ImageButton(activity);
        icon.setContentDescription("StemFusion audio mixer");
        icon.setImageResource(R.drawable.ic_stemfusion);
        icon.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        int pad = dp(activity,12);
        icon.setPadding(pad,pad,pad,pad);
        GradientDrawable surface = new GradientDrawable();
        surface.setShape(GradientDrawable.OVAL);
        surface.setColors(new int[]{0x753b3e48,0x86161720});
        surface.setStroke(Math.max(1,dp(activity,1)), 0x45ffffff);
        icon.setBackground(new RippleDrawable(ColorStateList.valueOf(0x36ffffff),surface,null));
        icon.setOnClickListener(v -> show(activity,owner));
        return icon;
    }

    public static void show(Context c, int owner) {
        while (!(c instanceof Activity) && c instanceof ContextWrapper) c = ((ContextWrapper)c).getBaseContext();
        if (!(c instanceof Activity a) || a.isFinishing() || a.isDestroyed()) return;
        HableViews ui = new HableViews(a, new GlassTheme(GlassTheme.MIDNIGHT,com.newtube.mobile.ui.common.Glass.isSolid(),true,1), false);
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(a);
        scroll.setBackground(ui.pane(30,true));
        LinearLayout sheet = ui.box(true);
        int inset = dp(a,20);
        sheet.setPadding(inset,inset,inset,inset);
        scroll.addView(sheet);
        LinearLayout head = ui.box(false);
        TextView title = ui.text("StemFusion",23,ui.theme.ink);
        title.setTypeface(ui.strong);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        ui.weight(head,title,0);
        head.addView(ui.button("Done",dialog::dismiss));
        ui.add(sheet,head,0);
        String player = owner == TUNE ? "MeeTune" : owner == OTT ? "My OTT" : "MeeTube";
        ui.add(sheet,ui.text(player+"  ·  Live stereo mix",16,ui.theme.accent),10);
        ui.add(sheet,ui.text("Estimates from decoded stereo audio. Mono and passthrough bypass the mix.",14,ui.theme.secondary),6);
        if (owner == TUNE && com.newtube.mobile.ui.meetune.MeeTuneBitPerfect.requested()) {
            ui.add(sheet,ui.text("Live mix is bypassed while your USB DAC is in bit-perfect mode.",14,ui.theme.ink),10);
        } else {
            controls(a,ui,sheet,false,levels(owner), value -> mixes.set(owner,value));
            if (owner == TUNE) com.newtube.mobile.ui.meetune.VocalBalance.add(a,ui,sheet);
        }
        ui.add(sheet,ui.text("Separated tracks",17,ui.theme.ink),18);
        ui.add(sheet,ui.text("Open a .stemfusion file to mix vocals, drums, bass and other instruments locally.",14,ui.theme.secondary),6);
        ui.add(sheet,ui.button("Open a stem mix",() -> {
            dialog.dismiss();
            a.startActivity(new Intent(a, StemPlayerActivity.class));
        }),12);
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setDimAmount(.44f);
        dialog.show();
        window.setLayout(Math.min(dp(a,480), a.getResources().getDisplayMetrics().widthPixels - dp(a,16)), -2);
    }

    static void controls(Activity a, HableViews ui, LinearLayout body, boolean separated, int initial,
                         IntConsumer update) {
        String[] names = separated ? new String[]{"Vocals","Drums","Bass","Other instruments"}
                : new String[]{"Voice center","Drum attack","Bass","Stereo space"};
        int[] value = {initial};
        SeekBar[] bars = new SeekBar[4];
        TextView[] labels = new TextView[4];
        for (int index = 0; index < 4; index++) {
            final int i = index;
            LinearLayout row = ui.box(false);
            ui.weight(row,ui.text(names[i],15,ui.theme.ink),0);
            labels[i] = ui.text(StemMix.gain(initial,i)+"%",14,ui.theme.secondary);
            row.addView(labels[i]);
            ui.add(body,row,10);
            SeekBar bar = bars[i] = new SeekBar(a);
            bar.setMax(100);
            bar.setProgress(StemMix.gain(initial,i));
            bar.setContentDescription(names[i]);
            bar.setProgressTintList(ColorStateList.valueOf(ui.theme.accent));
            bar.setThumbTintList(ColorStateList.valueOf(ui.theme.ink));
            bar.setMinimumHeight(dp(a,48));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar b) {}
                @Override public void onStopTrackingTouch(SeekBar b) {}
                @Override public void onProgressChanged(SeekBar b, int gain, boolean user) {
                    int next = StemMix.change(value[0],i,gain);
                    if (next == 0) {
                        b.setProgress(StemMix.gain(value[0],i));
                        Toast.makeText(a,"Keep at least one channel audible",Toast.LENGTH_SHORT).show();
                        return;
                    }
                    value[0] = next;
                    labels[i].setText(gain+"%");
                    update.accept(next);
                }
            });
            body.addView(bar,new LinearLayout.LayoutParams(-1,dp(a,48)));
        }
        ui.add(body,ui.button("Reset mix",() -> {
            for (SeekBar bar : bars) bar.setProgress(100);
        }),6);
    }
}
