package com.newtube.mobile.cinema;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** Offline test loop. Exercises the same capture, colour, control and motion code as the watch page. */
public final class CinemaPreview extends Activity implements SurfaceHolder.Callback {
    private FrameLayout root;
    private SurfaceView video;
    private LightStrip strip;
    private ImageButton play;
    private MediaPlayer player;
    private SeekBar bar;
    private TextView clock;
    private boolean resumed;
    private int position;

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(5894); // immersive, layout stable, fullscreen
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        video = new SurfaceView(this);
        root.addView(video, new FrameLayout.LayoutParams(1,1,Gravity.CENTER));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int width = Math.min(r-l,(b-t)*16/9);
            int height = Math.min(b-t,(r-l)*9/16);
            if (width != video.getWidth() || height != video.getHeight()) {
                video.setLayoutParams(new FrameLayout.LayoutParams(width, height, Gravity.CENTER));
            }
        });
        video.getHolder().addCallback(this);
        LinearLayout top = row(Gravity.TOP, 18);
        ImageButton close = button(top, R.id.mobile_player_back, R.drawable.ic_mobile_back_arrow, "Back", 48);
        close.setOnClickListener(v -> finish());
        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.VERTICAL);
        title.addView(label("Afterglow", 18, true));
        title.addView(label("Cinema  /  Side lighting test", 12, false));
        top.addView(title, new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout centre = row(Gravity.CENTER, 0);
        ImageButton previous = button(centre, R.id.mobile_player_previous, R.drawable.ic_player_previous, "Back two seconds", 48);
        play = button(centre, R.id.mobile_player_play_pause, R.drawable.ic_player_pause, getString(R.string.mobile_player_pause), 64);
        ImageButton next = button(centre, R.id.mobile_player_next, R.drawable.ic_player_next, "Forward two seconds", 48);
        previous.setOnClickListener(v -> skip(-2000));
        next.setOnClickListener(v -> skip(2000));
        play.setOnClickListener(v -> {
            if (player == null) return;
            SakugaMotion.tap(play);
            if (player.isPlaying()) player.pause(); else player.start();
            updateIcon();
        });
        LinearLayout bottom = row(Gravity.BOTTOM, 20);
        bottom.setId(R.id.mobile_player_bottom_row);
        bottom.setPadding(dp(15),dp(8),dp(15),dp(8));
        clock = label("0:00",12,true);
        bottom.addView(clock);
        bar = new SeekBar(this);
        bar.setContentDescription("Test video position");
        bar.setMax(12000);
        bar.setProgressTintList(ColorStateList.valueOf(0xffb7abf7));
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        bottom.addView(bar,new LinearLayout.LayoutParams(0,dp(40),1));
        bottom.addView(label("0:12",12,true));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar,int pos,boolean user) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (player != null) player.seekTo(bar.getProgress());
            }
        });
        GlassControls.style(play, previous, next, close, bottom);
    }

    private LinearLayout row(int gravity, int margin) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setClipChildren(false);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1,-2,gravity);
        params.setMargins(dp(26),dp(margin),dp(26),dp(margin));
        root.addView(box, params);
        return box;
    }

    private TextView label(String text, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setTextColor(Color.WHITE);
        v.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        v.setShadowLayer(dp(4),0,dp(1),0xcc111329);
        v.setTextSize(sp);
        v.setText(text);
        return v;
    }

    private ImageButton button(LinearLayout row, int id, int icon, String hint, int size) {
        ImageButton b = new ImageButton(this);
        b.setId(id);
        b.setImageResource(icon);
        b.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        b.setContentDescription(hint);
        b.setBackgroundColor(0x66091126);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setPadding(dp(12),dp(12),dp(12),dp(12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(size),dp(size));
        params.setMargins(dp(7),0,dp(7),0);
        row.addView(b,params);
        return b;
    }

    private void updateIcon() {
        boolean playing = player.isPlaying();
        play.setImageResource(playing ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
        play.setContentDescription(getString(playing ? R.string.mobile_player_pause : R.string.mobile_player_play));
    }

    private void skip(int delta) {
        if (player == null) return;
        player.seekTo(Math.max(0, Math.min(11999, player.getCurrentPosition()+delta)));
        SakugaMotion.seek(root, delta > 0);
    }

    private final Runnable timer = new Runnable() {
        @Override public void run() {
            if (player == null) return;
            int ms = player.getCurrentPosition();
            if (!bar.isPressed()) bar.setProgress(ms);
            clock.setText(ms < 10000 ? "0:0" + ms/1000 : "0:" + ms/1000);
            root.postDelayed(this,150);
        }
    };

    private void startLoop() {
        if (player != null || !resumed || !video.getHolder().getSurface().isValid()) return;
        player = MediaPlayer.create(this, R.raw.tide);
        if (player == null) {
            Toast.makeText(this, "This device cannot play the test clip.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        player.setDisplay(video.getHolder());
        player.setLooping(true);
        player.seekTo(position);
        player.start();
        updateIcon();
        strip = LightStrip.attach(root,video,() -> video.getHolder().getSurface(),
                () -> player != null && player.isPlaying());
        SakugaLayer.open(root);
        root.post(timer);
    }

    private void stopLoop() {
        if (strip != null) strip.close();
        strip = null;
        SakugaLayer.close(root);
        root.removeCallbacks(timer);
        if (player != null) {
            position = player.getCurrentPosition();
            player.release();
            player = null;
        }
    }

    @Override protected void onResume() { super.onResume(); resumed = true; startLoop(); }
    @Override protected void onPause() { resumed = false; stopLoop(); super.onPause(); }
    @Override public void surfaceCreated(SurfaceHolder h) { startLoop(); }
    @Override public void surfaceDestroyed(SurfaceHolder h) { stopLoop(); }
    @Override public void surfaceChanged(SurfaceHolder h,int format,int width,int height) {}
}
