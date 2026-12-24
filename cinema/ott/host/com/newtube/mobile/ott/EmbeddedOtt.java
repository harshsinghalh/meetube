package com.newtube.mobile.ott;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.TextureView;
import android.view.View;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;
import com.euthopiar.EuthopiarApp;
import com.euthopiar.HostHooks;
import com.newtube.mobile.cinema.LightStrip;
import com.newtube.mobile.cinema.SakugaLayer;
import com.newtube.mobile.cinema.SakugaMotion;
import com.newtube.mobile.ui.common.HighRefresh;

/** Loaded solely in :myott. No host account, player or playlist crosses this boundary. */
public final class EmbeddedOtt implements View.OnAttachStateChangeListener, Player.Listener {
    private static final String EFFECTS = "myott_player_options";
    private final PlayerView video;
    private final SharedPreferences options;
    private Player player;
    private LightStrip lights;

    public static void start(Application app) {
        HostHooks.video = EmbeddedOtt::new;
        HostHooks.styles = EmbeddedOtt::apply;
        EuthopiarApp runtime = new EuthopiarApp();
        runtime.startInHost(app);
        app.registerComponentCallbacks(runtime);
    }

    static void apply(Activity activity, Intent source) {
        SharedPreferences prefs = activity.getSharedPreferences(EFFECTS, Context.MODE_PRIVATE);
        Bundle options = source == null ? null : source.getBundleExtra(MyOttActivity.STYLES);
        if (options != null) {
            SharedPreferences.Editor edit = prefs.edit().clear();
            for (String key : options.keySet()) {
                Object value = options.get(key);
                if (value instanceof Boolean) edit.putBoolean(key, (Boolean)value);
                if (value instanceof Integer) edit.putInt(key, (Integer)value);
            }
            edit.apply();
        }
        HighRefresh.apply(activity, prefs.getBoolean("refresh", true) && prefs.getBoolean("motion", true));
    }

    EmbeddedOtt(PlayerView video) {
        this.video = video;
        options = video.getContext().getSharedPreferences(EFFECTS, Context.MODE_PRIVATE);
        video.addOnAttachStateChangeListener(this);
        if (video.isAttachedToWindow()) onViewAttachedToWindow(video);
    }

    @Override public void onViewAttachedToWindow(View view) {
        player = video.getPlayer();
        if (player == null) return;
        player.addListener(this);
        View surface = video.getVideoSurfaceView();
        if (surface instanceof TextureView) {
            TextureView texture = (TextureView)surface;
            lights = LightStrip.attach(video, texture, () -> null, () -> texture,
                    () -> video.getPlayer() != null && video.getPlayer().isPlaying(), options);
        }
        if (options.getBoolean("seek", true)) SakugaLayer.open(video, options);
    }

    @Override public void onPositionDiscontinuity(Player.PositionInfo from, Player.PositionInfo to, int reason) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK && options.getBoolean("seek", true)) {
            SakugaMotion.seek(video, to.positionMs > from.positionMs);
        }
    }

    @Override public void onViewDetachedFromWindow(View view) {
        if (player != null) player.removeListener(this);
        player = null;
        if (lights != null) lights.close();
        lights = null;
        SakugaLayer.close(video);
    }
}
