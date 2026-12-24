package com.newtube.mobile.cinema;

import android.content.res.Resources;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.LinearInterpolator;
import android.view.animation.Transformation;
import android.widget.EditText;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** Transform keyframes ported from Sakuga UI core/motion.js (MIT, assets/sakuga/LICENSE.txt).
 * Legacy view animations compose with the app's property animators and preserve its touch bounds. */
public final class SakugaMotion extends Animation {
    private enum Move {
        PRESS(260, 0,1,1, .3f,1.08f,.8f, .65f,.96f,1.07f, 1,1,1),
        SQUISH(240, 0,1,1, .3f,1.14f,.8f, .6f,.93f,1.12f, 1,1,1),
        POP(280, 0,.4f,.4f, .5f,1.28f,1.28f, .78f,.93f,.93f, 1,1,1),
        LAND(220, 0,1.28f,.7f, .5f,.92f,1.12f, 1,1,1),
        BEAT(360, 0,1,1, .22f,.5f,.5f, .52f,1.6f,1.6f, .78f,.9f,.9f, 1,1,1),
        DIP(180, 0,1,1, .4f,.8f,.8f, 1,1,1),
        PULSE(220, 0,1,1, .25f,.88f,.88f, .6f,1.12f,1.12f, 1,1,1),
        IMPACT(520, 0,1,1, .15f,1.1f,.55f, .26f,1.22f,.3f, .27f,1.5f,.62f,
                .335f,1.5f,.62f, .37f,1.4f,.88f, .41f,1.28f,1.16f, .455f,1.2f,1.24f,
                .57f,1.1f,1.12f, .7f,.95f,.93f, .85f,1.03f,1.03f, 1,1,1);

        final int ms;
        final float[] frames;
        Move(int ms, float... frames) { this.ms = ms; this.frames = frames; }
    }

    private final Move move;
    private final float x, y;
    private SakugaMotion(View v, Move move) {
        this.move = move;
        x = v.getWidth() / 2f;
        y = v.getHeight() / 2f;
        int tempo = Cinema.prefs(v.getContext()).getInt("tempo", 1);
        setDuration(Math.round(move.ms / (tempo == 0 ? .75f : tempo == 2 ? 1.5f : 1f)));
        setInterpolator(new LinearInterpolator());
    }

    @Override protected void applyTransformation(float t, Transformation tr) {
        float[] f = move.frames;
        int i = 3;
        while (i < f.length - 3 && t > f[i]) i += 3;
        float a = (t - f[i - 3]) / (f[i] - f[i - 3]);
        tr.getMatrix().setScale(f[i-2] + a * (f[i+1] - f[i-2]), f[i-1] + a * (f[i+2] - f[i-1]), x, y);
        if (move == Move.IMPACT) {
            float[] angle = ANGLE;
            tr.getMatrix().postRotate(angle[i/3-1] * (1-a) + angle[i/3] * a, x, y);
        }
    }
    private static final float[] ANGLE = {0,0,0,-5,-5,-3,-1,0,0,0,0,0};

    public static void tap(View view) {
        if (view == null || !view.isEnabled() || !view.isClickable() || view instanceof EditText
                || !Cinema.motion(view.getContext(), "motion")) return;
        String id = "";
        try {
            if (view.getId() > 0) id = view.getResources().getResourceEntryName(view.getId());
        } catch (Resources.NotFoundException ignored) { /* generated id */ }
        String group = "buttons", key = "menu";
        Move move = Move.PRESS;
        int dir = 1;
        if (id.contains("play_pause")) {
            group = "transport"; key = "play"; move = Move.IMPACT;
        } else if (id.contains("previous") || id.contains("next")) {
            group = "transport"; key = "skip"; move = Move.SQUISH;
            dir = id.contains("previous") ? -1 : 1;
        } else if (id.contains("like") || id.contains("subscribe")) {
            group = "reaction"; key = id.contains("subscribe") ? "subscribe" : id.contains("dislike") ? "dislike" : "like";
            move = Move.BEAT;
        } else if (id.contains("fullscreen")) {
            group = "transport"; key = "fullscreen"; move = Move.PULSE;
        } else if (id.contains("settings") || id.contains("switch") || view instanceof android.widget.CompoundButton
                || (view.getId() == View.NO_ID && view.findViewById(R.id.settings_row_title) != null)) {
            group = "switches"; move = Move.PULSE;
        } else if (id.contains("nav") || id.contains("tab") || id.contains("card") || id.contains("mini_")) {
            group = "navigation"; move = Move.DIP;
        } else if (id.contains("lock")) key = "lock";
        else if (id.contains("audio")) key = "audio";
        else if (id.contains("speed")) key = "speed";
        else if (id.contains("quality")) key = "quality";
        else if (id.contains("download")) key = "download";
        else if (id.contains("subtitles")) key = "captions";
        else if (id.equals("mobile_controls_root") || id.equals("mobile_player_view")) return;
        if (!Cinema.motion(view.getContext(), group)) return;
        // Don't scale an entire feed, editor or video surface when a container consumed the tap.
        if (view.getHeight() > view.getResources().getDisplayMetrics().density * 152) return;
        play(view, move);
        SakugaLayer.emit(view, key, dir);
    }

    public static void entrance(View v, String group) {
        if (v != null && Cinema.motion(v.getContext(), group)) {
            play(v, group.equals("loading") ? Move.POP : Move.LAND);
        }
    }

    /** Use the same PRESS and LAND keyframes during a timeline gesture. */
    static void scrub(android.graphics.Canvas canvas, boolean pressed, long elapsed, float x, float y) {
        Move move = pressed ? Move.PRESS : Move.LAND;
        if (elapsed < 0 || elapsed >= move.ms) return;
        float[] f = move.frames;
        float t = (float)elapsed / move.ms;
        int i = 3;
        while (i < f.length - 3 && t > f[i]) i += 3;
        float a = (t - f[i - 3]) / (f[i] - f[i - 3]);
        canvas.scale(f[i-2] + a * (f[i+1] - f[i-2]), f[i-1] + a * (f[i+2] - f[i-1]), x, y);
    }

    public static void seek(View area, boolean forward, android.content.SharedPreferences options) {
        if (Cinema.enabled(options, "motion") && options.getBoolean("seek", true) && Cinema.animations(area.getContext()))
            SakugaLayer.emit(area, "seek", forward ? 1 : -1);
    }

    public static void seek(View area, boolean forward) {
        if (Cinema.motion(area.getContext(), "seek")) SakugaLayer.emit(area, "seek", forward ? 1 : -1);
    }

    private static void play(View view, Move move) {
        if (view.getAnimation() == null || view.getAnimation() instanceof SakugaMotion) {
            view.startAnimation(new SakugaMotion(view, move));
        }
    }
}
