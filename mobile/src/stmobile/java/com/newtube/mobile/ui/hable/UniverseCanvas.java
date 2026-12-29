package com.newtube.mobile.ui.hable;

import android.graphics.*;
import java.util.Random;

/** First paint and software fallback. No GL readback or large buffers
 * on the UI thread. Reuse a small set of normalized star paths. */
final class UniverseCanvas {
    private static final int GROUP=128;
    private static final int[] COLORS={0xff8cd5ff,0xffff8ae3,0xffff9560,0xffa39eff,0xfff6f4ff,0xffffffff};
    private static final float[][] STARS=paths();
    private final float[] points=new float[GROUP*2];
    private final Shader glass=new RadialGradient(0,0,.88f,
            new int[]{0xff151e38,0xff070b18,0xff020510,0xff1c2e64},new float[]{0,.61f,.94f,1},Shader.TileMode.CLAMP);

    private static float[][] paths(){
        Random random=new Random(421977);
        float[][] stars=new float[4][GROUP*2*COLORS.length];
        for(int i=0;i<stars[0].length;i+=2){
            double a=random.nextDouble()*Math.PI*2, r=Math.pow(random.nextDouble(),1.45)*.75;
            double dx=Math.cos(a),dy=Math.sin(a);
            double jitter=random.nextGaussian()*.045;
            stars[0][i]=(float)(dx*r);
            stars[0][i+1]=(float)(r*dy*.21+jitter*.66);
            stars[1][i]=(float)(.98*dx*r);
            stars[1][i+1]=(float)(.28*dy*r+jitter);
            double side=i%4==0?1:-1;
            stars[2][i]=(float)(dx*r*.67+side*.28);
            stars[2][i+1]=(float)(dy*r*.35+side*.14+jitter);
            double radius=(i%6==0?.57+jitter:r);
            stars[3][i]=(float)(dx*radius);
            stars[3][i+1]=(float)(dy*radius);
        }
        return stars;
    }

    void draw(Canvas c,Paint p,UniverseMotion m,float level){
        float[] w=m.weights;
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setShader(glass);
        c.drawCircle(0,0,.88f,p);
        p.setShader(null);
        int saved=c.save();
        float scale=7.6f/m.zoom*(1+level*.07f);
        c.scale(scale,scale);
        c.rotate(12+w[2]*25+(float)Math.sin(m.y)*18);
        float cos=(float)Math.cos(m.seconds*.16),sin=(float)Math.sin(m.seconds*.16);
        for(int group=0;group<COLORS.length;group++){
            for(int j=0;j<points.length;j+=2){
                int i=j+group*points.length;
                float x=0,y=0;
                for(int k=0;k<4;k++){
                    x+=STARS[k][i]*w[k];y+=STARS[k][i+1]*w[k];
                }
                float u=x*cos-y*sin,v=x*sin+y*cos;
                x+=(u-x)*w[3];y+=(v-y)*w[3];
                y*=1+(m.x-.28f)*.52f;
                if((x*x+y*y)*scale*scale>.75f){x=4;y=4;}
                points[j]=x;points[j+1]=y;
            }
            p.setColor(COLORS[group]);p.setAlpha(124+group*20+(int)(level*30));
            p.setStrokeWidth(.008f+group*.0016f);
            c.drawPoints(points,p);
        }
        if(w[1]>.01f){
            p.setColor(Color.BLACK);c.drawCircle(0,0,.147f*w[1],p);
            p.setStyle(Paint.Style.STROKE);p.setColor(0xffffcc91);p.setStrokeWidth(.018f);
            c.drawCircle(0,0,.148f*w[1],p);
        }
        c.restoreToCount(saved);
    }
}
