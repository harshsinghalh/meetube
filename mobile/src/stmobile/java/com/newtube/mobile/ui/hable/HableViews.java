package com.newtube.mobile.ui.hable;

import com.newtube.mobile.ui.common.LensSurface;
import android.content.Context;
import com.newtube.mobile.ui.common.Glass;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;
import com.newtube.mobile.ui.common.GlassView;
import com.newtube.mobile.ui.common.GlassSource;
import android.os.Build;

/** Shared glass settings controls. Screens can provide their own appearance
 * without loading assistant preferences or enrolling a voice. */
public class HableViews {
    final Context context;
    public final GlassTheme theme;
    private GlassTheme motion;
    public final Typeface body;
    public final Typeface strong;
    private final boolean scoped;
    HableViews(Context context){this(context,null);}
    HableViews(Context context,Profile p){
        this(context,p==null ? new GlassTheme(0,Glass.isSolid(),true,1) :
            new GlassTheme(p.surface,p.reduceTransparency || Glass.isSolid(),p.motion,p.motionProfile),
            p==null || p.systemFont,p!=null);
    }
    public HableViews(Context context,GlassTheme theme,boolean systemFont){
        this(context,theme,systemFont,true);
    }
    private HableViews(Context context,GlassTheme theme,boolean systemFont,boolean scoped){
        this.context=context;
        this.scoped=scoped;
        this.theme=theme;
        motion=theme;
        Typeface face=Typeface.create("sans-serif-medium",Typeface.NORMAL);
        if(!systemFont && android.os.Build.VERSION.SDK_INT>=26){
            try{face=context.getResources().getFont(R.font.app_plus_jakarta_sans_medium);}
            catch(android.content.res.Resources.NotFoundException unavailable){ /* System fallback. */ }
        }
        body=face;
        strong=Typeface.create(face,Typeface.BOLD);
    }
    void motion(int profile){
        motion=new GlassTheme(theme.light?GlassTheme.SKY:theme.amoled?GlassTheme.AMOLED:GlassTheme.MIDNIGHT,
                theme.solid,theme.animate,profile);
    }
    public Drawable pane(float radius,boolean hero){
        return theme.pane(dp(radius),context.getResources().getDisplayMetrics().density,hero);
    }
    int dp(float n){return Math.round(context.getResources().getDisplayMetrics().density*n);}
    public LinearLayout box(boolean vertical) {
        LinearLayout l=new LinearLayout(context);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    GradientDrawable glass(int radius,int... colors){
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
        bg.setCornerRadius(dp(radius));bg.setStroke(Math.max(1,dp(.8f)),0x42e6efff);
        return bg;
    }
    public TextView text(String title,int size,int color){
        TextView v=new TextView(context);
        v.setText(title);v.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        v.setTextColor(color);v.setIncludeFontPadding(false);
        if(scoped)v.setTypeface(body);
        return v;
    }
    public TextView button(String title,Runnable click){
        TextView v=text(title,14,0xfff6f5ff);
        v.setTypeface(body);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));v.setMinWidth(dp(48));v.setPadding(dp(12),dp(6),dp(12),dp(6));
        if(scoped){
            v.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_selected},{}},
                    new int[]{theme.accentInk,theme.ink}));
            GradientDrawable selected=new GradientDrawable();
            selected.setColor(theme.accent);selected.setCornerRadius(dp(24));
            StateListDrawable surface=new StateListDrawable();
            surface.addState(new int[]{android.R.attr.state_selected},selected);
            surface.addState(new int[]{},pane(24,false));
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(theme.light?0x20111322:0x28ffffff),surface,null));
        } else LensSurface.control(v,24,false);
        v.setOnClickListener(x->click.run());
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(Button.class.getName());
            }
        });
        return v;
    }
    public void add(LinearLayout parent, View v, int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(margin);parent.addView(v,p);
    }
    public void weight(LinearLayout parent, View v,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
        p.setMarginStart(dp(margin));parent.addView(v,p);
    }

    public GlassView floatingBar(GlassSource source){
        GlassView bar=new GlassView(context);
        bar.setShape(dp(31),!theme.solid);
        bar.setDownscale(3);
        bar.setBlur(8);
        bar.setClickable(true);
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(theme.solid || Build.VERSION.SDK_INT<31){
            bar.setGlassShown(false);
            bar.setBackground(pane(31,false));
            source.setSampling(false);
        }else{
            bar.setTint(theme.light?0xbaf5f7fb:theme.amoled?0xcf0a0a0a:0xc012132b);
            source.setSampling(true);
            bar.setSource(source);
        }
        return bar;
    }

    private Drawable track(int color,boolean thumb){
        // Preserve Switch's real track bounds. InsetDrawable reports optical
        // insets which cause the platform to shorten the track at both ends.
        GradientDrawable pill=thumb?new GradientDrawable(){
            @Override public void draw(Canvas canvas){
                Rect r=getBounds();
                int save=canvas.save();
                canvas.scale(.8f,.8f,r.exactCenterX(),r.exactCenterY());
                super.draw(canvas);
                canvas.restoreToCount(save);
            }
        }:new GradientDrawable();
        pill.setSize(dp(thumb?26:52),dp(26));
        pill.setColor(color);
        pill.setCornerRadius(dp(15));
        if(!thumb)pill.setStroke(Math.max(1,dp(1)),theme.rim);
        return pill;
    }
    private StateListDrawable states(int on,int off,boolean thumb){
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_checked},track(on,thumb));
        states.addState(new int[]{},track(off,thumb));
        return states;
    }
    public Switch switchControl(String label, boolean checked,Consumer<Boolean> change){
        Switch sw=new Switch(context);
        sw.setText(label);sw.setTextColor(theme.ink);sw.setTextSize(15);sw.setMinHeight(dp(52));
        sw.setTypeface(body);
        sw.setPadding(0,dp(8),0,dp(8));
        sw.setSwitchPadding(dp(12));
        sw.setShowText(false);
        sw.setSplitTrack(false);
        sw.setSwitchMinWidth(dp(52));
        sw.setTrackTintList(null);sw.setThumbTintList(null);
        sw.setTrackDrawable(states(theme.accent,theme.light?0xff767e96:theme.amoled?0xff353537:0xff494d71,false));
        sw.setThumbDrawable(states(theme.accentInk,Color.WHITE,true));
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener((v,on)->change.accept(on));
        return sw;
    }

    public Choices choices(String[] names,Runnable beforeChange,Consumer<Integer> change){
        Choices row=new Choices();
        for(int i=0;i<names.length;i++){
            final int index=i;
            TextView item=button(names[i],()->{
                if(row.getChildAt(index).isSelected())return;
                beforeChange.run();
                row.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                row.select(index);
                change.accept(index);
            });
            item.setPadding(dp(3),dp(5),dp(3),dp(5));
            item.setTextColor(theme.ink);
            item.setTextSize(13);
            GradientDrawable mask=new GradientDrawable();
            mask.setCornerRadius(dp(23));mask.setColor(Color.WHITE);
            item.setBackground(new RippleDrawable(ColorStateList.valueOf(theme.light?0x22111322:0x24ffffff),null,mask));
            row.addView(item);
        }
        return row;
    }

    /** Equal touch targets. Reflow a long segment instead of shrinking the
     * user's font or clipping a translated label in a narrow window. */
    public final class Choices extends ViewGroup {
        private final int gap=dp(3);
        private int columns, cellHeight;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF indicator=new RectF(), start=new RectF();
        private int selected=-1;
        private ValueAnimator animation;

        Choices(){
            super(context);
            setBackground(pane(26,false));
        }
        public void select(int index){
            if(index==selected)return;
            if(animation!=null)animation.cancel();
            selected=index;
            for(int i=0;i<getChildCount();i++)getChildAt(i).setSelected(i==index);
            View item=getChildAt(index);
            if(!theme.animate || indicator.isEmpty() || !item.isLaidOut() || item.getVisibility()!=VISIBLE){
                snap();
                return;
            }
            start.set(indicator);
            animation=ValueAnimator.ofFloat(0,1);
            animation.setDuration(Math.round(motion.response*680));
            animation.setInterpolator(motion.bounce);
            animation.addUpdateListener(a->{
                float t=a.getAnimatedFraction();
                float delta=Math.min(dp(6),Math.abs(item.getLeft()-start.left)*.06f)*4*t*(1-t);
                indicator.set(start.left+(item.getLeft()-start.left)*t-delta,
                        start.top+(item.getTop()-start.top)*t,
                        start.right+(item.getRight()-start.right)*t+delta,
                        start.bottom+(item.getBottom()-start.bottom)*t);
                invalidate();
            });
            animation.start();
        }
        private void snap(){
            if(animation!=null)animation.cancel();
            if(selected<0)return;
            View item=getChildAt(selected);
            indicator.set(item.getLeft(),item.getTop(),item.getRight(),item.getBottom());
            invalidate();
        }
        @Override protected void onDetachedFromWindow(){
            if(animation!=null)animation.cancel();
            super.onDetachedFromWindow();
        }
        @Override protected void dispatchDraw(Canvas canvas){
            if(selected>=0 && !indicator.isEmpty()){
                paint.setColor(theme.accent);
                float corner=Math.min(indicator.height()/2,dp(23));
                canvas.drawRoundRect(indicator,corner,corner,paint);
                // Switch ink when the middle of the label enters the lens.
                for(int i=0;i<getChildCount();i++){
                    TextView child=(TextView)getChildAt(i);
                    boolean lit=indicator.contains((child.getLeft()+child.getRight())*.5f,
                            (child.getTop()+child.getBottom())*.5f);
                    int color=lit?theme.accentInk:theme.ink;
                    if(child.getCurrentTextColor()!=color){
                        child.setTextColor(color);
                        child.setCompoundDrawableTintList(ColorStateList.valueOf(color));
                    }
                }
            }
            super.dispatchDraw(canvas);
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int visible=0,widest=0;
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);
                if(child.getVisibility()==GONE)continue;
                child.measure(0,0);
                widest=Math.max(widest,child.getMeasuredWidth());
                visible++;
            }
            int width=resolveSize(visible*(widest+gap)+gap,widthSpec);
            columns=Math.max(1,visible);
            while(columns>1 && columns*(widest+gap)+gap>width)columns/=2;
            int cellWidth=Math.max(0,(width-gap)/columns-gap);
            cellHeight=0;
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);
                if(child.getVisibility()==GONE)continue;
                child.measure(MeasureSpec.makeMeasureSpec(cellWidth,MeasureSpec.EXACTLY),0);
                cellHeight=Math.max(cellHeight,child.getMeasuredHeight());
            }
            int rows=(visible+columns-1)/columns;
            setMeasuredDimension(width,resolveSize(rows*(cellHeight+gap)+gap,heightSpec));
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
            int n=0,step=(getWidth()-gap)/columns;
            int inset=(getWidth()-columns*step+gap)/2;
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);
                if(child.getVisibility()==GONE)continue;
                int x=inset+(rtl?columns-1-n%columns:n%columns)*step;
                int y=gap+n/columns*(cellHeight+gap);
                child.layout(x,y,x+child.getMeasuredWidth(),y+cellHeight);
                n++;
            }
            if(changed || animation==null || !animation.isRunning())snap();
        }
    }
}
