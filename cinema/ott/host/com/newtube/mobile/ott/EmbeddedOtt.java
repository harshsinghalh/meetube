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
    private static final String EFFECTS = HostHooks.OPTIONS;
    private android.graphics.SurfaceTexture producer;
    private android.view.Surface copySource;
    private android.view.Surface surface(TextureView view) {
        android.graphics.SurfaceTexture frame = view.getSurfaceTexture();
        if (frame != producer) {
            if (copySource != null) copySource.release();
            producer = frame;
            copySource = frame == null ? null : new android.view.Surface(frame);
        }
        return copySource;
    }
    private final PlayerView video;
    private final SharedPreferences options;
    private Player player;
    private LightStrip lights;

    public static void start(Application app) {
        com.newtube.mobile.ui.hable.Hable.ott = com.euthopiar.HableOtt::command;
        com.newtube.mobile.ui.hable.Hable.install(app);
        HostHooks.hable = com.newtube.mobile.ui.hable.Hable::shortcut;
        HostHooks.stems = a -> com.newtube.mobile.stems.StemPanel.button(a, com.newtube.mobile.stems.StemPanel.OTT);
        HostHooks.stemProcessor = () -> new com.newtube.mobile.stems.StemAudio(true);
        HostHooks.resetMix = () -> com.newtube.mobile.stems.StemPanel.reset(com.newtube.mobile.stems.StemPanel.OTT);
        HostHooks.studioFont = com.liskovsoft.smartyoutubetv2.tv.R.font.app_plus_jakarta_sans_medium;
        HostHooks.grade = com.newtube.mobile.ui.vision.Vision::bind;
        HostHooks.vision = com.newtube.mobile.ui.vision.Vision::open;
        HostHooks.adaptive = com.newtube.mobile.ui.vision.Vision::toggle;
        HostHooks.prism = com.newtube.mobile.ui.common.Prism::new;
        HostHooks.pulse = com.newtube.mobile.ui.common.Prism::pulseAll;
        HostHooks.video = view -> {
            com.newtube.mobile.ui.vision.Vision.bind(view);
            int id = com.liskovsoft.smartyoutubetv2.tv.R.id.ott_effect_owner;
            EmbeddedOtt owner = (EmbeddedOtt)view.getTag(id);
            if (owner == null) view.setTag(id, new EmbeddedOtt(view));
            else if (view.isAttachedToWindow() && owner.player != view.getPlayer()) {
                owner.onViewDetachedFromWindow(view);
                owner.onViewAttachedToWindow(view);
            }
        };
        HostHooks.decor = (context, style) -> {
            var effect = new com.newtube.mobile.ui.common.HomeEffect(context, null);
            SharedPreferences prefs = context.getSharedPreferences(EFFECTS,0);
            effect.applyEffect(style,prefs.getInt("density",1),prefs.getInt("drift",1));
            return effect;
        };
        HostHooks.save = (context, changes) -> {
            android.net.Uri uri = android.net.Uri.parse("content://"+context.getPackageName()+".myott.styles");
            Bundle result = context.getContentResolver().call(uri,"save",null,changes);
            return result != null && result.getBoolean("saved");
        };
        HostHooks.search = activity -> com.newtube.mobile.ui.search.SiriGlow.playOnce(activity);
        HostHooks.refresh = context -> {
            if (context.getSharedPreferences(EFFECTS,0).getBoolean("sound",true))
                com.newtube.mobile.ui.common.RefreshFeedback.sound(context,
                        com.liskovsoft.smartyoutubetv2.tv.R.raw.refresh_pop,.4f);
        };
        HostHooks.timeline = () -> new com.newtube.mobile.cinema.SakugaTimeline(
                app.getSharedPreferences(EFFECTS,0))::draw;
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
        HighRefresh.applyIndependent(activity, prefs.getBoolean("refresh", true) && prefs.getBoolean("motion", true));
    }

    // Coalesce a settings save into one pass. Editing side light intensity must not
    // restart Chromium, and changing lettering must not drop the captured light frame.
    private boolean lightsDirty, motionDirty;
    private final Runnable applyVideoOptions = this::refreshLayers;
    private final SharedPreferences.OnSharedPreferenceChangeListener onOptions = this::changed;
    private void changed(SharedPreferences ignored, String key) {
        if (player == null) return;
        if (key == null || "safe".equals(key) || "motion".equals(key)) {
            lightsDirty = motionDirty = true;
        } else switch (key) {
            case "seek": case "particles": case "words":
                motionDirty = true;
                break;
            case "edges": case "left": case "right": case "corners": case "sparkle":
            case "gradient": case "spread": case "falloff": case "cuts": case "brightness":
            case "colour": case "strength": case "smooth": case "precision": case "performance":
                lightsDirty = true;
                break;
            default: return;
        }
        video.removeCallbacks(applyVideoOptions);
        video.postOnAnimation(applyVideoOptions);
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
        options.registerOnSharedPreferenceChangeListener(onOptions);
        lightsDirty = motionDirty = true;
        refreshLayers();
    }

    private void refreshLayers() {
        if (player == null || !video.isAttachedToWindow()) return;
        if (lightsDirty) {
            lightsDirty = false;
            if (lights != null) lights.close();
            lights = null;
            View surface = video.getVideoSurfaceView();
            if (surface instanceof TextureView) {
                TextureView texture = (TextureView) surface;
                lights = LightStrip.attach(video, texture, () -> surface(texture), () -> texture,
                        () -> video.getPlayer() != null && video.getPlayer().isPlaying(), options);
            }
        }
        if (motionDirty) {
            motionDirty = false;
            if (options.getBoolean("seek", true)) SakugaLayer.open(video, options);
            else SakugaLayer.close(video);
        }
    }

    @Override public void onPositionDiscontinuity(Player.PositionInfo from, Player.PositionInfo to, int reason) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK && options.getBoolean("seek", true)) {
            SakugaMotion.seek(video, to.positionMs > from.positionMs, options);
        }
    }

    @Override public void onViewDetachedFromWindow(View view) {
        if (player != null) player.removeListener(this);
        player = null;
        options.unregisterOnSharedPreferenceChangeListener(onOptions);
        video.removeCallbacks(applyVideoOptions);
        if (lights != null) lights.close();
        lights = null;
        if (copySource != null) copySource.release();
        producer = null;
        copySource = null;
        SakugaLayer.close(video);
    }
}
