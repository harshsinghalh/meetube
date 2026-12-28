package com.newtube.mobile.ui.hable;

import com.newtube.mobile.ui.common.LensSurface;
import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;

/** Wake enrolment always requires explicit foreground interaction. */
public final class HableSettings extends Activity {
    private Profile p;
    private HableViews ui;
    private LinearLayout page;
    private TextView notice,learn;
    private HableOrb orb;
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
        ui=new HableViews(this);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        getWindow().setStatusBarColor(0xff11161d);
        getWindow().setNavigationBarColor(0xff08090d);
        scroll.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xff141b23,0xff090a0e,0xff08090d}));
        page=ui.box(true);
        page.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        page.setPadding(ui.dp(20),ui.dp(16),ui.dp(20),ui.dp(36));
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            scroll.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(scroll);
        Profile.load(this,profile->{if(!isDestroyed() && !isFinishing()){p=profile;render();}});
    }
    private void section(String title){
        TextView label=ui.text(title,19,LensSurface.INK);
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        label.setLetterSpacing(-.018f);
        if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);
        ui.add(page,label,22);
    }
    private void note(String text){
        ui.add(page,ui.text(text,14,0xffb7bdd4),8);
    }
    private void toggle(String label, boolean checked,Consumer<Boolean> change){
        Switch sw=new Switch(this);
        sw.setText(label);sw.setTextColor(0xfff3f6ff); sw.setTextSize(16);sw.setMinHeight(ui.dp(52));
        sw.setSwitchPadding(ui.dp(10));
        android.content.res.ColorStateList track=new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}},new int[]{0xff51aa98,0xff595d68});
        sw.setTrackTintList(track);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff4f8ff));
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener((v,on)->{
            cancel();
            boolean wasArmed=p.wake;
            change.accept(on);
            if(!p.wake)p.background=false;
            p.save(this,p.wake && !wasArmed);
            render();
        });
        ui.add(page,sw,2);
    }
    private boolean permitted(){
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private void choice(String title,String[] names,int current,Consumer<Integer> change){
        ui.add(page,ui.text(title,14,0xffc7cbe1),15);
        LinearLayout row=ui.box(false);
        row.setPadding(ui.dp(3),ui.dp(3),ui.dp(3),ui.dp(3));
        row.setBackground(LensSurface.panel(row,28));
        for(int i=0;i<names.length;i++){
            final int index=i;
            TextView item=ui.button(names[i],()->{
                if(row.getChildAt(index).isSelected())return;
                cancel();change.accept(index);p.save(this,false);
                for(int k=0;k<row.getChildCount();k++)row.getChildAt(k).setSelected(k==index);
                orb.style(p.palette,p.motion,p.design);
                int side=ui.dp(58+10*p.size);
                int width=HableOrb.widthFor(side,p.design);
                if (orb.getLayoutParams().width!=width || orb.getLayoutParams().height!=side) {
                    orb.getLayoutParams().height=side;
                    orb.getLayoutParams().width=width;
                    orb.requestLayout();
                }
            });
            item.setPadding(ui.dp(3),ui.dp(5),ui.dp(3),ui.dp(5));
            LensSurface.control(item,24,true);
            item.setSelected(i==current);
            ui.weight(row,item,i==0?0:5);
        }
        ui.add(page,row,7);
    }
    private void render(){
        syncListener();
        page.removeAllViews();
        LinearLayout heading=ui.box(false);
        TextView name=ui.text("Hable",26,LensSurface.INK);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        name.setLetterSpacing(-.035f);
        ui.weight(heading,name,0);
        heading.addView(ui.button("Done",this::finish));
        ui.add(page,heading,0);
        orb=new HableOrb(this);
        orb.style(p.palette,p.motion,p.design);
        orb.state(HableOrb.State.THINKING);
        LinearLayout hero=ui.box(true);
        hero.setBackground(LensSurface.panel(hero,26));
        hero.setPadding(ui.dp(12),ui.dp(12),ui.dp(12),ui.dp(16));
        int side=ui.dp(58+10*p.size);
        LinearLayout.LayoutParams lens=new LinearLayout.LayoutParams(HableOrb.widthFor(side,p.design),side);
        lens.gravity=Gravity.CENTER_HORIZONTAL;
        hero.addView(orb,lens);
        notice=ui.text("Double-tap with two fingers. Tap the orb to type or hold it for settings.",15,0xffcddcf8);
        notice.setGravity(Gravity.CENTER);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(hero,notice,6);
        ui.add(page,hero,16);
        choice("Assistant design",new String[]{"Halo","Cosmos","Liquid"},p.design,i->p.design=i);
        section("Appearance");
        toggle("Enable Hable",p.show,on->{p.show=on;if(!on)p.wake=false;});
        if(getPackageManager().resolveActivity(new Intent().setClassName(this,"com.euthopiar.HableCueSettings"),0)!=null)
            ui.add(page,ui.button("Captions and transcript style",()->startActivity(new Intent().setClassName(this,"com.euthopiar.HableCueSettings"))),12);
        toggle("Voice edge light",p.edges,on->p.edges=on);
        toggle("Always shimmer on navigation",p.shimmer,on->{p.shimmer=on;com.newtube.mobile.ui.common.Prism.configure(on);});
        note("When off, the edge light follows gestures and Hable.");
        toggle("Animate while active",p.motion,on->p.motion=on);
        choice("Glass",new String[]{"Aurora","Ember","Silver"},p.palette,i->p.palette=i);
        choice("Size",new String[]{"Small","Balanced","Large"},p.size,i->p.size=i);
        choice("Portrait height",new String[]{"Raised","Sensor","Lower"},p.vertical<.8f?0:p.vertical<.865f?1:2,i->p.vertical=new float[]{.74f,.83f,.89f}[i]);
        note("In landscape the orb stays 80% down the screen.");
        section("Voice");
        note("Typing works offline. Voice is optional. Android’s on-device recognizer is used when available.");
        toggle("Voice commands",p.voice && permitted(),on->{
            if(on && !permitted()) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},451);
            p.voice=on && permitted();
            if(!p.voice) {p.wake=false;p.system=false;}
        });
        if(p.voice && permitted()){
            toggle("Allow system speech fallback",p.system,on->p.system=on);
            note("The system service may send command audio online. Leave off for on-device recognition only.");
            choice("Speech language",new String[]{"Device","English","हिन्दी"},p.language,i->p.language=i);
            toggle("Speak replies offline",p.spoken,on->p.spoken=on);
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
                        ui.add(page,ui.button(draw?"Manage display access":"Allow display over other apps",this::displayAccess),8);
                        if(Build.VERSION.SDK_INT<31 || !android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(this))
                            note("Automatic commands need Android’s offline speech service. Tap the notification or orb to continue manually.");
                    }
                }
            }
            note("Record three examples in a quiet room. Only sound features stay on this device, outside backups. Raw recordings are discarded.");
            learn=ui.button(trainingLabel(),this::train);
            ui.add(page,learn,12);
        } else note("You can continue using typed commands without microphone access.");
        if(p.samples!=null || count>0) ui.add(page,ui.button("Forget voice examples",()->{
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
        orb.state(HableOrb.State.LISTENING);
        recorder=new WakeRecorder(this,null,true,new WakeRecorder.Result(){
            public void level(float n){orb.signal(n);}
            public void finished(float[][] sample,String error){
                recorder=null;orb.state(HableOrb.State.STILL);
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
        if(recorder!=null){recorder.stop();recorder=null;learn.setText(trainingLabel());orb.state(HableOrb.State.STILL);}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(!focus)cancel();}
    @Override protected void onPause(){resumed=false;unbind();cancel();super.onPause();}
}
