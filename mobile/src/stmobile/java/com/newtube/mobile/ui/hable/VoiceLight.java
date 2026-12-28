package com.newtube.mobile.ui.hable;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Four narrow, cached gradient strips. The centre is never painted. */
final class VoiceLight extends View {
    private static final int[] INK={0xefff607d,0xefffba71,0xefc15aff,0xef5876ff,0xef49deff,0xef708dff,0xefff65b5,0xefff607d};
    private static final int[] MASK={0xffffffff,0xbaffffff,0x68ffffff,0x35ffffff,0x13ffffff,0x00ffffff};
    private static final float[] STOPS={0,.035f,.14f,.32f,.59f,1};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Matrix spin=new Matrix();
    private final Shader[] sides=new Shader[4];
    private final boolean motion;
    private Shader spectrum;
    private float reach,level,target,angle;
    private long last;
    VoiceLight(Context context,boolean animate){
        super(context);
        motion=animate;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void signal(float volume){
        target=Float.isFinite(volume)?Math.max(0,Math.min(1,volume)):0;
    }
    private Shader mask(float x,float y,float u,float v){
        return new ComposeShader(spectrum,new LinearGradient(x,y,u,v,MASK,STOPS,Shader.TileMode.CLAMP),PorterDuff.Mode.DST_IN);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<=0||h<=0)return;
        reach=Math.min(w,h)*.24f;
        spectrum=new SweepGradient(w*.5f,h*.5f,INK,null);
        sides[0]=mask(0,0,reach,0);sides[1]=mask(w,0,w-reach,0);
        sides[2]=mask(0,0,0,reach);sides[3]=mask(0,h,0,h-reach);
    }
    @Override protected void onDraw(Canvas c){
        if(spectrum==null)return;
        boolean live=motion && (android.os.Build.VERSION.SDK_INT<26 || ValueAnimator.areAnimatorsEnabled()) && isShown() && getWindowVisibility()==VISIBLE;
        int w=getWidth(),h=getHeight();
        long now=android.os.SystemClock.uptimeMillis();
        float dt=last==0?0:Math.min(.05f,(now-last)/1000f);last=now;
        if(live){
            level+=(target-level)*(float)(1-Math.exp(-dt*(target>level?24:7)));
            angle=(angle+dt*(42+level*38))%360;
        }
        // Give each edge a quarter of the colour wheel on tall and wide screens.
        spin.setScale((float)w/h,1,w*.5f,h*.5f);
        spin.preRotate(angle,w*.5f,h*.5f);
        spectrum.setLocalMatrix(spin);
        paint.setAlpha(183+(int)(level*72));
        paint.setShader(sides[0]);c.drawRect(0,0,reach,h,paint);
        paint.setShader(sides[1]);c.drawRect(w-reach,0,w,h,paint);
        paint.setShader(sides[2]);c.drawRect(0,0,w,reach,paint);
        paint.setShader(sides[3]);c.drawRect(0,h-reach,w,h,paint);
        if(live)postInvalidateOnAnimation();
    }
}
