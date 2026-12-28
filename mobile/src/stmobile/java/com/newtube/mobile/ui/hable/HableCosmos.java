package com.newtube.mobile.ui.hable;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import java.util.Random;

/** A dark central lens, foreground dust and a second image of the far side of the disc. */
final class HableCosmos {
    private static final float[] DUST=new float[320];
    private static final float[] STARS=new float[116];
    private static final float[] LANE=new float[220];
    static {
        // Stable positions at every size and across palette and activity changes.
        Random seed=new Random(31273);
        for(float[] layer:new float[][]{DUST,STARS,LANE}){
            for(int i=0;i<layer.length;i+=2){
                double a=seed.nextDouble()*2*Math.PI;
                double r=.792*Math.sqrt(seed.nextDouble());
                if(layer==LANE) {
                    r=.325+.442*seed.nextDouble();
                    layer[i]=(float)(Math.cos(a)*r);
                    layer[i+1]=(float)(Math.sin(a)*r*.21+seed.nextGaussian()*.016);
                } else {
                    layer[i]=(float)(Math.cos(a)*r);
                    layer[i+1]=(float)(Math.sin(a)*r);
                }
            }
        }
    }

    private HableOrb.Tone tone;
    private Shader galaxy,plane,horizon;

    void style(HableOrb.Tone next){
        if(next==tone)return;
        tone=next;
        boolean silver=tone.light==Color.WHITE;
        int gold=silver ? tone.cool : 0xffffb355;
        int ivory=silver ? Color.WHITE : 0xffffecc5;
        int twilight=silver ? tone.dark : 0xffff6044;
        galaxy=new RadialGradient(-.29f,-.27f,1.14f,
                new int[]{tone.dark,0xff0b0d20,0xff030611,tone.shadow},
                new float[]{0,.39f,.73f,1},Shader.TileMode.CLAMP);
        plane=new LinearGradient(-.77f,0,.77f,0,
                new int[]{HableOrb.Tone.alpha(twilight,0),twilight,gold,ivory,Color.WHITE,tone.light,tone.cool,HableOrb.Tone.alpha(tone.cool,0)},
                new float[]{0,.13f,.28f,.4f,.59f,.69f,.85f,1},Shader.TileMode.CLAMP);
        horizon=new RadialGradient(0,0,.52f,
                new int[]{0xff01030a,0xff01030a,0xff100917,ivory,gold,HableOrb.Tone.alpha(twilight,100),0x00000000},
                new float[]{0,.37f,.41f,.441f,.467f,.547f,1},Shader.TileMode.CLAMP);
    }

    void draw(Canvas c,Paint p,double phase,float level){
        p.setColor(Color.WHITE);p.setShader(galaxy);
        c.drawCircle(0,0,.814f,p);
        p.setShader(null);
        int save=c.save();
        c.rotate((float)phase*6);
        p.setStrokeWidth(.013f);p.setColor(tone.cool);p.setAlpha(148);
        c.drawPoints(DUST,p);
        c.rotate((float)phase*-13);
        p.setStrokeWidth(.024f);p.setColor(Color.WHITE);p.setAlpha(210);
        c.drawPoints(STARS,p);
        p.setAlpha(224);
        spark(c,p,-.48f,-.38f,.045f);
        spark(c,p,.42f,.49f,.034f);
        c.restoreToCount(save);

        save=c.save();
        c.rotate(-18f+5*(float)Math.sin(phase*.64));
        float tilt=.127f+.028f*(float)Math.sin(phase*.83)+.04f*level;
        p.setStyle(Paint.Style.STROKE);p.setShader(plane);
        // Far edge, then the light bent above the shadow.
        arc(c,p,.741f,tilt,180,180,.199f,64);
        arc(c,p,.74f,tilt,180,180,.044f,192);
        arc(c,p,.345f,.332f,185,175,.121f,132);
        arc(c,p,.34f,.328f,187,166,.035f,237);
        arc(c,p,.403f,.386f,204,102,.011f,139);
        arc(c,p,.42f,.371f,264,72,.018f,146);
        // Let the shadow occult the dust. Only the near rim crosses its face.
        p.setStrokeWidth(.014f);p.setAlpha(198);
        c.drawPoints(LANE,p);

        int lens=c.save();
        float radius=1+.09f*level;
        c.scale(radius,radius);
        p.setStyle(Paint.Style.FILL);p.setShader(horizon);p.setAlpha(255);
        c.drawCircle(0,0,.52f,p);
        c.restoreToCount(lens);

        // The near edge crosses in front of the dark core. Highlights travel
        // along the projected ellipse rather than rotating the entire silhouette.
        p.setStyle(Paint.Style.STROKE);p.setShader(plane);
        arc(c,p,.741f,tilt,0,180,.138f,121);
        arc(c,p,.74f,tilt,0,180,.055f,241);
        arc(c,p,.719f,tilt*.74f,0,180,.014f,235);
        arc(c,p,.74f,tilt*1.43f,0,180,.018f,173);
        p.setShader(null);p.setColor(Color.WHITE);
        arc(c,p,.677f,tilt,17,143,.019f,219);
        double orbit=1.4+phase*.85;
        float x=(float)Math.cos(orbit)*.61f;
        float y=(float)Math.sin(orbit)*tilt;
        if(y>=0 || Math.abs(x)>.39f) spark(c,p,x,y,.059f+.043f*level);
        c.restoreToCount(save);
    }

    private static void arc(Canvas c,Paint p,float w,float h,float start,float sweep,float stroke,int alpha){
        p.setAlpha(alpha);p.setStrokeWidth(stroke);
        c.drawArc(-w,-h,w,h,start,sweep,false,p);
    }

    private static void spark(Canvas c,Paint p,float x,float y,float size){
        p.setStrokeWidth(.018f);
        c.drawLine(x-size,y,x+size,y,p);
        c.drawLine(x,y-size,x,y+size,p);
    }
}
