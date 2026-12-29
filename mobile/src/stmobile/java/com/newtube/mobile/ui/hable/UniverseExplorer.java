package com.newtube.mobile.ui.hable;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** A larger, microphone-free inspection of the four original scenes. Switching
 * tabs here is temporary. Only the settings selectors change saved roles. */
final class UniverseExplorer {
    private static final String[] SHORT={"SPIRAL","SGR A*","COLLISION","SUPERNOVA"};

    static Dialog open(HableSettings activity,Profile p,int scene,String[] names){
        HableViews ui=new HableViews(activity);
        Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(0xff020308));
        LinearLayout root=ui.box(true);
        root.setGravity(Gravity.CENTER);
        root.setPadding(ui.dp(14),ui.dp(10),ui.dp(14),ui.dp(14));
        root.setFitsSystemWindows(true);
        LinearLayout heading=ui.box(false);
        TextView title=ui.text("COSMOS ORB",13,0xff94a3b8);
        title.setLetterSpacing(.16f);
        ui.weight(heading,title,4);
        heading.addView(ui.button("Done",dialog::dismiss));
        ui.add(root,heading,0);
        TextView active=ui.text("",13,0xff7ebaff);
        active.setTypeface(Typeface.MONOSPACE);
        active.setLetterSpacing(.1f);
        active.setGravity(Gravity.CENTER);
        active.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(root,active,6);
        FrameLayout stage=new FrameLayout(activity){
            @Override protected void onMeasure(int w,int h){
                int side=Math.min(MeasureSpec.getSize(w),MeasureSpec.getSize(h));
                super.onMeasure(MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY));
            }
        };
        HableOrb orb=new HableOrb(activity);
        orb.style(p.palette,p.motion,HableOrb.UNIVERSE);
        orb.universe(p);
        stage.addView(orb,new FrameLayout.LayoutParams(-1,-1));
        // The frame must remain square even in a wide window.
        FrameLayout area=new FrameLayout(activity);
        area.addView(stage,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        root.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        TextView hint=ui.text("DRAG  ·  PINCH  ·  TAP",11,0xff94a3b8);
        hint.setGravity(Gravity.CENTER);hint.setTypeface(Typeface.MONOSPACE);
        ui.add(root,hint,4);
        LinearLayout tabs=ui.box(false);
        int[] selected={scene};
        java.util.function.IntConsumer choose=i->{
            selected[0]=i;
            orb.previewScene(i);
            active.setText("0"+(i+1)+". "+names[i].toUpperCase(Locale.ROOT));
            orb.setContentDescription(names[i]+". Tap for next scene");
            for(int k=0;k<4;k++)tabs.getChildAt(k).setSelected(i==k);
        };
        int[][] states={{android.R.attr.state_selected},{}};
        ColorStateList ink=new ColorStateList(states,new int[]{0xff73b4ff,0xffa7b9d2});
        for(int i=0;i<4;i++){
            final int index=i;
            TextView tab=ui.text(SHORT[i],10,0xffffffff);
            tab.setTextColor(ink);tab.setTypeface(Typeface.MONOSPACE);
            tab.setMinHeight(ui.dp(54));tab.setGravity(Gravity.CENTER);
            tab.setContentDescription(names[i]);tab.setFocusable(true);
            ShapeDrawable icon=activity.glyph(i);icon.setTintList(ink);
            tab.setCompoundDrawables(null,icon,null,null);
            tab.setCompoundDrawablePadding(ui.dp(3));
            tab.setPadding(0,ui.dp(8),0,ui.dp(8));
            GradientDrawable background=ui.glass(6,0xff0b1220,0xff060913);
            background.setStroke(Math.max(1,ui.dp(1)),
                new ColorStateList(states,new int[]{0x993b82f6,0x3094a3b8}));
            tab.setBackground(background);
            tab.setOnClickListener(v->choose.accept(index));
            ui.weight(tabs,tab,i==0?0:ui.dp(6));
        }
        ui.add(root,tabs,10);
        orb.setOnClickListener(v->choose.accept((selected[0]+1)%4));
        choose.accept(scene);
        dialog.setContentView(root);
        dialog.show();
        window.setLayout(-1,-1);
        if(p.motion){
            WindowManager.LayoutParams lp=window.getAttributes();
            lp.preferredRefreshRate=HableOrb.refresh(activity);
            window.setAttributes(lp);
        }
        return dialog;
    }
}
