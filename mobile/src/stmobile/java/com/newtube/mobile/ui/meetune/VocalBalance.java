package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.newtube.mobile.ui.hable.HableViews;

/** Reuse MeeTune's existing optional model, confirmation and download checks. */
public final class VocalBalance {
    private VocalBalance() {}

    public static void add(Activity a, HableViews ui, LinearLayout body) {
        MeeTuneSongMenu.Row action = MeeTuneSongMenu.karaoke(a);
        if (action == null) return;
        ui.add(body,ui.text("Vocal separation",17,ui.theme.ink),18);
        TextView note = ui.text("",14,ui.theme.secondary);
        ui.add(body,note,6);
        SeekBar mix = new SeekBar(a);
        mix.setContentDescription("Balance between backing and vocals");
        mix.setMax(200);
        mix.setMinimumHeight(Math.round(48*a.getResources().getDisplayMetrics().density));
        mix.setProgressTintList(ColorStateList.valueOf(ui.theme.accent));
        mix.setThumbTintList(ColorStateList.valueOf(ui.theme.ink));
        mix.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar,int position,boolean user) {
                if (user) {
                    MeeTuneKaraoke.balance(position-100);
                    note.setText(label(position-100));
                }
            }
        });
        body.addView(mix,new LinearLayout.LayoutParams(-1,mix.getMinimumHeight()));
        TextView button = ui.button("",action.run);
        ui.add(body,button,8);
        Runnable refresh = () -> {
            if (a.isDestroyed()) return;
            boolean on = MeeTuneKaraoke.isOn();
            KaraokePack.State state = KaraokePack.state(a);
            boolean downloading = state == KaraokePack.State.DOWNLOADING;
            mix.setVisibility(on ? View.VISIBLE : View.GONE);
            mix.setProgress(MeeTuneKaraoke.balance()+100);
            note.setText(on ? MeeTuneKaraoke.isPreparing() ? "Preparing the first audio segment…"
                    : label(MeeTuneKaraoke.balance())
                    : "MeeTune’s optional karaoke model separates vocals on this device. Original audio plays if it falls behind.");
            button.setEnabled(!downloading);
            button.setText(on ? "Turn off separation" : downloading ? "Downloading · "+KaraokePack.percent()+"%"
                    : state == KaraokePack.State.READY ? "Separate vocals" : "Get the vocal model");
        };
        body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                KaraokePack.addListener(refresh);
                MeeTuneKaraoke.addStateListener(refresh);
                refresh.run();
            }
            @Override public void onViewDetachedFromWindow(View v) {
                KaraokePack.removeListener(refresh);
                MeeTuneKaraoke.removeStateListener(refresh);
            }
        });
    }

    private static String label(int balance) {
        if (balance == 0) return "Original mix";
        if (balance == -100) return "Backing only";
        if (balance == 100) return "Vocals only";
        return balance < 0 ? "Vocals reduced by "+(-balance)+"%" : "Backing reduced by "+balance+"%";
    }
}
