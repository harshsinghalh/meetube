package com.newtube.mobile.ott;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.newtube.mobile.ui.common.GlowProgressBar;

/** Small samples for effects that are hard to distinguish by name. */
final class OttEffectIcon extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String key;
    private final Shader spectrum = new LinearGradient(8,8,68,42,
            new int[]{0xff62c3ff,0xffbb9fff,0xffff8793,0xffffcd5b},null,Shader.TileMode.CLAMP);
    private final GlowProgressBar.Head glow = new GlowProgressBar.Head();
    private static final int RED = 0xffff4943, WHITE = 0xfffafbff;

    OttEffectIcon(Context context, String key) {
        super(context);
        this.key = key;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    private void rect(float x,float y,float w,float h,float r,int color) {
        paint.setShader(null);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        draw.drawRoundRect(x,y,x+w,y+h,r,r,paint);
    }

    private Canvas draw;
    private void stroke(int color,float width) {
        paint.setShader(null);
        paint.setColor(color);
        paint.setStrokeWidth(width);
        paint.setStyle(Paint.Style.STROKE);
    }
    @Override protected void onDraw(Canvas canvas) {
        int pass = canvas.save();
        canvas.scale(getWidth()/76f,getHeight()/52f);
        draw = canvas;
        rect(0,0,76,52,12,0xff1b1b20);
        stroke(0x31ffffff,1);
        canvas.drawRoundRect(.5f,.5f,75.5f,51.5f,12,12,paint);
        switch (key) {
            case "glass":
                rect(5,6,20,25,5,RED);
                rect(28,6,20,25,5,0xffffba0c);
                rect(51,6,20,25,5,0xff2198ff);
                rect(17,22,23,23,12,0x502e2e39);
                stroke(WHITE,1.5f);
                canvas.drawCircle(28.5f,33.5f,11.5f,paint);
                break;
            case "progress":
            case "redTrack":
            case "timeline":
                rect(9,24,58,3,2,0xff55545c);
                rect(9,24,38,3,2,RED);
                if (!key.equals("redTrack")) glow.drawLight(canvas,47,25,18,RED);
                rect(43,21,8,8,4,RED);
                rect(45,23,4,4,3,WHITE);
                if (key.equals("timeline")) {
                    stroke(WHITE,1.3f);
                    for (int i=0;i<5;i++) canvas.drawLine(45+i*2,15+i,41+i*4,9+i*2,paint);
                }
                break;
            case "search":
            case "typing":
                rect(7,16,62,20,10,0xff37363c);
                stroke(WHITE,1.4f);
                canvas.drawCircle(17,25,3.6f,paint);
                canvas.drawLine(20,28,23,31,paint);
                if (key.equals("typing")) {
                    canvas.drawLine(59,21,59,31,paint);
                    paint.setStrokeWidth(4);
                    paint.setShader(spectrum);
                    canvas.drawLine(29,26,53,26,paint);
                } else {
                    paint.setShader(spectrum);
                    canvas.drawRoundRect(4,5,72,47,10,10,paint);
                    paint.setAlpha(48);
                    paint.setStrokeWidth(5);
                    canvas.drawRoundRect(4,5,72,47,10,10,paint);
                }
                break;
            case "watched":
            case "timeIcon":
                rect(5,6,66,40,7,0xff35353d);
                rect(50,11,10,10,6,0xffffb710);
                if (key.equals("watched")) {
                    rect(10,38,56,3,2,0xff65656a);
                    rect(10,38,34,3,2,RED);
                } else {
                    rect(28,26,38,15,6,0xff17171c);
                    stroke(WHITE,1);
                    canvas.drawCircle(36,33,4,paint);
                    canvas.drawLine(36,31,36,33,paint);
                    canvas.drawLine(36,33,38,34,paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextSize(8);
                    canvas.drawText("3:21",44,36,paint);
                }
                break;
            case "haptic":
            case "sound":
                if (key.equals("haptic")) rect(30,12,16,28,3,0xff686873);
                else {
                    stroke(WHITE,2);
                    canvas.drawArc(28,16,48,36,-45,270,false,paint);
                    canvas.drawLine(46,18,46,24,paint);
                }
                stroke(RED,2);
                for (int i=0;i<=4;i+=4) {
                    canvas.drawArc(23-i,11-i,53+i,41+i,145,70,false,paint);
                    canvas.drawArc(23-i,11-i,53+i,41+i,-35,70,false,paint);
                }
                break;
        }
        draw = null;
        canvas.restoreToCount(pass);
    }
}
