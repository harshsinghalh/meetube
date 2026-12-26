package com.newtube.mobile.ui.meetune;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/** Original ink drawings and glass fragments. Coordinates are in a 400 by 116 artboard.
 * The artboard lives only inside the strip. No additional player, bitmaps or frame timer. */
final class JoiCutIn {
    private static final int BLACK = 0xff071123, PAPER = 0xfff1fbff;
    private static final int[] COLOURS = {0xff58efff,0xffff4266,0xffffd14f,0xffad93ff};
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path line = new Path(), mask = new Path(), shard = new Path();
    private final RectF rect = new RectF();
    private final Matrix lightPosition = new Matrix();
    private final Shader[] iris = new Shader[4], field = new Shader[4];
    private final Shader flare = new LinearGradient(-68,0,62,26,
            new int[]{0x00a7f6ff,0x42d5fbff,0xd2ffffff,0x77b2eeff,0x00ccfaff},
            new float[]{0,.38f,.5f,.59f,1}, Shader.TileMode.CLAMP);
    private final int mode, style, density;
    private final boolean characters;
    private int tone;
    private boolean tracking;
    private int sampled;
    private float phase, opening, stroke;

    JoiCutIn(int mode, int style, int amount, boolean characters) {
        this.mode = mode;
        this.style = style;
        this.characters = characters;
        density = amount;
        for (int i=0; i<4; i++) {
            iris[i] = new RadialGradient(0,0,26,
                    new int[]{BLACK,BLACK,COLOURS[i],COLOURS[i],BLACK},
                    new float[]{0,.32f,.44f,.75f,1}, Shader.TileMode.CLAMP);
            field[i] = new LinearGradient(0,0,400,85,
                    new int[]{BLACK,COLOURS[i],PAPER,COLOURS[i],BLACK},
                    new float[]{0,.27f,.53f,.81f,1}, Shader.TileMode.CLAMP);
        }
    }

    private static float smooth(float x) {
        float t = Math.min(1,Math.max(0,x));
        return t*t*(3-2*t);
    }

    private void colour(int argb) {
        ink.setShader(null);
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(argb);
    }

    private void trace(Canvas c, Path path, int color, float width) {
        colour(color);
        ink.setStrokeWidth(width);
        ink.setStyle(Paint.Style.STROKE);
        c.drawPath(path,ink);
    }

    private void shape(float p) {
        mask.rewind();
        if (style == 1) {
            mask.addRect(0,30,400,87,Path.Direction.CW);
        } else if (style == 2) {
            mask.moveTo(3,76); mask.lineTo(89,53); mask.lineTo(62,52);
            mask.lineTo(302,20); mask.lineTo(288,14); mask.lineTo(396,8);
            mask.lineTo(367,40); mask.lineTo(395,35); mask.lineTo(351,60);
            mask.lineTo(371,62); mask.lineTo(240,89); mask.lineTo(255,79);
            mask.lineTo(14,107); mask.lineTo(33,91); mask.lineTo(1,94);
            mask.close();
        } else {
            mask.moveTo(0,21); mask.lineTo(51,24); mask.lineTo(43,19);
            mask.quadTo(146,25+5*p,235,19);
            mask.lineTo(292,4); mask.lineTo(276,18); mask.lineTo(394,10);
            mask.lineTo(383,23); mask.lineTo(400,20); mask.lineTo(399,101);
            mask.lineTo(360,97); mask.lineTo(309,112); mask.lineTo(320,94);
            mask.quadTo(150,89-6*p,68,101); mask.lineTo(79,96); mask.lineTo(0,102);
            mask.close();
        }
    }

    private void eye(Canvas c, float x, float y, float scale, float gaze, float blink) {
        int save = c.save();
        ink.setStrokeWidth(1.3f);
        c.translate(x,y);
        c.scale(scale,Math.abs(scale)*blink);
        line.rewind();
        line.moveTo(-82,-31); line.cubicTo(-31,-23,30,-31,76,14);
        line.quadTo(-26,51,-64,-5); line.close();
        colour(PAPER);
        c.drawPath(line,ink);
        int clip = c.save();
        c.clipPath(line);
        c.translate(gaze,0);
        ink.setShader(iris[tone]);
        c.drawCircle(0,0,27,ink);
        colour(BLACK);
        c.drawCircle(0,-1,10,ink);
        for (int i=0;i<19;i++) {
            c.rotate(360f/19);
            colour(i%2 == 0 ? 0x77031332 : 0x99ffffff);
            c.drawLine(0,12+i%4,0,22,ink);
        }
        colour(PAPER);
        c.drawCircle(-9,-9,5.2f,ink);
        c.drawCircle(9,8,2.7f,ink);
        c.drawRect(-32,-4,32,-2,ink);
        c.restoreToCount(clip);
        trace(c,line,BLACK,3.4f);
        // Tapered upper lid, ink lashes, reflected light and brow.
        line.rewind();
        line.moveTo(-98,-44); line.quadTo(-20,-23,26,-16);
        line.lineTo(84,20); line.quadTo(27,-18,-70,-23);
        line.lineTo(-52,-7); line.lineTo(-88,-27); line.lineTo(-75,-25); line.close();
        colour(BLACK);
        c.drawPath(line,ink);
        line.rewind();
        line.moveTo(-72,-50); line.lineTo(-30,-45);
        line.quadTo(4,-40,88,0); line.quadTo(70,-3,-72,-50);
        c.drawPath(line,ink);
        ink.setStrokeWidth(1.4f);
        c.drawLine(-42,21,-55,20,ink);
        c.drawLine(-39,26,-57,24,ink);
        c.drawLine(-29,28,-43,31,ink);
        c.restoreToCount(save);
    }

    private void portrait(Canvas c, int scene, float t) {
        colour(PAPER);
        ink.setShader(field[tone]);
        c.drawRect(0,0,400,116,ink);
        colour(0x91ffffff);
        c.drawRect(65,0,335,116,ink);
        int pass = c.save();
        c.translate(200,58);
        c.rotate(scene%2==0 ? -5 : 6);
        float zoom = 1 + .23f*t + .28f*(1-smooth(t*7));
        c.scale(zoom,zoom);
        float glance = 14*(smooth((t-.37f)*12)-.5f);
        float blink = .07f+.93f*smooth(12*Math.abs(t-.77f));
        if ((scene&1)==0) {
            eye(c,-92,3,1,glance,blink);
            eye(c,92,3,-1,-glance,blink);
        } else {
            eye(c,-18+41*t,2,scene==1 ? -1.78f : 1.84f,glance,blink);
        }
        // Swept locks frame the eyes. Two independently moving planes create parallax.
        for (int i=0;i<11;i++) {
            float x = -254 + i*49 + (i%3)*9 - 24*t;
            float length = i==5 || i==6 ? 91 : i%3==1 ? 68 : 42;
            line.rewind();
            line.moveTo(x,-76); line.quadTo(x+13,-33,x-26,length-53);
            line.quadTo(x+61,-19,x+68,-76); line.close();
            colour(i%2==0 ? BLACK : 0xff122443);
            c.drawPath(line,ink);
            trace(c,line,COLOURS[tone],.85f);
        }
        c.restoreToCount(pass);
    }

    private void facet(Canvas c, float x, float y, float length, float rise, int fill) {
        shard.rewind();
        shard.moveTo(x,y);
        shard.lineTo(x+length,y+rise);
        shard.lineTo(x+length*.58f,y+rise*.68f+3);
        shard.close();
        colour(fill);
        c.drawPath(shard,ink);
    }

    private void cover(Canvas c, Bitmap image, boolean picked, float w, float h, int scene) {
        if (image == null || image.isRecycled()) {
            colour(PAPER);
            ink.setShader(field[tone]);
            c.drawRect(0,0,400,116,ink);
            return;
        }
        float zoom = picked ? 1.06f : 1.26f + (scene%3)*.24f + .36f*(1-smooth(phase*5));
        float s = Math.max(w/image.getWidth(), h/image.getHeight())*zoom;
        float iw = image.getWidth()*s*400/w, ih = image.getHeight()*s*116/h;
        float focus = picked ? .5f : .28f + .105f*(scene%4);
        float left = (400-iw)*(.5f+(scene%2==0?1:-1)*(phase-.5f)*(picked?.38f:.82f));
        float top = (116-ih)*focus;
        rect.set(left,top,left+iw,top+ih);
        colour(PAPER);
        c.drawBitmap(image,null,rect,ink);
        if (picked) return;
        int splits = mode == 6 ? 5 : 2;
        for (int i=0; i<splits; i++) {
            float cut = ((i*131 + 315*phase)%520)-90;
            line.rewind();
            line.moveTo(cut,116); line.lineTo(cut+65,0);
            line.lineTo(cut+108,0); line.lineTo(cut+43,116); line.close();
            int save = c.save();
            c.clipPath(line);
            rect.offset(i%2==0 ? -48:48,(i%2==0 ? 1:-1)*ih*.07f);
            c.drawBitmap(image,null,rect,ink);
            colour(i%2==0 ? 0x7945caff : 0x68110341);
            c.drawRect(0,0,400,116,ink);
            c.restoreToCount(save);
            trace(c,line,0x83ffffff,1);
        }
    }

    void begin(Canvas c, Bitmap image, boolean picked, int w, int h, long time, int period, boolean moving) {
        begin(c,image,picked,w,h,time,period,moving,null);
    }

    void begin(Canvas c, Bitmap image, boolean picked, int w, int h, long time, int period, boolean moving,
               JoiPortrait live) {
        tracking = live != null;
        int interval = tracking ? period : Math.max(1,period*2/5);
        int scene = (int)((time / interval)%8);
        phase = (time%interval)/(float)interval;
        tone = (scene/2 + scene%2)%4;
        stroke = Math.max(.85f,400f/w);
        // A cut every shot and one short full close every four shots.
        opening = tracking || !moving ? 1 : .08f+.92f*smooth(Math.min(1,Math.min((scene%4+phase)*6,
                (4-scene%4-phase)*6)));
        shape(phase);
        c.scale(w/400f,h/116f);
        c.scale(1,opening,200,58);
        trace(c,mask,0xb4081431,4*stroke);
        c.save();
        c.clipPath(mask);
        if (tracking && live.hasFrame()) {
            sampled=live.accent();
            live.draw(c,phase);
        } else if (!tracking && characters && !picked && (mode==5 || mode==4 && scene%3!=2)) portrait(c,scene,phase);
        else cover(c,image,picked,w,h,scene);
        c.scale(400f/w,116f/h);
    }

    void finish(Canvas c, int w, int h, boolean moving) {
        c.scale(w/400f,h/116f);
        int light = tracking && sampled != 0 ? sampled : COLOURS[tone];
        if (moving) {
            float sweep = phase*590-100;
            lightPosition.setTranslate(sweep,0);
            flare.setLocalMatrix(lightPosition);
            colour(PAPER);
            ink.setShader(flare);
            ink.setAlpha(tracking?48:density==0?80:148);
            c.drawRect(0,0,400,116,ink);
            // Speed wedges converge on the focus, never across the eyes.
            for (int i=0;i<10+density*8;i++) {
                float t = (phase*1.8f+i*.381966f)%1;
                int side = i%2==0 ? 1 : -1;
                float y = (i*37)%115;
                float x = (side>0 ? 0 : 400)+side*(t*140-85);
                facet(c,x,y,side*(49+i%5*16),(58-y)*.3f,i%3==0?BLACK:i%3==1?PAPER:light);
            }
            float wave = 1-smooth(phase*6);
            if (!tracking && wave>0) {
                colour(Joi.alpha(light,(int)(wave*76)));
                c.drawRect(0,0,400,116,ink);
            }
        }
        c.restore();
        trace(c,mask,0xbaffffff,stroke);
        if (!moving) return;
        for (int i=0;i<5+density*7;i++) {
            float t = (phase*1.32f+i*.618f)%1;
            float y = (i%2==0 ? 16 + t*17 : 98-t*13);
            float x = 395-416*t;
            facet(c,x,y,21+i%4*8,i%2==0?-17:18,i%3==0 ? light : PAPER);
        }
        if (tracking) return;
        // Two offset ink cuts and a white highlight extend beyond the window.
        float x = 324 - 44*phase;
        line.rewind();
        line.moveTo(x-65,51); line.lineTo(x+15,4); line.lineTo(x-13,45);
        line.lineTo(x+47,22); line.lineTo(x-17,111); line.lineTo(x+9,52);
        line.lineTo(x-38,70); line.lineTo(x-15,33); line.close();
        trace(c,line,BLACK,5*stroke);
        trace(c,line,PAPER,2.4f*stroke);
        trace(c,line,light,.8f*stroke);
    }
}
