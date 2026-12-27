package com.newtube.mobile.ui.hable;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Original native lens. One reusable path per ribbon and one display-driven clock. */
public final class HableOrb extends View {
    enum State { STILL, LISTENING, THINKING, SPEAKING, DONE, ERROR }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix spin=new Matrix();
    private final Path thread=new Path();
    private final int[][] palettes={
        {0xffff8dc9,0xffffcf9d,0xfffb8fff,0xff9073ff,0xff39cfff,0xffa7fff8,0xff6b85ff,0xfffa7ef9,0xffff8dc9},
        {0xffff945f,0xffffe4b3,0xfffb618a,0xffff9370,0xffffd4a1,0xfff26e90,0xfffe4765,0xffffbc5f,0xffff945f},
        {0xffffffff,0xff8e94ac,0xfff5f6ff,0xffc2c6d0,0xffffffff,0xffe6eaff,0xff727c8c,0xffe8edf2,0xffffffff}
    };
    private final Shader halo=new RadialGradient(0,0,1,new int[]{0x00132978,0x1196a4ff,0x617391ff,0x006054ec},
            new float[]{0,.57f,.73f,1},Shader.TileMode.CLAMP);
    private final Shader glint=new RadialGradient(-.27f,-.52f,.54f,new int[]{0x80ffffff,0x29ebf6ff,0x00ffffff},null,Shader.TileMode.CLAMP);
    private final Shader rim=new LinearGradient(-.65f,-.58f,.45f,.62f,new int[]{0xddffffff,0x10ffffff,0x7dffebff},null,Shader.TileMode.CLAMP);
    private final Shader[] bands=new Shader[3], cores=new Shader[3];
    private double phase=.26;
    private float level, target;
    private long lastFrame;
    private boolean motion=true, frames, armed;
    private int tone;
    private State mode=State.STILL;
    public HableOrb(Context c) {
        super(c);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<3;i++){
            bands[i]=new SweepGradient(0,0,palettes[i],null);
            cores[i]=new RadialGradient(-.23f,-.19f,1.03f,new int[]{0xff13152e,0xff07091b,
                    new int[]{0xff301966,0xff5a1e38,0xff3c4354}[i],0xff101125},
                    new float[]{0,.46f,.8f,1},Shader.TileMode.CLAMP);
        }
    }
    void style(int palette,boolean animate){
        tone=Math.max(0,Math.min(2,palette)); motion=animate;
        invalidate();
    }
    void state(State state) {
        if(mode!=state){ mode=state; target=0; lastFrame=0; invalidate(); }
    }
    void armed(boolean on) {
        if(armed!=on) { armed=on; invalidate(); }
    }
    void signal(float value){ target=Float.isFinite(value)?Math.max(0,Math.min(value,1)):0; }
    @Override public void onVisibilityAggregated(boolean visible){
        super.onVisibilityAggregated(visible); frames=visible; lastFrame=0;
        if(visible) invalidate();
    }
    @Override protected void onDetachedFromWindow(){ frames=false; super.onDetachedFromWindow(); }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        boolean active=mode==State.LISTENING || mode==State.THINKING || mode==State.SPEAKING;
        boolean live=frames && active && motion && ValueAnimator.areAnimatorsEnabled() && hasWindowFocus();
        long time=getDrawingTime();
        float dt=lastFrame==0?.016f:Math.max(0,Math.min(.05f,(time-lastFrame)*.001f));
        lastFrame=time;
        if(live) {
            level+=(target-level)*(1-(float)Math.exp(-dt/(target>level?.045:.235)));
            phase+=dt*((mode==State.THINKING?2.20:.65)+1.6*level);
        } else level=0;
        int count=c.save();
        float radius=Math.min(getWidth(),getHeight())*.5f;
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(radius,radius);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(halo);
        paint.setAlpha(tone==0?160:0);
        c.drawCircle(0,0,1,paint);
        paint.setAlpha(255);
        paint.setShader(cores[tone]);
        c.drawCircle(0,0,.785f,paint);
        paint.setShader(glint);
        c.drawCircle(0,0,.772f,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(rim);
        paint.setStrokeWidth(.016f);
        c.drawCircle(0,0,.775f,paint);
        spin.setRotate((float)(phase*42)-36);
        bands[tone].setLocalMatrix(spin);
        boolean response=mode==State.DONE || mode==State.ERROR;
        int segments=active?36:28;
        double pulse=mode==State.THINKING?.088:.033+.068*level;
        for(int band=0;band<4;band++){
            thread.rewind();
            double offset=phase+band*1.19;
            double angle=.73*Math.sin(phase*.84)+band*.73;
            double ca=Math.cos(angle),sa=Math.sin(angle);
            double tilt=response?.84:.68+.185*Math.sin(offset*.67)-pulse;
            // Quadratic segments meet at the midpoints. Continue one step past
            // the seam to match both position and tangent without allocating.
            float lastX=0,lastY=0;
            for(int i=0;i<=segments+1;i++){
                double t=i*(Math.PI*2/segments);
                double r=.629+.045*Math.sin(t*3+offset)+pulse*Math.sin(2*t-phase+band);
                double x=r*Math.cos(t),y=r*Math.sin(t)*tilt+.073*Math.cos(2*t+offset);
                float u=(float)(x*ca-y*sa),v=(float)(x*sa+y*ca);
                float midX=(lastX+u)*.5f,midY=(lastY+v)*.5f;
                if(i==1) thread.moveTo(midX,midY);
                else if(i>1) thread.quadTo(lastX,lastY,midX,midY);
                lastX=u;lastY=v;
            }
            thread.close();
            paint.setShader(bands[tone]);
            float intensity=(float)(.85+.15*Math.cos(offset));
            stroke(c,.25f,Math.round(24*intensity));
            stroke(c,.138f,Math.round(74*intensity));
            stroke(c,.069f,Math.round(224*intensity));
            paint.setShader(null);
            paint.setColor(Color.WHITE);
            stroke(c,.02f,Math.round(205*intensity));
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(rim);
        paint.setAlpha(196);
        c.drawCircle(-.42f,-.56f,.029f,paint);
        paint.setShader(null);
        if(response){
            paint.setColor(0xea080b1c);
            c.drawCircle(0,0,.383f,paint);
        }
        paint.setColor(mode==State.ERROR?0xffff796d:mode==State.DONE?0xff8fffd1:Color.WHITE);
        if(response){
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(.078f);
            if(mode==State.DONE){
                c.drawLine(-.23f,0,-.06f,.16f,paint);
                c.drawLine(-.06f,.16f,.23f,-.18f,paint);
            } else {c.drawLine(0,-.2f,0,.03f,paint);c.drawPoint(0,.19f,paint);}
        }
        if(active){
            // The cursor is part of the lens and never obscures another control.
            float q=(float)(phase*1.64);
            float x=(float)Math.cos(q)*.755f,y=(float)Math.sin(q)*.755f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(tone==1?0x61ff996a:0x619ccfff);
            c.drawCircle(x,y,.149f+level*.028f,paint);
            paint.setColor(0xffffffff);
            c.drawCircle(x,y,.056f+level*.025f,paint);
        }
        if(armed) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff0c1425);
            c.drawCircle(.56f,-.59f,.205f,paint);
            paint.setColor(0xff76ffca);
            c.drawCircle(.56f,-.59f,.136f,paint);
        }
        c.restoreToCount(count);
        if(live) postInvalidateOnAnimation();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus); lastFrame=0;
        if(focus) invalidate();
    }
    private void stroke(Canvas c,float width,int alpha){
        paint.setAlpha(alpha);paint.setStrokeWidth(width); c.drawPath(thread,paint);
    }
}
