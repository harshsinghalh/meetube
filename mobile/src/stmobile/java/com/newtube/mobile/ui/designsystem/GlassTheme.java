package com.newtube.mobile.ui.designsystem;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.animation.PathInterpolator;

/** View counterpart of the Liquid Glass surface and motion tokens. No Activity or
 * View references are cached. All shaders are created on bounds changes. */
public final class GlassTheme {
    public static final int MIDNIGHT=0, SKY=1, AMOLED=2;
    public final int ink, secondary, accent, accentInk, surface, background, rim, popMs;
    public final boolean light, amoled, solid, animate;
    public final float response, damping;
    public final PathInterpolator bounce;

    public GlassTheme(int mode,boolean reduceTransparency,boolean motion,int profile){
        light=mode==SKY;
        amoled=mode==AMOLED;
        solid=reduceTransparency;
        ink=light?0xff111322:amoled?Color.WHITE:0xffeef1ff;
        secondary=light?0xff4a5268:amoled?0xffa1a1aa:0xffa5acd4;
        accent=amoled?Color.WHITE:0xffeef27e;
        accentInk=amoled?Color.BLACK:0xff12132b;
        surface=light?0xffe9edf4:amoled?0xff0a0a0a:0xff1c1d3e;
        background=light?0xff9ab4dc:amoled?Color.BLACK:0xff0a0b1e;
        rim=light?0xa6ffffff:amoled?0x2effffff:0x3dffffff;
        animate=motion && (Build.VERSION.SDK_INT<26 || ValueAnimator.areAnimatorsEnabled());
        float scale, offset, high;
        switch(profile){
            case 0:scale=1.15f;offset=.14f;high=1;break;
            case 2:scale=.94f;offset=-.1f;high=1.12f;break;
            case 3:scale=.88f;offset=-.18f;high=1.18f;break;
            default:scale=1;offset=0;high=1.06f;
        }
        response=.42f*scale;
        damping=.82f+offset;
        popMs=animate?Math.round(420*scale):0;
        bounce=new PathInterpolator(.22f,high,.36f,1f);
    }

    public Drawable wallpaper(){
        if(amoled)return new ColorDrawable(Color.BLACK);
        GradientDrawable sky=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            light?new int[]{background,0xffb3c5e8,0xffa8bee3}:new int[]{background,0xff14123a,0xff0b1030});
        if(solid)return sky;
        return new LayerDrawable(new Drawable[]{sky,
                bloom(.08f,.1f,light?0x99a3fcfa:0x62274cb0),bloom(.91f,.34f,light?0x8ae6c4f7:0x533c29aa),
                bloom(.12f,.86f,light?0x70e4c5ff:0x40255bbc)});
    }

    private static Drawable bloom(float x,float y,int color){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{color,color&0xffffff}){
            @Override protected void onBoundsChange(Rect r){
                setGradientRadius(Math.max(1,Math.min(r.width(),r.height())*.88f));
                super.onBoundsChange(r);
            }
        };
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientCenter(x,y);
        return g;
    }

    /** Static panes never run a backdrop pass. Live floating chrome samples the
     * underlying page through MeeTube's GlassSource instead. */
    public Drawable pane(float radius,float density,boolean hero){
        return new Drawable(){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
            final RectF area=new RectF();
            Shader border,fill;
            int opacity=255;
            @Override protected void onBoundsChange(Rect r){
                area.set(r);
                area.inset(density*.5f,density*.5f);
                if(area.isEmpty())return;
                border=new LinearGradient(0,r.top,0,r.bottom,rim,light?0x26ffffff:amoled?0x0affffff:0x0fffffff,
                        Shader.TileMode.CLAMP);
                int top=light?0xfff5f7fb:amoled?0xff121212:0xff28294e;
                int bottom=light?0xffe9edf4:amoled?0xff070707:0xff181936;
                fill=hero && !solid && !amoled
                    ?new RadialGradient(area.centerX(),area.top+area.height()*.36f,area.width()*.6f,
                        light?new int[]{0xffffffff,0xffd5dbfd,0xffcfe9f9}:new int[]{0xff3c3d7d,0xff1b2047,0xff10122a},
                        null,Shader.TileMode.CLAMP)
                    :new LinearGradient(0,r.top,0,r.bottom,solid?surface:top,solid?surface:bottom,Shader.TileMode.CLAMP);
            }
            @Override public void draw(Canvas c){
                if(area.isEmpty())return;
                paint.setAlpha(opacity);
                paint.setShader(fill);
                paint.setStyle(Paint.Style.FILL);
                c.drawRoundRect(area,radius,radius,paint);
                paint.setShader(border);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(density);
                c.drawRoundRect(area,radius,radius,paint);
            }
            @Override public void getOutline(Outline out){out.setRoundRect(getBounds(),radius);}
            @Override public void setAlpha(int a){opacity=a;invalidateSelf();}
            @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
    }
}
