package com.newtube.mobile.ui.hable;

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
    public static void open(Activity a){a.startActivity(new Intent(a,HableSettings.class));}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        ui=new HableViews(this);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(ui.glass(0,0xff15192d,0xff080913,0xff0c0816));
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
        ui.add(page,ui.text(title,19,0xfff8f7ff),24);
    }
    private void note(String text){
        ui.add(page,ui.text(text,14,0xffb7bdd4),8);
    }
    private void toggle(String label, boolean checked,Consumer<Boolean> change){
        Switch sw=new Switch(this);
        sw.setText(label);sw.setTextColor(0xfff3f6ff); sw.setTextSize(16);sw.setMinHeight(ui.dp(52));
        sw.setSwitchPadding(ui.dp(10));sw.setChecked(checked);
        sw.setOnCheckedChangeListener((v,on)->{
            cancel();
            boolean wasArmed=p.wake;
            change.accept(on);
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
        for(int i=0;i<names.length;i++){
            final int index=i;
            TextView item=ui.button(names[i],()->{cancel();change.accept(index);p.save(this,false);render();});
            item.setSelected(i==current);
            if(i==current) item.setBackground(ui.glass(24,0xff505e83,0xff343153));
            ui.weight(row,item,i==0?0:5);
        }
        ui.add(page,row,7);
    }
    private void render(){
        page.removeAllViews();
        LinearLayout heading=ui.box(false);
        ui.weight(heading,ui.text("Hable",28,0xffffffff),0);
        heading.addView(ui.button("Done",this::finish));
        ui.add(page,heading,0);
        orb=new HableOrb(this);
        orb.style(p.palette,p.motion);
        orb.state(HableOrb.State.THINKING);
        LinearLayout.LayoutParams lens=new LinearLayout.LayoutParams(ui.dp(82),ui.dp(82));
        lens.gravity=Gravity.CENTER_HORIZONTAL;
        page.addView(orb,lens);
        notice=ui.text("Double-tap with two fingers to speak or type. Hable hides when finished.",15,0xffcddcf8);
        notice.setGravity(Gravity.CENTER);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(page,notice,2);
        section("Appearance");
        toggle("Enable Hable",p.show,on->{p.show=on;if(!on)p.wake=false;});
        if(getPackageManager().resolveActivity(new Intent().setClassName(this,"com.euthopiar.HableCueSettings"),0)!=null)
            ui.add(page,ui.button("Captions and transcript style",()->startActivity(new Intent().setClassName(this,"com.euthopiar.HableCueSettings"))),12);
        toggle("Always shimmer on navigation",p.shimmer,on->{p.shimmer=on;com.newtube.mobile.ui.common.Prism.configure(on);});
        note("By default the color follows gestures and Hable. Continuous motion uses more power.");
        toggle("Animate while active",p.motion,on->p.motion=on);
        choice("Glass",new String[]{"Aurora","Ember","Silver"},p.palette,i->p.palette=i);
        choice("Size",new String[]{"Small","Balanced","Large"},p.size,i->p.size=i);
        choice("Portrait height",new String[]{"Raised","Sensor","Lower"},p.vertical<.8f?0:p.vertical<.865f?1:2,i->p.vertical=new float[]{.74f,.83f,.89f}[i]);
        note("Centered at 80% in landscape. The portrait position is approximate.");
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
            section("Wake word  ·  Experimental");
            note("Say Hable on its own, wait for Listening, then give a command. Listening uses battery and works only on supported screens while the app is in front. Other voices or media can trigger it.");
            if(p.samples!=null && p.show)
                toggle("Listen for Hable",p.wake,on->p.wake=on);
            note("Record three examples in a quiet room. Only sound features stay on this device, outside backups. Raw recordings are discarded.");
            learn=ui.button(trainingLabel(),this::train);
            ui.add(page,learn,12);
        } else note("You can continue using typed commands without microphone access.");
        if(p.samples!=null || count>0) ui.add(page,ui.button("Forget voice examples",()->{
            cancel();clearDraft();p.samples=null;p.wake=false;p.save(this,false);render();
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
        learn.setText("Say Hable now  ·  Tap to stop");
        orb.state(HableOrb.State.LISTENING);
        recorder=new WakeRecorder(this,null,new WakeRecorder.Result(){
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
                    p.samples=draft.clone();clearDraft();
                    p.wake=false;p.save(HableSettings.this,false);render();
                    Toast.makeText(HableSettings.this,p.show?"Ready. Turn on Listen for Hable.":"Enable Hable to enable wake.",Toast.LENGTH_LONG).show();
                } else learn.setText(trainingLabel());
            }
        });
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code!=451 || p==null) return;
        p.voice=permitted();p.wake=false;p.save(this,false);render();
        if(!p.voice) notice.setText("Microphone access is off. Type a command instead.");
    }
    private void cancel(){
        if(recorder!=null){recorder.stop();recorder=null;learn.setText(trainingLabel());orb.state(HableOrb.State.STILL);}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(!focus)cancel();}
    @Override protected void onPause(){cancel();super.onPause();}
}
