package com.newtube.mobile.ui.vision;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.SeekBar;

import com.newtube.mobile.ui.designsystem.GlassTheme;

/** A native, keyboard-adjustable slider with a bipolar track and a zero detent.
 * Touch mapping and accessibility stay with SeekBar, drawing follows progress. */
final class GradeSlider extends SeekBar {
    private final GlassTheme theme;
    private final int low;
    private final float density;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF handle=new RectF();

    GradeSlider(Context context,GlassTheme theme,int low){
        super(context);
        this.theme=theme;
        this.low=low;
        density=context.getResources().getDisplayMetrics().density;
        setBackground(null);
        setThumb(null);
        setSplitTrack(false);
        int inset=Math.round(11*density);
        setPadding(inset,0,inset,0);
        setMax(100-low);
        setKeyProgressIncrement(1);
        pen.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onDraw(Canvas canvas){
        float d=density, length=getWidth()-getPaddingLeft()-getPaddingRight();
        if(length<=0)return;
        int save=canvas.save();
        canvas.translate(getPaddingLeft(),getHeight()/2f);
        if(getLayoutDirection()==View.LAYOUT_DIRECTION_RTL){
            canvas.translate(length,0);
            canvas.scale(-1,1);
        }
        float x=length*getProgress()/getMax(), zero=-length*low/getMax();
        int active=theme.light?0xff26315a:theme.accent;
        pen.setColor(theme.ink);pen.setAlpha(46);pen.setStrokeWidth(4*d);
        canvas.drawLine(0,0,length,0,pen);
        pen.setColor(active);
        canvas.drawLine(zero,0,x,0,pen);
        pen.setColor(theme.secondary);
        pen.setStrokeWidth(d);
        for(int i=0;i<=20;i++){
            float position=length*i/20;
            pen.setAlpha(i%5==0?186:98);
            canvas.drawLine(position,7*d,position,(i%5==0?11:9)*d,pen);
        }
        pen.setColor(theme.light?0xff111322:0xff07070a);pen.setAlpha(68);
        handle.set(x-10*d,-13*d,x+10*d,15*d);
        canvas.drawRoundRect(handle,10*d,10*d,pen);
        pen.setColor(active);
        handle.inset(d,d);handle.offset(0,-d);
        canvas.drawRoundRect(handle,9*d,9*d,pen);
        pen.setStrokeWidth(1.6f*d);
        pen.setColor(theme.light?0xffffffff:theme.accentInk);
        canvas.drawLine(x,-5*d,x,5*d,pen);
        canvas.restoreToCount(save);
    }

    @Override public boolean onTouchEvent(MotionEvent event){
        int previous=getProgress()+low;
        boolean handled=super.onTouchEvent(event);
        int next=getProgress()+low;
        if(handled && low<0 && event.getActionMasked()==MotionEvent.ACTION_MOVE &&
                ((previous<0 && next>=0)||(previous>0 && next<=0))){
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        return handled;
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);
        // Report the displayed signed value in addition to the platform's underlying range.
        if(android.os.Build.VERSION.SDK_INT>=30)info.setStateDescription(Integer.toString(low+getProgress()));
    }
}
