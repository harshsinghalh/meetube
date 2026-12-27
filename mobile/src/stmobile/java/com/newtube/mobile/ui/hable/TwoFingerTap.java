package com.newtube.mobile.ui.hable;

import android.view.MotionEvent;
import android.view.ViewConfiguration;

/** Two short chords, rejecting motion, a third finger, long presses and cancellation. */
final class TwoFingerTap {
    private final float slop;
    private long pressed, first=-1;
    private boolean valid, pair, lifted;
    private float x0,y0,x1,y1,lastX,lastY,midX,midY;
    TwoFingerTap(float slop){ this.slop=slop; }

    boolean accept(MotionEvent e) {
        long now=e.getEventTime();
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            pressed=now;x0=e.getX();y0=e.getY();
            valid=true;pair=false;lifted=false;
            if(now-first>ViewConfiguration.getDoubleTapTimeout())first=-1;
            return false;
        }
        if(!valid)return false;
        if(action==MotionEvent.ACTION_CANCEL || e.getPointerCount()>2 || now-pressed>240)return abort();
        if(action==MotionEvent.ACTION_POINTER_DOWN){
            if(pair || now-pressed>135 || e.getPointerCount()!=2)return abort();
            pair=true;
            x1=e.getX(e.getActionIndex());y1=e.getY(e.getActionIndex());
            midX=(x0+x1)*.5f;midY=(y0+y1)*.5f;
        }
        if(!lifted && (Math.hypot(e.getX()-x0,e.getY()-y0)>slop ||
            (pair && e.getPointerCount()==2 && Math.hypot(e.getX(1)-x1,e.getY(1)-y1)>slop)))return abort();
        if(action==MotionEvent.ACTION_POINTER_UP)lifted=true;
        if(action!=MotionEvent.ACTION_UP)return false;
        if(!pair||!lifted||Math.min(Math.hypot(e.getX()-x0,e.getY()-y0),Math.hypot(e.getX()-x1,e.getY()-y1))>slop)return abort();
        valid=false;
        if(first>=0 && pressed-first>=25 && pressed-first<=ViewConfiguration.getDoubleTapTimeout()
                && Math.hypot(midX-lastX,midY-lastY)<slop*5){
            first=-1;return true;
        }
        first=now;lastX=midX;lastY=midY;
        return false;
    }
    private boolean abort(){valid=false;first=-1;return false;}
}
