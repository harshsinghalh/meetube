package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.speech.*;
import android.view.*;
import android.widget.*;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;
import java.util.ArrayList;
import java.util.Locale;

/** Only a small, time-limited lens handles taps. Neither window takes key focus.
 * Automatic activation never delegates command audio to a network recognizer. */
final class HomeLens implements RecognitionListener {
    private final HableService service;
    private final Profile profile;
    private final Runnable done;
    private final WindowManager windows;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final HableViews ui;
    private final HableOrb orb;
    private final VoiceLight light;
    private final LinearLayout body;
    private final TextView label;
    private final Object session;
    private boolean closed,finished;
    private SpeechRecognizer speech;
    private TinyVoice offline;
    private Command pending;
    private long reviewUntil;

    HomeLens(HableService owner,Profile p,Runnable close){
        service=owner;profile=p;done=close;
        windows=owner.getSystemService(WindowManager.class);
        ui=new HableViews(owner);
        session=MiniPlayerBridge.getVideo();
        light=new VoiceLight(owner,p.motion);
        body=ui.box(true);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        label=ui.text("Hey Habble",14,Color.WHITE);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine();
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setBackground(com.newtube.mobile.ui.common.LensSurface.panel(label,16));
        label.setPadding(ui.dp(12),0,ui.dp(12),0);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(label,new LinearLayout.LayoutParams(-2,ui.dp(32)));
        orb=new HableOrb(owner);
        orb.setOverlay(true);
        orb.style(p.palette,p.motion,p.design);
        orb.universe(p);
        orb.state(HableOrb.State.THINKING);
        int size=ui.dp(58+p.size*10);
        body.addView(orb,new LinearLayout.LayoutParams(HableOrb.widthFor(size,p.design),size));
        body.setContentDescription("Tap for Hable controls, hold to dismiss");
        body.setOnLongClickListener(v->{done.run();return true;});
        body.setOnClickListener(v->{
            if(pending!=null){
                Command choice=pending;
                pending=null;
                body.setEnabled(false);
                if(SystemClock.elapsedRealtime()>=reviewUntil){done.run();return;}
                handle(choice);
                return;
            }
            if(!closed && HableService.unlocked(service)){
                try{service.startActivity(HableEntry.intent(service));}
                catch(RuntimeException unavailable){Toast.makeText(service,"Open MeeTube for controls",Toast.LENGTH_SHORT).show();}
            }
            done.run();
        });
    }
    private WindowManager.LayoutParams params(int width,int height,int extra){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | extra,PixelFormat.TRANSLUCENT);
        if(width>0 && profile.design==HableOrb.UNIVERSE && profile.motion)
            p.preferredRefreshRate=HableOrb.refresh(service);
        p.gravity=Gravity.CENTER_HORIZONTAL|Gravity.TOP;
        return p;
    }
    boolean show(){
        try{
            if(!Settings.canDrawOverlays(service) || !HableService.unlocked(service))return false;
            if(profile.edges){
                WindowManager.LayoutParams glow=params(-1,-1,WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
                glow.alpha=.7f;
                if(Build.VERSION.SDK_INT>=31)glow.alpha=Math.min(glow.alpha,
                    service.getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch());
                windows.addView(light,glow);
            }
            Point screen=new Point();
            windows.getDefaultDisplay().getSize(screen);
            int h=orb.getLayoutParams().height;
            int y=HablePanel.center(screen.x,screen.y,h,profile.vertical)-h/2-ui.dp(32);
            WindowManager.LayoutParams p=params(Math.min(screen.x,Math.max(ui.dp(206),orb.getLayoutParams().width)),-2,0);
            p.y=Math.max(0,y);
            windows.addView(body,p);
            handler.postDelayed(done,12500);
            if(profile.engine!=0){
                offline=new TinyVoice(service,profile.engine,new TinyVoice.Listener(){
                    public void ready(){onReadyForSpeech(null);}
                    public void level(float value){if(!closed&&!finished){orb.signal(value);light.signal(value);}}
                    public void partial(String words){ /* Keep private words off the launcher. */ }
                    public void working(){onEndOfSpeech();}
                    public void result(String text,String alternate){
                        review(alternate==null?Command.parse(text):Command.consensus(text,alternate));
                    }
                    public void error(String reason){finish("Tap to continue in Hable",false);}
                });
                handler.removeCallbacks(done);handler.postDelayed(done,14500);
                offline.start();
            }else if(Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(service)){
                speech=SpeechRecognizer.createOnDeviceSpeechRecognizer(service);
                speech.setRecognitionListener(this);
                Locale locale=profile.language==1?Locale.ENGLISH:profile.language==2?Locale.forLanguageTag("hi-IN"):Locale.getDefault();
                speech.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale.toLanguageTag())
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true));
            } else finish("Tap to give a command",false);
            return true;
        }catch(RuntimeException e){return false;}
    }
    private void finish(String text,boolean ok){
        if(closed || finished)return;
        finished=true;
        label.setText(text);
        orb.state(ok?HableOrb.State.DONE:HableOrb.State.STILL);
        handler.removeCallbacks(done);
        handler.postDelayed(done,ok?1900:4400);
    }
    void close(){
        if(closed)return;
        closed=true;
        handler.removeCallbacksAndMessages(null);
        if(offline!=null){offline.close();offline=null;}
        if(speech!=null){speech.destroy();speech=null;}
        for(View view:new View[]{body,light}){
            if(view.getParent()!=null)try{windows.removeViewImmediate(view);}catch(IllegalArgumentException ignored){}
        }
    }
    @Override public void onReadyForSpeech(Bundle extras){
        if(closed || finished)return;
        label.setText("Listening");orb.state(HableOrb.State.LISTENING);
    }
    @Override public void onBeginningOfSpeech(){}
    @Override public void onRmsChanged(float rms){
        if(closed || finished)return;
        float level=HableOrb.rms(rms);orb.signal(level);light.signal(level);
    }
    @Override public void onBufferReceived(byte[] data){}
    @Override public void onPartialResults(Bundle data){}
    @Override public void onEvent(int event,Bundle data){}
    @Override public void onEndOfSpeech(){
        if(!closed && !finished){label.setText("Working…");orb.state(HableOrb.State.THINKING);}
    }
    @Override public void onError(int code){finish("Tap to try again",false);}
    @Override public void onResults(Bundle data){
        if(closed || finished)return;
        ArrayList<String> list=data==null?null:data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        handle(Command.parse(list==null || list.isEmpty()?null:list.get(0)));
    }
    private void review(Command command){
        if(closed || finished)return;
        if(command.kind==Command.Kind.CANCEL){done.run();return;}
        String prompt=command.transportPrompt();
        if(prompt==null || session==null || session!=MiniPlayerBridge.getVideo()){
            finish("Tap to continue in Hable",false);
            return;
        }
        pending=command;
        reviewUntil=SystemClock.elapsedRealtime()+7500;
        handler.removeCallbacks(done);
        handler.postDelayed(done,7500);
        // Only the proposed action is shown over other apps, never the transcript.
        label.setText(prompt);
        body.setContentDescription(prompt+". Tap to confirm, hold to dismiss.");
        orb.state(HableOrb.State.STILL);
    }
    private void handle(Command command){
        if(closed || finished)return;
        if(!HableService.unlocked(service) || !Settings.canDrawOverlays(service) || Profile.muted(service)){
            done.run();return;
        }
        if(JoyrideAccess.sharing(service)){done.run();return;}
        if(command.kind==Command.Kind.CANCEL){done.run();return;}
        if(command.kind==Command.Kind.STOP){Profile.mute(service);done.run();return;}
        // Only the same still-docked MeeTube player can receive transport requests.
        // Settings, compound actions and commands for other apps require a user tap.
        if(command.second==null && session!=null && session==MiniPlayerBridge.getVideo()){
            String result=MiniPlayerBridge.hableCommand(command);
            if(result!=null){finish(result,!result.contains("unavailable"));return;}
        }
        finish("Tap for app controls",false);
    }
}
