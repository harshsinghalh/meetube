package com.newtube.mobile.cinema;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import com.newtube.mobile.ui.common.GlowProgressBar;

/** One per scrubber. Animation is clocked by the view, independently of Media3 position updates. */
public final class SakugaTimeline {
    private final GlowProgressBar.Head halo = new GlowProgressBar.Head();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean sparks, wind;
    private final float speed;
    private final int accent;
    private boolean down;
    private long changed = -10000, last;
    private float previous, trail;

    public SakugaTimeline(SharedPreferences options) {
        wind = options.getBoolean("wind", true);
        sparks = options.getBoolean("particles", true);
        accent = trackColor(options);
        int tempo = options.getInt("tempo", 1);
        speed = tempo == 0 ? .75f : tempo == 2 ? 1.5f : 1;
        ink.setStrokeCap(Paint.Cap.ROUND);
    }

    public static int trackColor(SharedPreferences prefs) {
        if (!prefs.getBoolean("redTrack",true)) return Color.WHITE;
        switch (prefs.getInt("trackInk",0)) {
            case 1:
                int[] accents = {0xffff514d,0xff64bbff,0xff55e3bb,0xffb997ff,0xffffc05d,0xffff89bb,0xffeffaff};
                return accents[Math.max(0,Math.min(accents.length-1,prefs.getInt("accent",0)))];
            case 2: return 0xff64bbff;
            case 3: return 0xffffc05d;
            case 4: return 0xff55e3bb;
            case 5: return 0xffff89bb;
            default: return 0xffff4444;
        }
    }

    public void draw(Canvas canvas, float width, float height, float density, float x,
                     float radius, boolean active, boolean glow, boolean motion) {
        if (!(radius > 0 && width > 0 && height > 0)) return;
        float cy = height * .5f;
        long now = SystemClock.uptimeMillis();
        if (active != down) {
            changed = now;
            down = active;
            if (active) { previous = x; trail = 0; }
        }
        long ms = (long)((now - changed) * speed);
        float dt = Math.min(80, Math.max(1, now - last));
        last = now;
        trail = (trail + (active ? previous - x : 0)) * (float)Math.exp(-dt / 78f);
        trail = Math.max(-density * 52, Math.min(density * 52, trail));
        previous = x;
        int pass = canvas.save();
        canvas.clipRect(0, 0, width, height);
        if (glow) halo.drawLight(canvas, x, cy, (active ? 28 : 19) * density, accent);
        if (motion && (active || ms < 320)) {
            if (wind && Math.abs(trail) > density) {
                // Two fine wake lines. Keep both away from the thumb.
                ink.setColor(accent);
                ink.setAlpha(Math.round(144 * Math.min(1, Math.abs(trail)/(36*density))));
                ink.setStrokeWidth(1.25f*density);
                for (int side=-1; side<=1; side+=2) {
                    float y = cy + side * (radius+3*density);
                    canvas.drawLine(x+trail*.15f,y,x+trail*(side>0 ? .85f : 1.2f),y+side*2*density,ink);
                }
            }
            if (sparks) {
                // The trail follows finger velocity and reverses with it. No emitter list or timers.
                float length = Math.abs(trail);
                ink.setColor(accent);
                ink.setAlpha(136);
                ink.setStrokeWidth(3 * density);
                canvas.drawLine(x,cy,x + trail,cy,ink);
                ink.setColor(0xffffffff);
                for (int i=0; length > density && i<8; i++) {
                    float phase = ((ms + i * 89) % 280) / 280f;
                    float px = x + trail * (.27f + .94f*phase);
                    float py = cy + (i%2 == 0 ? 1 : -1) * (4 + (i%4+3)*phase*2)*density;
                    ink.setAlpha((int)(218 * (1-phase) * Math.min(1, length/(14*density))));
                    ink.setStrokeWidth(density * (i%3 == 0 ? 1.6f : 1f));
                    canvas.drawLine(px,py,px + trail*.13f,py + (py-cy)*.17f,ink);
                }
            }
            if (!active) {
                float t = ms / 320f;
                ink.setColor(accent);
                ink.setAlpha(Math.round(184 * (1 - t)));
                ink.setStyle(Paint.Style.STROKE);
                ink.setStrokeWidth(density * (2.2f - t));
                canvas.drawCircle(x,cy,radius + density*(2 + 13*t*(2-t)),ink);
                ink.setStyle(Paint.Style.FILL);
            }
            SakugaMotion.scrub(canvas,active,ms,x,cy);
        }
        ink.setColor(accent);
        canvas.drawCircle(x,cy,radius,ink);
        ink.setColor(0xffffffff);
        canvas.drawCircle(x,cy,radius * .69f,ink);
        canvas.restoreToCount(pass);
    }
}
