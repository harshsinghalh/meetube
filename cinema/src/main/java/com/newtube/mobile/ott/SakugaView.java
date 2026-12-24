package com.newtube.mobile.ott;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.widget.LinearLayout;
import android.view.animation.AnimationUtils;

/** A layered dusk landscape. The wind, ink streaks and flock share a single display clock. */
final class SakugaView extends LinearLayout {
    static final String[] NAMES = {"Ember","Lagoon","Amethyst","Sakura","Honey","Glacier"};
    static final int[] ACCENTS = {0xffff9671,0xff66e4cc,0xffc8a5ff,0xffffa4c5,0xffffcf74,0xff8ccfff};
    static final int[] SKY = {0xffe34735,0xff117e8b,0xff8056dd,0xffcf547c,0xffdb7825,0xff3773ca};
    static final int[] NIGHT = {0xff240e1d,0xff071e2b,0xff19112e,0xff2b1122,0xff25141a,0xff091736};
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path[] hills = new Path[]{new Path(),new Path(),new Path()};
    private final Path gate = new Path();
    private final int theme;
    private final boolean moving, particles;
    private final long start = AnimationUtils.currentAnimationTimeMillis();
    private Shader sky, shade;
    private final Path clip = new Path();

    SakugaView(Context c, int theme, boolean moving, boolean particles) {
        super(c);
        this.theme = theme;
        this.moving = moving;
        this.particles = particles;
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        // Coordinates in a 420 by 240 composition.
        for (int n=0; n<3; n++) {
            Path hill = hills[n];
            hill.moveTo(-30,260);
            for (int x=-30; x<=450; x+=4) {
                double y = 114 + 36*n + 23*Math.sin(x*.021 + n*2.4) + 8*Math.sin(.055*x+n)
                        + 2.5*Math.cos(x*1.64) + 3.3*Math.sin(x*.39+n);
                hill.lineTo(x,(float)y);
            }
            hill.lineTo(450,260);
            hill.close();
        }
        gate.moveTo(-51,0);
        gate.quadTo(0,12,51,0);
        gate.lineTo(45,9);
        gate.quadTo(0,18,-45,9);
        gate.close();
        gate.addRect(-39,20,39,24,Path.Direction.CW);
        gate.addRect(-28,9,-22,90,Path.Direction.CW);
        gate.addRect(22,9,28,90,Path.Direction.CW);
        gate.addRect(-3,10,3,22,Path.Direction.CW);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        clip.rewind();
        float radius = 26*getResources().getDisplayMetrics().density;
        clip.addRoundRect(0,0,w,h,radius,radius,Path.Direction.CW);
        sky = new LinearGradient(0,0,0,h, new int[]{NIGHT[theme],SKY[theme],ACCENTS[theme]},
                new float[]{0,.46f,.78f},Shader.TileMode.CLAMP);
        shade = new LinearGradient(0,0,w*.78f,0,0xef0e0b18,0x000e0b18,Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float t = moving ? (AnimationUtils.currentAnimationTimeMillis()-start)%120000 / 1000f : 0f;
        canvas.save();
        canvas.clipPath(clip);
        ink.setShader(sky);
        canvas.drawRect(0,0,w,h,ink);
        ink.setShader(null);
        float scale = Math.min(w/420f, h/240f);
        canvas.save();
        canvas.translate(w*.77f,h*.385f);
        canvas.scale(scale,scale);
        ink.setColor(0x30fff4d3);
        canvas.drawCircle(0,0,69,ink);
        ink.setColor(0xffffedcc);
        canvas.drawCircle(0,0,57,ink);
        ink.setColor(0x90fff5e1);
        for (int i=0; i<6; i++) {
            float x = (t*7+i*101)%340 - 170;
            canvas.drawRect(x-70, -36+i*14,x, -35+i*14,ink);
        }
        ink.setColor(NIGHT[theme]);
        ink.setStrokeWidth(1.4f);
        for (int i=0; i<5; i++) {
            float x = 118 - (t*21+i*14)%330;
            float y = -34+i%3*8+(float)Math.sin(i+t)*3;
            float dy = (float)Math.sin(t*5+i)*3;
            canvas.drawLine(x-5,y+dy,x,y,ink);
            canvas.drawLine(x,y,x+4,y+dy,ink);
        }
        canvas.restore();
        for (int n=0; n<3; n++) {
            canvas.save();
            canvas.scale(w/420f,h/240f);
            canvas.translate((float)Math.sin(.45*t)*(n+1)*2,0);
            ink.setColor(NIGHT[theme]);
            ink.setAlpha(94+n*80);
            canvas.drawPath(hills[n],ink);
            canvas.restore();
            if (n == 1) {
                canvas.save();
                canvas.translate(w*.77f,h*.41f);
                canvas.scale(scale,Math.max(scale,h/240f));
                ink.setColor(NIGHT[theme]);
                canvas.drawPath(gate,ink);
                canvas.restore();
            }
        }
        if (particles) {
            ink.setColor(0xcffff4d9);
            for (int i=0; i<32; i++) {
                float x = w*(1-(i*.38196f+t*(.05f+(i%4)*.025f))%1f);
                float y = h*((.17f*i+.03f*t)%1f) + 5*(float)Math.sin(t*2+i);
                float r = scale*(1+i%3)*.9f;
                canvas.drawOval(x-r*1.7f,y-r*.5f,x+r,y+r*.55f,ink);
            }
        }
        ink.setShader(shade);
        canvas.drawRect(0,0,w,h,ink);
        ink.setShader(null);
        canvas.restore();
        if (moving && isShown() && hasWindowFocus() && getWindowVisibility() == VISIBLE) postInvalidateOnAnimation();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && moving) invalidate();
    }
}
