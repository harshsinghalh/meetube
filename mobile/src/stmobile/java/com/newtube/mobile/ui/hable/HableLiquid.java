package com.newtube.mobile.ui.hable;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

import com.newtube.mobile.ui.hable.HableOrb.State;

/** A single voice capsule. The right-hand lens shows intensity, not a second action. */
final class HableLiquid {
    private static final Shader SHELL=new LinearGradient(0,-.84f,0,.84f,
            new int[]{0xe5263347,0xc21a253d,0xb7091021,0xb8192031,0x99465c79},
            new float[]{0,.18f,.46f,.84f,1},Shader.TileMode.CLAMP);
    private static final Shader WELL=new RadialGradient(1.66f,-.18f,.83f,
            new int[]{0xeb0b1025,0xad18203a,0xaeb6d1f5},null,Shader.TileMode.CLAMP);
    private static final Shader LIP=new LinearGradient(0,-.838f,0,.84f,
            new int[]{0xcdffffff,0x1dffffff,0x0cffffff,0x1effffff,0x86ffffff},
            new float[]{0,.09f,.42f,.82f,1},Shader.TileMode.CLAMP);

    private final Paint digits=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final char[] display={'0','0',':','0','0'};
    private final float baseline;
    private HableOrb.Tone tone;
    private Shader warm,cold;

    HableLiquid(){
        digits.setColor(Color.WHITE);
        digits.setTextAlign(Paint.Align.CENTER);
        digits.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        digits.setTextSize(64);
        baseline=-(digits.ascent()+digits.descent())*.5f;
    }

    void style(HableOrb.Tone next){
        if(next==tone)return;
        tone=next;
        warm=new RadialGradient(-.84f,.91f,1.68f,
                new int[]{tone.hot,tone.hot,HableOrb.Tone.alpha(tone.dark,110),HableOrb.Tone.alpha(tone.dark,0)},
                new float[]{0,.138f,.58f,1},Shader.TileMode.CLAMP);
        cold=new RadialGradient(.91f,1.04f,1.54f,
                new int[]{tone.light,tone.cool,HableOrb.Tone.alpha(tone.dark,0)},
                new float[]{0,.25f,1},Shader.TileMode.CLAMP);
    }

    void draw(Canvas c,Paint p,Path shape,State mode,double phase,float level,long elapsed){
        boolean busy=mode==State.THINKING || mode==State.SPEAKING || mode==State.LISTENING;
        float amplitude=busy ? .048f+.106f*level : .018f;
        float center=(float)Math.sin(phase*1.42)*.77f;
        float lift=(float)Math.sin(phase*2.82)*amplitude;
        float ripple=(float)Math.sin(phase*1.83+.6)*amplitude*.73f;
        shape.rewind();
        shape.moveTo(-1.9f,-.806f);
        shape.cubicTo(-1.24f,-.806f,center-.57f,-.81f-lift,center,-.81f-lift);
        shape.cubicTo(center+.57f,-.81f-lift,1.3f,-.806f,1.9f,-.806f);
        shape.arcTo(1.094f,-.806f,2.706f,.806f,-90,180,false);
        shape.cubicTo(1.24f,.806f,.58f-center,.81f+ripple,-center,.81f+ripple);
        shape.cubicTo(-.58f-center,.81f+ripple,-1.3f,.806f,-1.9f,.806f);
        shape.arcTo(-2.706f,-.806f,-1.094f,.806f,90,180,false);
        shape.close();

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);p.setShader(SHELL);c.drawPath(shape,p);
        float energy=busy ? .77f+.23f*level : .57f;
        p.setShader(warm);p.setAlpha(Math.round(energy*(223+32*center)));c.drawPath(shape,p);
        p.setShader(cold);p.setAlpha(Math.round(energy*(223-32*center)));c.drawPath(shape,p);
        p.setShader(LIP);p.setAlpha(106);c.drawPath(shape,p);
        p.setStyle(Paint.Style.STROKE);p.setShader(tone.ribbons);
        p.setAlpha(126);p.setStrokeWidth(.048f);c.drawPath(shape,p);
        p.setShader(HableOrb.RIM);p.setAlpha(246);p.setStrokeWidth(.023f);c.drawPath(shape,p);

        p.setStyle(Paint.Style.FILL);p.setShader(WELL);c.drawCircle(1.87f,0,.47f,p);
        p.setStyle(Paint.Style.STROKE);p.setShader(HableOrb.RIM);p.setStrokeWidth(.021f);
        c.drawCircle(1.87f,0,.47f,p);
        p.setShader(null);p.setColor(Color.WHITE);
        c.drawArc(-2.592f,-.69f,-1.212f,.69f,202,37,false,p);
        p.setStrokeWidth(.058f);
        c.drawRoundRect(-2.014f,-.32f,-1.786f,.074f,.114f,.114f,p);
        c.drawArc(-2.15f,-.32f,-1.65f,.18f,0,180,false,p);
        c.drawLine(-1.9f,.19f,-1.9f,.315f,p);
        c.drawLine(-2.02f,.315f,-1.78f,.315f,p);

        // Meter energy remains visible at small sizes. A static waveform is used
        // for the idle thumbnail. The surrounding travelling point is the cursor.
        p.setStrokeWidth(.057f);
        for(int i=-2;i<=2;i++){
            float x=1.87f+i*.108f;
            float h=.063f+(.103f+.127f*level)*(1-.21f*Math.abs(i));
            if(busy)h*=.77f+.23f*(float)Math.sin(phase*6+i*1.56);
            c.drawLine(x,-h,x,h,p);
        }
        if(mode==State.LISTENING){
            int seconds=(int)Math.min(5999,elapsed/1000);
            display[0]=(char)('0'+seconds/600);
            display[1]=(char)('0'+seconds/60%10);
            display[3]=(char)('0'+seconds/10%6);
            display[4]=(char)('0'+seconds%10);
            int count=c.save();
            c.scale(.0115f,.0115f);
            c.drawText(display,0,display.length,0,baseline,digits);
            c.restoreToCount(count);
        } else if(mode==State.THINKING){
            p.setStyle(Paint.Style.FILL);
            for(int i=-1;i<=1;i++){
                float wave=.5f+.5f*(float)Math.sin(phase*3-i);
                p.setAlpha(128+Math.round(127*wave));
                c.drawCircle(.37f*i,0,.078f+.046f*wave,p);
            }
        } else if(mode==State.SPEAKING || mode==State.STILL){
            p.setStrokeWidth(.075f);
            for(int i=-8;i<=8;i++){
                float wave=(float)Math.cos(i*.784+phase*4);
                float h=.035f+(.22f+.2f*level)*(.35f+.65f*wave*wave)*(1-.1f*Math.abs(i));
                c.drawLine(i*.126f,-h,i*.126f,h,p);
            }
        }
    }
}
