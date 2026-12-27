package com.newtube.mobile.ui.hable;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

class HableViews {
    final Context context;
    HableViews(Context context){this.context=context;}
    int dp(float n){return Math.round(context.getResources().getDisplayMetrics().density*n);}
    LinearLayout box(boolean vertical) {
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
    TextView text(String title,int size,int color){
        TextView v=new TextView(context);
        v.setText(title);v.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        v.setTextColor(color);v.setIncludeFontPadding(false);
        return v;
    }
    TextView button(String title,Runnable click){
        TextView v=text(title,14,0xfff6f5ff);
        v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));v.setMinWidth(dp(48));v.setPadding(dp(12),dp(6),dp(12),dp(6));
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44a5caff),
                glass(24,0x26ffffff,0x116476bd),null));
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
    void add(LinearLayout parent, View v, int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(margin);parent.addView(v,p);
    }
    void weight(LinearLayout parent, View v,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
        p.setMarginStart(dp(margin));parent.addView(v,p);
    }
}
