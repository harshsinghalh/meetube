package com.newtube.mobile.ui.hable;

import com.newtube.mobile.ui.common.GlassSource;
import com.newtube.mobile.ui.common.GlassView;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import android.graphics.drawable.*;
import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.shapes.PathShape;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;

/** Wake enrolment always requires explicit foreground interaction. */
public final class HableSettings extends Activity {
    private static final String[] ROLES={"Listening","Working","Resting","After 30 s"};
    private static final String[] SCENES={"Galactic Spiral","Sagittarius A*","Tidal Collision","Supernova Shock"};
    private static final String GUIDE="Double-tap with two fingers. Tap the orb to type or hold it for settings.";
    private Profile p;
    private boolean speechPage;
    private SpeechPreferences speechPreferences;
    private int settingsOffset;
    private void speechPage(boolean open){
        cancel();
        if(open)settingsOffset=scroll.getScrollY();
        speechPage=open;
        render();
        scroll.post(()->scroll.scrollTo(0,speechPage?0:settingsOffset));
    }
    @Override public void onBackPressed(){
        if(speechPage)speechPage(false);
        else super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("speech",speechPage);
        out.putInt("offset",settingsOffset);
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){
        if(speechPreferences!=null)speechPreferences.close();
        super.onDestroy();
    }
    private HableViews ui;
    private LinearLayout page, section, hero;
    private FrameLayout root;
    private ScrollView scroll;
    private GlassSource source;
    private GlassView bar;
    private GlassTheme theme;
    private TextView notice,learn;
    private HableOrb orb;
    private LinearLayout universe;
    private HableViews.Choices roles,scenes;
    private Switch alternate;
    private TextView scenePrompt;
    private int role;
    private WakeRecorder recorder;
    private final float[][][] draft=new float[WakePhrase.EXAMPLES][][];
    private int count;
    private HableService.Lease lease;
    private boolean resumed;
    private int revision;
    private void unbind(){
        revision++;
        if(lease!=null){lease.close();lease=null;}
    }
    void disarm(){
        unbind();
        cancel();
        if(p!=null){p.wake=false;p.background=false;render();}
    }
    // Hold the listener while the user can train a new phrase. Releasing this
    // binding on Home lets the already-visible microphone service take over.
    private void syncListener(){
        if(!p.background){
            unbind();
            HableService.stop(this);
            return;
        }
        if(!resumed || lease!=null)return;
        int ticket=++revision;
        Profile.load(this,saved->{
            if(ticket!=revision || !resumed || !p.background || !saved.background || isFinishing())return;
            lease=HableService.hold(this);
            if(lease==null)notice.setText("Background listening is off. Check microphone and notification access.");
        });
    }
    public static void open(Activity a){a.startActivity(new Intent(a,HableSettings.class));}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){speechPage=saved.getBoolean("speech");settingsOffset=saved.getInt("offset");}
        ui=new HableViews(this);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        root=new FrameLayout(this);
        root.setBackgroundColor(ui.theme.background);
        source=new GlassSource(this);
        root.addView(source,new FrameLayout.LayoutParams(-1,-1));
        scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        // The floating glass header lives next to the recorded scroll layer.
        // It never captures itself, even when a scene animates underneath it.
        scroll.setPadding(0,ui.dp(80),0,ui.dp(16));
        page=new LinearLayout(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                // Apply the tablet gutter before measuring text. A fold or
                // rotation must never leave a frame with last frame's width.
                int side=Math.max(ui.dp(16),(MeasureSpec.getSize(widthSpec)-ui.dp(580))/2);
                if(getPaddingLeft()!=side)setPadding(side,getPaddingTop(),side,getPaddingBottom());
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        page.setPadding(ui.dp(16),ui.dp(6),ui.dp(16),ui.dp(28));
        scroll.addView(page);
        source.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect safe=new android.graphics.Rect(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            if(Build.VERSION.SDK_INT>=28 && i.getDisplayCutout()!=null){
                DisplayCutout cutout=i.getDisplayCutout();
                safe.left=Math.max(safe.left,cutout.getSafeInsetLeft());
                safe.right=Math.max(safe.right,cutout.getSafeInsetRight());
                safe.top=Math.max(safe.top,cutout.getSafeInsetTop());
                safe.bottom=Math.max(safe.bottom,cutout.getSafeInsetBottom());
            }
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return i;
        });
        setContentView(root);
        Profile.load(this,profile->{if(!isDestroyed() && !isFinishing()){p=profile;render();}});
    }
    private void header(){
        if(bar!=null)root.removeView(bar);
        bar=new GlassView(this);
        bar.setShape(ui.dp(31),!theme.solid);
        bar.setDownscale(3);
        bar.setBlur(8);
        bar.setClickable(true);
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(theme.solid || Build.VERSION.SDK_INT<31){
            bar.setGlassShown(false);
            bar.setBackground(ui.pane(31,false));
            source.setSampling(false);
        }else{
            bar.setTint(theme.light?0xbaf5f7fb:theme.amoled?0xcf0a0a0a:0xc012132b);
            source.setSampling(true);
            bar.setSource(source);
        }
        LinearLayout heading=ui.box(false);
        heading.setPaddingRelative(ui.dp(21),ui.dp(6),ui.dp(6),ui.dp(6));
        TextView name=ui.text(speechPage?"Speech":"Hable",23,theme.ink);
        name.setTypeface(ui.strong);
        name.setLetterSpacing(-.035f);
        if(Build.VERSION.SDK_INT>=28)name.setAccessibilityHeading(true);
        ui.weight(heading,name,0);
        TextView done=ui.button(speechPage?"Back":"Done",()->{if(speechPage)speechPage(false);else finish();});
        done.setPadding(ui.dp(18),ui.dp(8),ui.dp(18),ui.dp(8));
        heading.addView(done);
        bar.addView(heading,new FrameLayout.LayoutParams(-1,-2));
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        bounds.topMargin=ui.dp(10);bounds.leftMargin=bounds.rightMargin=ui.dp(16);
        root.addView(bar,bounds);
        bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(v!=bar)return;
            int pad=b-t+ui.dp(20);
            if(scroll.getPaddingTop()!=pad)scroll.setPadding(0,pad,0,scroll.getPaddingBottom());
        });
    }
    private void section(String title){
        TextView label=ui.text(title,19,theme.ink);
        label.setTypeface(ui.strong);
        label.setLetterSpacing(-.018f);
        label.setPaddingRelative(ui.dp(6),0,ui.dp(6),0);
        if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);
        ui.add(page,label,24);
        section=ui.box(true);
        section.setBackground(ui.pane(24,false));
        section.setPadding(ui.dp(15),ui.dp(6),ui.dp(15),ui.dp(16));
        ui.add(page,section,10);
    }
    private void note(String text){
        TextView label=ui.text(text,14,theme.secondary);
        label.setLineSpacing(ui.dp(3),1);
        ui.add(section,label,8);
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
        pill.setSize(ui.dp(thumb?26:52),ui.dp(26));
        pill.setColor(color);
        pill.setCornerRadius(ui.dp(15));
        if(!thumb)pill.setStroke(Math.max(1,ui.dp(1)),theme.rim);
        return pill;
    }
    private StateListDrawable states(int on,int off,boolean thumb){
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_checked},track(on,thumb));
        states.addState(new int[]{},track(off,thumb));
        return states;
    }
    private Switch switchControl(String label, boolean checked,Consumer<Boolean> change){
        Switch sw=new Switch(this);
        sw.setText(label);sw.setTextColor(theme.ink);sw.setTextSize(15);sw.setMinHeight(ui.dp(52));
        sw.setTypeface(ui.body);
        sw.setPadding(0,ui.dp(8),0,ui.dp(8));
        sw.setSwitchPadding(ui.dp(12));
        sw.setShowText(false);
        sw.setSplitTrack(false);
        sw.setSwitchMinWidth(ui.dp(52));
        sw.setTrackTintList(null);sw.setThumbTintList(null);
        sw.setTrackDrawable(states(theme.accent,theme.light?0xff767e96:theme.amoled?0xff353537:0xff494d71,false));
        sw.setThumbDrawable(states(theme.accentInk,Color.WHITE,true));
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener((v,on)->{cancel();change.accept(on);});
        return sw;
    }
    private void option(String label,boolean checked,Consumer<Boolean> change){
        // A preference with no dependent rows can keep its live switch,
        // accessibility focus, scroll offset and the preview's GL surface.
        ui.add(section,switchControl(label,checked,on->{
            change.accept(on);
            p.save(this,false);
        }),2);
    }
    private void toggle(String label,boolean checked,Consumer<Boolean> change){
        ui.add(section,switchControl(label,checked,on->{
            boolean wasArmed=p.wake;
            change.accept(on);
            if(!p.wake)p.background=false;
            p.save(this,p.wake && !wasArmed);
            render();
        }),2);
    }
    private boolean permitted(){
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private HableViews.Choices choices(String[] names,Consumer<Integer> change){
        HableViews.Choices row=ui.new Choices();
        for(int i=0;i<names.length;i++){
            final int index=i;
            TextView item=ui.button(names[i],()->{
                if(row.getChildAt(index).isSelected())return;
                cancel();
                row.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                row.select(index);
                change.accept(index);
            });
            item.setPadding(ui.dp(3),ui.dp(5),ui.dp(3),ui.dp(5));
            item.setTextColor(theme.ink);
            item.setTextSize(13);
            GradientDrawable mask=new GradientDrawable();
            mask.setCornerRadius(ui.dp(23));mask.setColor(Color.WHITE);
            item.setBackground(new RippleDrawable(ColorStateList.valueOf(theme.light?0x22111322:0x24ffffff),null,mask));
            row.addView(item);
        }
        return row;
    }
    private void choice(String title,String[] names,int current,Consumer<Integer> change){
        ui.add(section,ui.text(title,14,theme.ink),16);
        HableViews.Choices row=choices(names,index->{
            change.accept(index);
            p.save(this,false);
            orb.style(p.palette,p.motion,p.design);
            int side=ui.dp(58+10*p.size);
            int width=HableOrb.widthFor(side,p.design);
            if(orb.getLayoutParams().width!=width || orb.getLayoutParams().height!=side){
                orb.getLayoutParams().height=side;
                orb.getLayoutParams().width=width;
                orb.requestLayout();
            }
            preview();
        });
        row.select(current);
        ui.add(section,row,8);
    }

    // The four line icons are the tab glyphs from the supplied Cosmos design.
    ShapeDrawable glyph(int index){
        Path path=new Path();
        Path.Direction cw=Path.Direction.CW;
        switch(index){
            case 0:
                path.addCircle(12,12,2.2f,cw);
                path.moveTo(12,9.8f);path.cubicTo(12,6.5f,15,4.5f,18,5.5f);
                path.moveTo(12,14.2f);path.cubicTo(12,17.5f,9,19.5f,6,18.5f);
                path.moveTo(14.2f,12);path.cubicTo(17.5f,12,19.5f,15,18.5f,18);
                path.moveTo(9.8f,12);path.cubicTo(6.5f,12,4.5f,9,5.5f,6);
                break;
            case 1:
                path.addOval(2,8.5f,22,15.5f,cw);
                Matrix tilt=new Matrix();tilt.setRotate(-18,12,12);path.transform(tilt);
                path.addCircle(12,12,4,cw);
                break;
            case 2:
                path.addCircle(8,10,3,cw);path.addCircle(16,14,3,cw);
                path.moveTo(10.5f,11.5f);path.cubicTo(11,12,12,12,13.5f,12.5f);
                path.moveTo(5,10);path.cubicTo(4,14,7,17,11,17);
                path.moveTo(19,14);path.cubicTo(20,10,17,7,13,7);
                break;
            default:
                path.addCircle(12,12,2.5f,cw);path.addCircle(12,12,7.5f,cw);
                path.moveTo(12,2);path.lineTo(12,5);path.moveTo(12,19);path.lineTo(12,22);
                path.moveTo(2,12);path.lineTo(5,12);path.moveTo(19,12);path.lineTo(22,12);
        }
        ShapeDrawable glyph=new ShapeDrawable(new PathShape(path,24,24));
        glyph.setBounds(0,0,ui.dp(24),ui.dp(24));
        glyph.getPaint().setStyle(Paint.Style.STROKE);
        glyph.getPaint().setStrokeWidth(1.75f);
        glyph.getPaint().setStrokeCap(Paint.Cap.ROUND);
        glyph.setTintList(new ColorStateList(new int[][]{{android.R.attr.state_selected},{}},
            new int[]{theme.accentInk,theme.ink}));
        return glyph;
    }
    private void universeControls(){
        universe=ui.box(true);
        scenePrompt=ui.text("",14,theme.ink);
        ui.add(universe,scenePrompt,0);
        roles=choices(ROLES,index->{role=index;preview();});
        ui.add(universe,roles,7);
        scenes=choices(SCENES,index->{p.scene(role,index);saveScenes();});
        for(int i=0;i<SCENES.length;i++){
            TextView tile=(TextView)scenes.getChildAt(i);
            tile.setPadding(ui.dp(5),ui.dp(9),ui.dp(5),ui.dp(9));
            tile.setCompoundDrawables(null,glyph(i),null,null);
            tile.setCompoundDrawablePadding(ui.dp(5));
        }
        ui.add(universe,scenes,10);
        ui.add(universe,switchControl("Pin one scene",p.pinned(),on->{p.pin(on,role);saveScenes();}),6);
        alternate=switchControl("Alternate resting scenes every 30 s",p.alternate,on->{p.alternate=on;saveScenes();});
        ui.add(universe,alternate,0);
        ui.add(universe,switchControl("Keep orb after commands",p.keepOrb,on->{p.keepOrb=on;p.save(this,false);}),0);
        TextView hint=ui.text("Tap the resting orb to ask again. Hold to dismiss. Video stays clear.",13,theme.light?theme.ink:theme.secondary);
        hint.setLineSpacing(ui.dp(3),1);
        ui.add(universe,hint,3);
        ui.add(page,universe,15);
        preview();
    }
    private void saveScenes(){
        p.save(this,false);
        preview();
    }
    private void preview(){
        if(p.design!=HableOrb.UNIVERSE){
            universe.setVisibility(View.GONE);
            orb.previewScene(-1);
            orb.setOnClickListener(null);orb.setClickable(false);orb.setContentDescription(null);
            hero.setOnClickListener(null);hero.setClickable(false);
            notice.setText(GUIDE);
            return;
        }
        universe.setVisibility(View.VISIBLE);
        if(!p.cycle() && !p.pinned() && role==3)role=2;
        int scene=p.scene(role);
        scenePrompt.setText(p.pinned()?"Pinned scene":"Scene by activity");
        roles.setVisibility(p.pinned()?View.GONE:View.VISIBLE);
        alternate.setVisibility(p.pinned()?View.GONE:View.VISIBLE);
        roles.getChildAt(3).setVisibility(p.cycle()?View.VISIBLE:View.GONE);
        roles.select(role);
        scenes.select(scene);
        String label=p.pinned()?"Pinned":ROLES[role];
        for(int i=0;i<ROLES.length;i++){
            roles.getChildAt(i).setContentDescription(ROLES[i]+", "+SCENES[p.scene(i)]);
            scenes.getChildAt(i).setContentDescription(SCENES[i]+", "+label);
        }
        notice.setText(label+"  ·  "+SCENES[scene]+"  ›");
        orb.setContentDescription("Explore "+SCENES[scene]);
        orb.setOnClickListener(v->{cancel();UniverseExplorer.open(this,p,p.scene(role),SCENES);});
        hero.setOnClickListener(v->orb.performClick());
        orb.universe(p);
        orb.previewScene(scene);
    }
    private void joyride(){
        boolean supported=JoyrideAccess.supported();
        TextView link=ui.button("Joyride · Skydive",()->{cancel();JoyrideAccess.open(this);});
        link.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        link.setTextSize(15);
        link.setMinHeight(ui.dp(54));
        link.setPaddingRelative(ui.dp(16),ui.dp(10),ui.dp(16),ui.dp(10));
        link.setCompoundDrawablePadding(ui.dp(12));
        Path panel=new Path();
        panel.addRoundRect(new RectF(2,4,22,18),4,4,Path.Direction.CW);
        panel.moveTo(9,21);panel.lineTo(15,21);
        panel.moveTo(7,11);panel.lineTo(9,11);panel.lineTo(11,8);panel.lineTo(13,14);panel.lineTo(15,11);panel.lineTo(17,11);
        Path arrow=new Path();
        arrow.moveTo(10,7);arrow.lineTo(15,12);arrow.lineTo(10,17);
        ShapeDrawable icon=lineIcon(panel);
        ShapeDrawable end=lineIcon(arrow);end.setAutoMirrored(true);
        link.setCompoundDrawablesRelative(icon,null,supported?end:null,null);
        if(supported){
            String title=link.getText().toString();
            android.text.SpannableString text=new android.text.SpannableString(
                    title+"\nReview screen and microphone access");
            int flags=android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
            text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,title.length(),flags);
            text.setSpan(new android.text.style.RelativeSizeSpan(.87f),title.length()+1,text.length(),flags);
            text.setSpan(new android.text.style.ForegroundColorSpan(theme.secondary),title.length()+1,text.length(),flags);
            link.setText(text);
            link.setLineSpacing(ui.dp(3),1);
        }else{
            link.setOnClickListener(null);link.setClickable(false);
            link.setFocusable(false);link.setAccessibilityDelegate(null);
            link.setBackground(null);
            link.setTextSize(14);
            link.setText(JoyrideAccess.compatible(Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS)?
                    "Joyride · Skydive is unavailable in this build.":
                    "Joyride · Skydive requires Android 13 or later on ARM.");
        }
        ui.add(page,link,12);
    }
    private ShapeDrawable lineIcon(Path path){
        ShapeDrawable shape=new ShapeDrawable(new PathShape(path,24,24));
        shape.setBounds(0,0,ui.dp(22),ui.dp(22));
        shape.getPaint().setStyle(Paint.Style.STROKE);
        shape.getPaint().setStrokeWidth(1.65f);
        shape.getPaint().setStrokeCap(Paint.Cap.ROUND);
        shape.getPaint().setStrokeJoin(Paint.Join.ROUND);
        shape.getPaint().setColor(theme.ink);
        return shape;
    }
    private void render(){
        syncListener();
        GlassTheme previous=theme;
        ui=new HableViews(this,p);
        theme=ui.theme;
        androidx.core.view.WindowInsetsControllerCompat system=
                androidx.core.view.WindowCompat.getInsetsController(getWindow(),root);
        system.setAppearanceLightStatusBars(theme.light);
        system.setAppearanceLightNavigationBars(theme.light);
        root.setBackgroundColor(theme.background);
        if(previous!=null && previous.background!=theme.background && theme.animate){
            // Commit the ink and contrast floor in the same frame. Crossfading
            // Sky through a dark surface briefly makes both text palettes unreadable.
            Drawable base=previous.light==theme.light?previous.wallpaper():new ColorDrawable(theme.background);
            TransitionDrawable canvas=new TransitionDrawable(new Drawable[]{base,theme.wallpaper()});
            source.setBackground(canvas);
            canvas.startTransition(260);
        }else source.setBackground(theme.wallpaper());
        if(speechPreferences!=null){speechPreferences.close();speechPreferences=null;}
        page.removeAllViews();
        section=page;
        header();
        if(speechPage){speechPreferences=new SpeechPreferences(this,p,ui,page);return;}
        orb=new HableOrb(this);
        orb.style(p.palette,p.motion,p.design);
        orb.state(HableOrb.State.THINKING);
        hero=ui.box(true);
        hero.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        hero.setBackground(ui.pane(26,true));
        hero.setPadding(ui.dp(12),ui.dp(12),ui.dp(12),ui.dp(16));
        int side=ui.dp(58+10*p.size);
        LinearLayout.LayoutParams lens=new LinearLayout.LayoutParams(HableOrb.widthFor(side,p.design),side);
        lens.gravity=Gravity.CENTER_HORIZONTAL;
        hero.addView(orb,lens);
        notice=ui.text(GUIDE,14,theme.ink);
        notice.setGravity(Gravity.CENTER);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(hero,notice,6);
        ui.add(page,hero,0);
        joyride();
        choice("Assistant design",new String[]{"Halo","Cosmos","Liquid","Universe"},p.design,i->p.design=i);
        universeControls();
        section("Appearance");
        HableViews.Choices mode=choices(new String[]{"Midnight","Sky","AMOLED"},i->{
            p.surface=i;
            p.save(this,false);
            render();
        });
        mode.getChildAt(0).setContentDescription("Midnight Aurora");
        mode.getChildAt(1).setContentDescription("Light Sky");
        mode.getChildAt(2).setContentDescription("Pitch Black AMOLED");
        mode.select(p.surface);
        ui.add(section,mode,8);
        toggle("Reduce transparency",p.reduceTransparency,on->p.reduceTransparency=on);
        toggle("Use system font",p.systemFont,on->p.systemFont=on);
        toggle("Animate while active",p.motion,on->p.motion=on);
        if(p.motion)choice("Motion",new String[]{"Calm","Normal","Bouncy","Jelly"},p.motionProfile,i->{
            p.motionProfile=i;
            ui.motion(i);
        });
        section("Assistant controls");
        toggle("Enable Hable",p.show,on->{p.show=on;if(!on)p.wake=false;});
        if(getPackageManager().resolveActivity(new Intent().setClassName(this,"com.euthopiar.HableCueSettings"),0)!=null)
            ui.add(section,ui.button("Captions and transcript style",()->startActivity(new Intent().setClassName(this,"com.euthopiar.HableCueSettings"))),12);
        option("Voice edge light",p.edges,on->p.edges=on);
        option("Always shimmer on navigation",p.shimmer,on->{p.shimmer=on;com.newtube.mobile.ui.common.Prism.configure(on);});
        note("When off, the edge light follows gestures and Hable.");
        choice("Glass",new String[]{"Aurora","Ember","Silver"},p.palette,i->p.palette=i);
        choice("Size",new String[]{"Small","Balanced","Large"},p.size,i->p.size=i);
        choice("Portrait height",new String[]{"Raised","Sensor","Lower"},p.vertical<.8f?0:p.vertical<.865f?1:2,i->p.vertical=new float[]{.74f,.83f,.89f}[i]);
        note("In landscape the orb stays 80% down the screen.");
        section("Speech");
        ui.add(section,ui.button("Offline speech  ·  TinyASR",()->speechPage(true)),10);
        note(p.engine==0?"Using Android speech. Download English or Hindi for on-device commands.":
                "TinyASR  ·  "+new String[]{"Android","English","हिन्दी","Hinglish"}[p.engine]);
        section("Voice");
        note("Double-tap with two fingers to open Hable. Local commands work offline. Voice is optional. Joyride uses a separate online session.");
        toggle("Voice commands",p.voice && permitted(),on->{
            if(on && !permitted()) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},451);
            p.voice=on && permitted();
            if(!p.voice) {p.wake=false;p.system=false;}
        });
        if(p.voice && permitted()){
            if(p.engine==0){
            option("Allow system speech fallback",p.system,on->p.system=on);
            note("The system service may send command audio online. Leave off for on-device recognition only.");
            choice("Speech language",new String[]{"Device","English","हिन्दी"},p.language,i->p.language=i);
            }
            option("Speak replies offline",p.spoken,on->p.spoken=on);
            section("Hey Habble");
            note("Say “Hey Habble” in one breath. Wait for the orb to listen before giving a command. Sound nearby can also trigger it.");
            if(p.samples!=null && !p.hey) note("Your saved examples use the old phrase. Record all three again for “Hey Habble”.");
            if(p.samples!=null && p.show){
                toggle(p.hey?"Listen for Hey Habble":"Listen for saved phrase",p.wake,on->p.wake=on);
                if(p.wake && Build.VERSION.SDK_INT>=26){
                    note("Background mode keeps the microphone on while the phone is unlocked and shows a Stop notification. Detection stays on this device. It uses battery.");
                    toggle("Listen outside MeeTube",p.background,on->{
                        if(on && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},452);
                            on=false;
                        }
                        p.background=on;
                    });
                    if(p.background){
                        boolean draw=android.provider.Settings.canDrawOverlays(this);
                        note(draw?"The orb can appear on Home and over other apps.":"Allow display over other apps to see the orb on Home. Otherwise tap the wake notification.");
                        ui.add(section,ui.button(draw?"Manage display access":"Allow display over other apps",this::displayAccess),8);
                        if(p.engine==0 && (Build.VERSION.SDK_INT<31 || !android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(this)))
                            note("Automatic commands need Android’s offline speech service. Tap the notification or orb to continue manually.");
                    }
                }
            }
            note("Record three examples in a quiet room. Only sound features stay on this device, outside backups. Raw recordings are discarded.");
            learn=ui.button(trainingLabel(),this::train);
            ui.add(section,learn,12);
        } else note("You can continue using typed commands without microphone access.");
        if(p.samples!=null || count>0) ui.add(section,ui.button("Forget voice examples",()->{
            cancel();clearDraft();p.samples=null;p.hey=false;p.wake=false;p.background=false;HableService.stop(this);p.save(this,false);render();
        }),8);
        section("Try saying");
        note("“Go back ten seconds and turn on English captions”\n“Speed 1.25”    “Show lyrics”    “Open queue”\n“Search for jazz”    “Open Joi editor”    “Open Aether”\n“Open My OTT”    “Pin this server”    “Stop listening”");
        note("Pins and effects require a tap to confirm. Some controls depend on the active player and available tracks.");
    }
    private String trainingLabel(){return "Record example "+(count+1)+" of 3";}
    private void clearDraft(){count=0;java.util.Arrays.fill(draft,null);}
    private void train(){
        if(recorder!=null){cancel();return;}
        if(!permitted() || !hasWindowFocus()) return;
        learn.setText("Say “Hey Habble”  ·  Tap to stop");
        orb.previewScene(-1);
        orb.state(HableOrb.State.LISTENING);
        recorder=new WakeRecorder(this,null,true,new WakeRecorder.Result(){
            public void level(float n){orb.signal(n);}
            public void finished(float[][] sample,String error){
                recorder=null;orb.state(HableOrb.State.STILL);preview();
                if(error!=null || sample==null){learn.setText("Try again  ·  Check microphone");return;}
                for(int i=0;i<count;i++) if(WakePhrase.distance(draft[i],sample)>.4){
                    learn.setText("Try again  ·  Match your earlier example");
                    return;
                }
                draft[count++]=sample;
                if(count==draft.length){
                    p.samples=draft.clone();p.hey=true;p.background=false;clearDraft();
                    p.wake=false;p.save(HableSettings.this,false);render();
                    Toast.makeText(HableSettings.this,p.show?"Ready. Turn on Listen for Hey Habble.":"Enable Hable to enable wake.",Toast.LENGTH_LONG).show();
                } else learn.setText(trainingLabel());
            }
        });
    }
    private void displayAccess(){
        try{
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:"+getPackageName())));
        }catch(ActivityNotFoundException|SecurityException ex){
            notice.setText("Display access unavailable. Use the notification instead.");
        }
    }
    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        if(p!=null && p.wake && Profile.muted(this))disarm();
        else if(p!=null && p.background)render();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==452 && p!=null){
            p.background=p.wake && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
            p.save(this,false);render();
            if(!p.background)notice.setText("Enable notifications to see and stop background listening.");
            return;
        }
        if(code!=451 || p==null) return;
        p.voice=permitted();p.wake=false;p.save(this,false);render();
        if(!p.voice) notice.setText("Microphone access is off. Type a command instead.");
    }
    private void cancel(){
        if(speechPreferences!=null)speechPreferences.stopTrial();
        if(recorder!=null){recorder.stop();recorder=null;learn.setText(trainingLabel());orb.state(HableOrb.State.STILL);preview();}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(!focus)cancel();}
    @Override protected void onPause(){resumed=false;unbind();cancel();super.onPause();}
}
