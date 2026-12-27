package com.newtube.mobile.ui.meetune;

import android.net.Uri;
import android.view.View;
import android.widget.FrameLayout;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

/** A user-picked silent strip clip. Never takes audio focus or replaces the song player. */
final class JoiStripLoop implements DefaultLifecycleObserver {
    private final FrameLayout host;
    private final Lifecycle lifecycle;
    private PlayerView texture;
    private ExoPlayer player;
    private String source;
    private boolean resumed, visible, failed;
    private final Runnable start = this::startVisible;

    JoiStripLoop(FrameLayout host) {
        this.host = host;
        lifecycle = host.getContext() instanceof LifecycleOwner
                ? ((LifecycleOwner)host.getContext()).getLifecycle() : null;
    }

    void source(String next) {
        if (android.text.TextUtils.equals(source,next)) return;
        release();
        failed = false;
        source = next;
        schedule();
    }

    void attach() {
        if (lifecycle != null) lifecycle.addObserver(this);
        visible = host.isShown();
        schedule();
    }

    void detach() {
        if (lifecycle != null) lifecycle.removeObserver(this);
        resumed = false;
        release();
    }

    void visible(boolean shown) {
        visible = shown;
        schedule();
    }

    @Override public void onPause(LifecycleOwner owner) { resumed = false; release(); }
    @Override public void onResume(LifecycleOwner owner) { resumed = true; schedule(); }

    private boolean active() {
        return source != null && !failed && visible && resumed && host.isShown()
                && host.getWindowVisibility() == View.VISIBLE && host.isAttachedToWindow();
    }

    private void schedule() {
        host.removeCallbacks(start);
        if (!active()) release();
        else if (player == null) host.postDelayed(start,160);
    }

    private void startVisible() {
        if (!active() || player != null || !MeeTuneCanvas.mayMove(host.getContext())) return;
        try {
            if (texture == null) {
                texture = (PlayerView)View.inflate(host.getContext(),
                        com.liskovsoft.smartyoutubetv2.tv.R.layout.joi_loop,null);
                texture.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
                texture.setFocusable(false);
                texture.setClickable(false);
                host.addView(texture,new FrameLayout.LayoutParams(-1,-1));
            }
            ExoPlayer next = new ExoPlayer.Builder(host.getContext()).build();
            player = next;
            next.setTrackSelectionParameters(next.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build());
            next.setVolume(0f);
            next.setRepeatMode(Player.REPEAT_MODE_ONE);
            next.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (player == next) { texture.setAlpha(1); host.invalidate(); }
                }
                @Override public void onPlayerError(PlaybackException error) {
                    host.post(() -> { if (player == next) { failed = true; release(); } });
                }
            });
            texture.setAlpha(0);
            texture.setVisibility(View.VISIBLE);
            texture.setPlayer(next);
            com.newtube.mobile.ui.vision.Vision.bind(texture);
            next.setMediaItem(MediaItem.fromUri(Uri.parse(source)));
            next.prepare();
            next.play();
        } catch (RuntimeException unavailable) {
            failed = true;
            release();
        }
    }

    private void release() {
        host.removeCallbacks(start);
        ExoPlayer old = player;
        player = null;
        if (texture != null) {
            texture.setPlayer(null);
            texture.setVisibility(View.GONE);
        }
        if (old != null) old.release();
    }
}
