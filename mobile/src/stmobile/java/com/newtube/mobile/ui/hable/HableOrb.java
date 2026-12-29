package com.newtube.mobile.ui.hable;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;

/** One display clock and one audio envelope for every Hable appearance. */
public final class HableOrb extends FrameLayout {
    public static final int HALO=0, COSMOS=1, LIQUID=2, UNIVERSE=3;
    enum State { STILL, LISTENING, THINKING, SPEAKING, DONE, ERROR }

    // Shaders use lens coordinates and stay immutable. Rotate the canvas to move
    // the light instead of rebuilding native shader matrices on every frame.
    static final class Tone {
        final int cool, hot, light, dark, shadow;
        final Shader fringe, body, ribbons, cursor;
        Tone(int cool,int hot,int light,int dark,int shadow,int[] bands) {
            this.cool=cool;this.hot=hot;this.light=light;this.dark=dark;this.shadow=shadow;
            fringe=new RadialGradient(0,0,1,
                    new int[]{0,0,alpha(cool,78),alpha(dark,0)},
                    new float[]{0,.54f,.8f,1},Shader.TileMode.CLAMP);
            body=new RadialGradient(-.16f,-.29f,1.15f,
                    new int[]{shadow,0xfc090d1c,dark,shadow},
                    new float[]{0,.45f,.82f,1},Shader.TileMode.CLAMP);
            ribbons=new SweepGradient(0,0,bands,null);
            cursor=new RadialGradient(0,0,1,
                    new int[]{0xffffffff,light,alpha(cool,110),alpha(cool,0)},
                    new float[]{0,.19f,.42f,1},Shader.TileMode.CLAMP);
        }
        static int alpha(int color,int value){return (color & 0x00ffffff) | (value<<24);}
    }

    private static final Tone[] TONES={
        new Tone(0xff46ceff,0xffff86bc,0xffbcfeff,0xff403090,0xff0b1236,
                new int[]{0xffff85c1,0xffffd39a,0xffff8ff7,0xff9073ff,0xff39cfff,0xffa7fff8,0xff6b85ff,0xfffa7ef9,0xffff85c1}),
        new Tone(0xffff8e58,0xffff425c,0xffffe3ad,0xff862547,0xff2e0b17,
                new int[]{0xffff945f,0xffffe4b3,0xfffb618a,0xffff9370,0xffffd4a1,0xfff26e90,0xfffe4765,0xffffbc5f,0xffff945f}),
        new Tone(0xffdae1f6,0xffabb5cd,0xffffffff,0xff50586e,0xff181b25,
                new int[]{0xffffffff,0xff8e94ac,0xfff5f6ff,0xffc2c6d0,0xffffffff,0xffe6eaff,0xff727c8c,0xffe8edf2,0xffffffff})
    };
    private static final Shader GLINT=new RadialGradient(-.29f,-.63f,.59f,
            new int[]{0x60ffffff,0x18ebf6ff,0x00ffffff},null,Shader.TileMode.CLAMP);
    private static final Shader FRESNEL=new RadialGradient(0,0,.82f,
            new int[]{0x00ffffff,0x00ffffff,0x12ffffff,0x60f8fbff,0x00ffffff},
            new float[]{0,.75f,.9f,.977f,1},Shader.TileMode.CLAMP);
    static final Shader RIM=new LinearGradient(-.55f,-.64f,.46f,.68f,
            new int[]{0xfcffffff,0x33edffff,0x12ffffff,0x80dcefff,0xc8ffffff},
            new float[]{0,.32f,.56f,.89f,1},Shader.TileMode.CLAMP);

    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Path thread=new Path();
    private final Runnable tick=this::invalidate;
    private HableCosmos cosmos;
    private HableLiquid liquid;
    private UniverseMotion universe;
    private UniverseSurface surface;
    private UniverseCanvas canvas;
    private boolean dragged;
    private float downX,downY,lastX,lastY,pinch;
    private int slop;
    private double phase=.26;
    private float level, target;
    private long lastFrame, started;
    private boolean motion=true, frames, armed, timerScheduled, overlay;
    private int design;
    private Tone tone=TONES[0];
    private State mode=State.STILL;

    public HableOrb(Context c) {
        super(c);
        setWillNotDraw(false);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    static float refresh(Context context){
        android.os.PowerManager power=context.getSystemService(android.os.PowerManager.class);
        if(power==null || power.isPowerSaveMode() || !ValueAnimator.areAnimatorsEnabled())return 0;
        return Math.min(120,com.newtube.mobile.ui.common.HighRefresh.topRate(context));
    }
    static float rms(float db){
        if(!Float.isFinite(db))return 0;
        return Math.max(0,Math.min(1,(db+3)/14));
    }

    public static int widthFor(int height,int design) {
        return Math.max(0,design==LIQUID ? Math.round(height*2.8f) : height);
    }

    void style(int palette,boolean animate){style(palette,animate,design);}
    void style(int palette,boolean animate,int form) {
        tone=TONES[Math.max(0,Math.min(2,palette))];
        design=form>=HALO && form<=UNIVERSE ? form : HALO;
        if(design==UNIVERSE){
            if(universe==null){
                universe=new UniverseMotion();
                canvas=new UniverseCanvas();
                slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
                updateRole();
            }
            attachSurface();
        } else if(surface!=null){
            removeView(surface);
            surface=null;
        }
        if(design==COSMOS && cosmos==null) cosmos=new HableCosmos();
        if(design==LIQUID && liquid==null) liquid=new HableLiquid();
        if(cosmos!=null) cosmos.style(tone);
        if(liquid!=null) liquid.style(tone);
        motion=animate;
        cancelTimer();
        invalidate();
    }

    private void attachSurface(){
        if(design==UNIVERSE && surface==null && isAttachedToWindow() && isHardwareAccelerated()){
            surface=new UniverseSurface(this);
            addView(surface,new LayoutParams(-1,-1));
        }
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        attachSurface();
    }
    void universe(Profile profile){
        if(universe!=null){universe.configure(profile);invalidate();}
    }
    void previewScene(int scene){
        if(universe!=null){universe.preview(scene);invalidate();}
    }
    private void updateRole(){
        if(universe!=null)universe.role(mode==State.LISTENING ? 0 :
            mode==State.THINKING || mode==State.SPEAKING ? 1 : 2,SystemClock.elapsedRealtime());
    }

    @Override public boolean onTouchEvent(MotionEvent event){
        if(design!=UNIVERSE || !isEnabled() || !isClickable())return super.onTouchEvent(event);
        int action=event.getActionMasked();
        float x=event.getX(),y=event.getY();
        if(action==MotionEvent.ACTION_DOWN){
            downX=lastX=x;downY=lastY=y;pinch=0;dragged=false;
            if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
        }
        if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_MOVE){
            universe.touch(x/Math.max(1,getWidth()),y/Math.max(1,getHeight()),SystemClock.elapsedRealtime());
            invalidate();
        }
        if(action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_POINTER_DOWN){
            if(!dragged && (event.getPointerCount()>1 || Math.hypot(x-downX,y-downY)>slop)){
                dragged=true;
                cancelLongPress();
                setPressed(false);
            }
            if(event.getPointerCount()>=2){
                float distance=(float)Math.hypot(event.getX(1)-x,event.getY(1)-y);
                if(pinch>0)universe.pinch(distance/pinch);
                pinch=distance;
            } else if(dragged)universe.drag(x-lastX,y-lastY,Math.max(1,getWidth()));
            lastX=x;lastY=y;
        }
        if(action==MotionEvent.ACTION_POINTER_UP){
            int remaining=event.getActionIndex()==0?1:0;
            lastX=event.getX(remaining);lastY=event.getY(remaining);pinch=0;
        }
        if(action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_UP){
            universe.release();invalidate();
            if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
        }
        return dragged || super.onTouchEvent(event);
    }

    void state(State state) {
        if(mode==state)return;
        if(state==State.LISTENING) started=SystemClock.elapsedRealtime();
        mode=state;target=0;lastFrame=0;updateRole();
        cancelTimer();
        invalidate();
    }

    // A non-focusable overlay intentionally leaves the launcher in control.
    // Keep the usual activity focus requirement on all regular app windows.
    void setOverlay(boolean on){
        if(overlay==on)return;
        overlay=on;
        lastFrame=0;
        cancelTimer();
        invalidate();
    }

    void armed(boolean on){if(armed!=on){armed=on;invalidate();}}
    void signal(float value){target=Float.isFinite(value)?Math.max(0,Math.min(value,1)):0;}
    @Override public void onVisibilityAggregated(boolean visible){
        super.onVisibilityAggregated(visible);frames=visible;lastFrame=0;
        if(visible)invalidate(); else cancelTimer();
    }
    @Override protected void onDetachedFromWindow(){
        frames=false;lastFrame=0;cancelTimer();
        super.onDetachedFromWindow();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);lastFrame=0;
        if(focus || overlay)invalidate(); else cancelTimer();
    }
    private void cancelTimer(){
        if(timerScheduled){removeCallbacks(tick);timerScheduled=false;}
    }

    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        boolean active=mode==State.LISTENING || mode==State.THINKING || mode==State.SPEAKING;
        boolean visible=frames && isAttachedToWindow() && getWindowVisibility()==VISIBLE && (overlay || hasWindowFocus());
        boolean live=visible && (active || design==UNIVERSE) && motion && (android.os.Build.VERSION.SDK_INT<26 || ValueAnimator.areAnimatorsEnabled());
        long time=getDrawingTime();
        float dt=lastFrame==0?.016f:Math.max(0,Math.min(.05f,(time-lastFrame)*.001f));
        lastFrame=time;
        if(live) {
            level+=(target-level)*(1-(float)Math.exp(-dt/(target>level?.045:.235)));
            phase+=dt*((mode==State.THINKING?2.20:.65)+1.6*level);
        } else level=0;
        float radius=Math.min(getWidth()/(design==LIQUID ? 2.8f : 1),getHeight())*.5f;
        if(radius<=0)return;

        if(design==UNIVERSE){
            long now=SystemClock.elapsedRealtime();
            universe.step(now,dt,live);
            if(surface==null || !surface.frame(universe,level)){
                int saved=c.save();
                c.translate(getWidth()*.5f,getHeight()*.5f);
                c.scale(radius,radius);
                canvas.draw(c,paint,universe,level);
                c.restoreToCount(saved);
            }
            cancelTimer();
            if(live)postInvalidateOnAnimation();
            else if(visible && universe.nextChange(now)>0)
                timerScheduled=postDelayed(tick,universe.nextChange(now));
            return;
        }

        long elapsed=mode==State.LISTENING ? Math.max(0,SystemClock.elapsedRealtime()-started) : 0;
        boolean response=mode==State.DONE || mode==State.ERROR;
        int count=c.save();
        c.translate(getWidth()*.5f,getHeight()*.5f);
        c.scale(radius,radius);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.FILL);
        if(design==LIQUID){
            liquid.draw(c,paint,thread,mode,phase,level,elapsed);
        } else {
            paint.setShader(tone.fringe);
            c.drawCircle(0,0,1,paint);
            paint.setShader(tone.body);
            c.drawCircle(0,0,.815f,paint);
            if(design==COSMOS)cosmos.draw(c,paint,phase,level);
            else halo(c,response);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setShader(FRESNEL);
            c.drawCircle(0,0,.82f,paint);
            paint.setShader(GLINT);
            c.drawCircle(0,0,.81f,paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(RIM);
            paint.setStrokeWidth(.018f);
            c.drawCircle(0,0,.811f,paint);
            paint.setStrokeWidth(.031f);
            c.drawArc(-.765f,-.765f,.765f,.765f,219,23,false,paint);
        }
        paint.setShader(null);
        if(response)result(c);
        if(active){
            // A travelling light stays inside the lens, never on top of captions.
            double q=phase*1.64+(mode==State.LISTENING ? 0 : mode==State.SPEAKING ? 2.1 : 4.2);
            float r=design==LIQUID ? .466f : .804f;
            float x=(design==LIQUID ? 1.87f : 0)+r*(float)Math.cos(q);
            float y=r*(float)Math.sin(q);
            int mark=c.save();
            c.translate(x,y);
            float size=.157f+.034f*level;
            c.scale(size,size);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(tone.cursor);
            paint.setColor(Color.WHITE);
            c.drawCircle(0,0,1,paint);
            paint.setShader(null);
            c.drawCircle(0,0,.258f,paint);
            c.restoreToCount(mark);
        }
        if(armed){
            float x=design==LIQUID ? 2.29f : .56f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff0c1425);c.drawCircle(x,-.59f,.185f,paint);
            paint.setColor(0xff4cdb90);c.drawCircle(x,-.59f,.114f,paint);
        }
        c.restoreToCount(count);
        if(live){
            cancelTimer();
            postInvalidateOnAnimation();
        } else if(visible && design==LIQUID && mode==State.LISTENING){
            // Reduced motion keeps a real clock, without a continuous animation.
            cancelTimer();
            timerScheduled=postDelayed(tick,1000-elapsed%1000);
        }
    }

    // Draw the activity cursor above both the GL layer and the software lens.
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        if(design!=UNIVERSE)return;
        float radius=Math.min(getWidth(),getHeight())*.5f;
        int saved=c.save();
        c.translate(getWidth()*.5f,getHeight()*.5f);c.scale(radius,radius);
        paint.setShader(null);
        if(mode==State.ERROR)result(c);
        else if(mode==State.THINKING || mode==State.LISTENING || mode==State.SPEAKING){
            double angle=phase*1.64;
            c.translate(.875f*(float)Math.cos(angle),.875f*(float)Math.sin(angle));
            float size=.115f+.04f*level;
            c.scale(size,size);
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
            paint.setShader(tone.cursor);c.drawCircle(0,0,1,paint);
            paint.setShader(null);c.drawCircle(0,0,.26f,paint);
        }
        c.restoreToCount(saved);
    }

    private void halo(Canvas c,boolean response){
        int save=c.save();
        c.rotate((float)(phase*34)-36);
        double pulse=mode==State.THINKING?.088:.033+.068*level;
        for(int band=0;band<4;band++){
            thread.rewind();
            double offset=phase+band*1.19;
            double angle=.62*Math.sin(phase*.84)+band*.73;
            double ca=Math.cos(angle),sa=Math.sin(angle);
            double tilt=response?.84:.68+.185*Math.sin(offset*.67)-pulse;
            float lastX=0,lastY=0;
            // Quadratic joins close at midpoints so no seam appears during rotation.
            for(int i=0;i<=29;i++){
                double t=i*(Math.PI*2/28);
                double r=.616+.042*Math.sin(t*3+offset)+pulse*Math.sin(2*t-phase+band);
                double x=r*Math.cos(t),y=r*Math.sin(t)*tilt+.073*Math.cos(2*t+offset);
                float u=(float)(x*ca-y*sa),v=(float)(x*sa+y*ca);
                float midX=(lastX+u)*.5f,midY=(lastY+v)*.5f;
                if(i==1)thread.moveTo(midX,midY);
                else if(i>1)thread.quadTo(lastX,lastY,midX,midY);
                lastX=u;lastY=v;
            }
            thread.close();
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(tone.ribbons);
            float intensity=(float)(.82+.18*Math.cos(offset));
            stroke(c,.269f,Math.round(24*intensity));
            stroke(c,.155f,Math.round(68*intensity));
            stroke(c,.081f,Math.round(236*intensity));
            paint.setShader(null);
            paint.setColor(Color.WHITE);
            stroke(c,.018f,Math.round(190*intensity));
        }
        c.restoreToCount(save);
    }

    private void stroke(Canvas c,float width,int alpha){
        paint.setAlpha(alpha);paint.setStrokeWidth(width);c.drawPath(thread,paint);
    }
    private void result(Canvas c){
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xea080b1c);
        c.drawCircle(0,0,.383f,paint);
        paint.setColor(mode==State.ERROR?0xffff7a75:0xff4cdb90);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.078f);
        if(mode==State.DONE){
            c.drawLine(-.23f,0,-.06f,.16f,paint);
            c.drawLine(-.06f,.16f,.23f,-.18f,paint);
        } else {
            c.drawLine(0,-.2f,0,.03f,paint);
            c.drawPoint(0,.19f,paint);
        }
    }
}
