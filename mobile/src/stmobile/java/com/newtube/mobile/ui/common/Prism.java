package com.newtube.mobile.ui.common;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.WeakHashMap;

/** Draw only inside the glass outline. The idle state schedules no redraws. */
public final class Prism extends View {
    private static final WeakHashMap<Prism,Boolean> mounted=new WeakHashMap<>();
    private static boolean continuous;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Matrix spin=new Matrix();
    private final RectF rim=new RectF();
    private final float dp;
    private final int[] location=new int[2];
    private Shader rainbow;
    private long start=-8000, last=-8000;
    private boolean tracking,visible;
    private float phase,center=.5f;
    public Prism(Context c){
        super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        dp=c.getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
    }
    public static void attach(ViewGroup glass){
        Prism light=new Prism(glass.getContext());
        glass.getOverlay().add(light);
        glass.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->light.layout(0,0,r-l,b-t));
        light.layout(0,0,glass.getWidth(),glass.getHeight());
    }
    public static void configure(boolean always){
        if(always==continuous)return;
        continuous=always;for(Prism p:mounted.keySet())p.invalidate();
    }
    public static void pulseAll(){for(Prism p:mounted.keySet())p.pulse();}
    public static void touch(MotionEvent event){
        if(mounted.isEmpty())return;
        for(Prism p:mounted.keySet()){
            if(!p.visible)continue;
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                p.getLocationOnScreen(p.location);
                float x=event.getRawX()-p.location[0],y=event.getRawY()-p.location[1];
                p.tracking=x>=0&&x<=p.getWidth()&&y>=0&&y<=p.getHeight();
            }
            if(!p.tracking)continue;
            p.center=Math.max(0,Math.min(1,(event.getRawX()-p.location[0])/Math.max(1,p.getWidth())));
            if(event.getActionMasked()!=MotionEvent.ACTION_MOVE&&event.getActionMasked()!=MotionEvent.ACTION_DOWN)p.tracking=false;
            p.pulse();
        }
    }
    public void pulse(){
        long t=SystemClock.uptimeMillis();
        // Keep one attack while dragging. Re-starting on MOVE makes a 120 Hz swipe invisible.
        if(t-last>1420)start=t;
        phase=(center-.5f)*135;
        last=t;invalidate();
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();mounted.put(this,true);visible=true;}
    @Override protected void onDetachedFromWindow(){mounted.remove(this);visible=false;super.onDetachedFromWindow();}
    @Override public void onVisibilityAggregated(boolean b){super.onVisibilityAggregated(b);visible=b;if(b)invalidate();}
    @Override public void onWindowFocusChanged(boolean b){super.onWindowFocusChanged(b);invalidate();}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        int[] colors={0xffff4665,0xffffbe52,0xffd7ff5c,0xff41f6e2,0xff2687ff,0xffc372ff,0xffff61be,0xffff4665};
        rainbow=new SweepGradient(w*.5f,h*.5f,colors,null);paint.setShader(rainbow);
    }
    @Override protected void onDraw(Canvas c){
        if(getHeight()==0||rainbow==null||!visible||!ValueAnimator.areAnimatorsEnabled())return;
        long now=SystemClock.uptimeMillis(),elapsed=now-last;
        boolean active=elapsed<1420;
        if(!active && (!continuous||!hasWindowFocus()))return;
        float t=Math.min(1,elapsed/1420f),v=1-t;
        float opacity=Math.max(continuous?.35f:0,Math.min(1,(now-start)/96f)*Math.min(1,v*2.4f));
        float x=getWidth()*.5f,y=getHeight()*.5f;
        spin.setScale(x/y,1,x,y);
        spin.preRotate((now%9800)*360f/9800+phase+190*(1-v*v),x,y);
        rainbow.setLocalMatrix(spin);
        for(int i=3;i>=0;i--){
            float stroke=(1.45f+i*i*.97f)*dp,margin=stroke/2;
            rim.set(margin,margin,2*x-margin,2*y-margin);
            paint.setStrokeWidth(stroke);paint.setAlpha(Math.round(opacity*(i==0?226:i==1?80:i==2?42:16)));
            c.drawRoundRect(rim,y-margin,y-margin,paint);
        }
        postInvalidateOnAnimation();
    }
}
