package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.drawable.ColorDrawable;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** A transient in-app sheet. It never records in the background or acts on partial text. */
final class HablePanel extends Dialog {
    private final Activity host;
    private final Profile p;
    private final HableOrb orb;
    private final TextView status,mic,send;
    private final EditText input;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HableViews ui;
    private SpeechRecognizer recognition;
    private TextToSpeech speech;
    private int turn;
    private String target;
    private long expires;
    private Command awaiting;
    private final Runnable close=this::dismiss;
    private final Runnable timeout=()->failure("No command heard. Try typing.");

    HablePanel(Activity a,Profile profile){
        super(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        host=a;p=profile;ui=new HableViews(a);
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        w.setDimAmount(.12f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        setCanceledOnTouchOutside(true);
        LinearLayout body=ui.box(true);
        body.setBackground(ui.glass(32,0xf3242840,0xf9111426,0xf41d172f));
        body.setPadding(ui.dp(12),ui.dp(8),ui.dp(12),ui.dp(14));
        LinearLayout header=ui.box(false);
        orb=new HableOrb(a);
        orb.style(p.palette,p.motion);
        int size=ui.dp(54+8*p.size);
        header.addView(orb,size,size);
        LinearLayout lines=ui.box(true);
        ui.add(lines,ui.text("Hable",17,0xfffafaff),0);
        status=ui.text(p.voice?"Tap Speak or type":"Type a command",13,0xffbfcbed);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(lines,status,3);
        ui.weight(header,lines,6);
        TextView done=ui.button("×",this::dismiss);
        done.setTextSize(23);done.setContentDescription("Close Hable");
        header.addView(done);
        ui.add(body,header,0);
        LinearLayout field=ui.box(false);
        input=new EditText(getContext());
        input.setHint("Ask Hable");input.setContentDescription("Hable command");
        input.setSingleLine();input.setTextSize(16);input.setTextColor(0xfff4f7ff);input.setHintTextColor(0xffaeb4cc);
        input.setBackground(ui.glass(23,0x45000000,0x30000000));
        input.setPadding(ui.dp(14),0,ui.dp(8),0);input.setMinHeight(ui.dp(48));
        input.setSaveEnabled(false);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
        input.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        input.setOnEditorActionListener((v,id,e)->{
            if(id==EditorInfo.IME_ACTION_GO || (e!=null && e.getKeyCode()==KeyEvent.KEYCODE_ENTER && e.getAction()==KeyEvent.ACTION_DOWN)){
                if(awaiting==null) submit();return true;
            }
            return false;
        });
        ui.weight(field,input,0);
        send=ui.button("Go",this::submit);
        send.setTextColor(0xff121629);send.setBackground(ui.glass(24,0xffb1e9ff,0xffbbb1ff));
        LinearLayout.LayoutParams go=new LinearLayout.LayoutParams(-2,-2);go.setMarginStart(ui.dp(6));
        field.addView(send,go);ui.add(body,field,4);
        LinearLayout actions=ui.box(false);
        mic=ui.button(p.voice?"Speak":"Enable voice",()->{
            if(recognition!=null){cancelTurn();status.setText("Stopped");}
            else if(!p.voice || !permitted()) settings();
            else startVoice(false);
        });
        ui.weight(actions,mic,0);
        ui.weight(actions,ui.button("Settings",this::settings),6);
        ui.add(body,actions,8);
        ScrollView scroll=new ScrollView(getContext());
        scroll.addView(body);setContentView(scroll);
        if(p.wake) ui.add(body,ui.button("Stop listening",this::mute),6);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int old,int n){}
            public void onTextChanged(CharSequence s,int i,int old,int n){
                if(awaiting!=null || recognition!=null || speech!=null)cancelTurn();
                main.removeCallbacks(close);
            }
            public void afterTextChanged(android.text.Editable e){}
        });
        begin();
    }

    @Override public void show(){
        super.show();
        Window w=getWindow();
        WindowManager.LayoutParams attrs=w.getAttributes();
        attrs.y=ui.dp(10);
        attrs.width=Math.min(ui.dp(358),host.getWindow().getDecorView().getWidth()-ui.dp(22));
        if(attrs.width<=0) attrs.width=WindowManager.LayoutParams.MATCH_PARENT;
        attrs.height=WindowManager.LayoutParams.WRAP_CONTENT;
        w.setAttributes(attrs);
    }
    private boolean permitted(){
        return host.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private void begin(){target=Hable.session(host);expires=SystemClock.elapsedRealtime()+45000;}
    private void settings(){dismiss();HableSettings.open(host);}
    private void mute(){p.wake=false;Profile.mute(host);cancelTurn();status.setText("Wake word off");main.postDelayed(close,1200);}
    private void cancelTurn(){
        turn++;main.removeCallbacksAndMessages(null);
        awaiting=null;
        if(recognition!=null){recognition.destroy();recognition=null;}
        if(speech!=null){speech.stop();speech.shutdown();speech=null;}
        orb.state(HableOrb.State.STILL);
        send.setText("Go");mic.setText(p.voice?"Speak":"Enable voice");
    }
    private void failure(String message){
        cancelTurn();status.setText(message);orb.state(HableOrb.State.ERROR);
        begin();
    }
    private void submit(){
        if(awaiting!=null){execute(awaiting,true);return;}
        cancelTurn();execute(Command.parse(input.getText().toString()),false);
    }
    private void execute(Command cmd,boolean confirmed){
        if(!isShowing() || Hable.blocked(host)){dismiss();return;}
        if(cmd.kind==Command.Kind.CANCEL){dismiss();return;}
        if(cmd.kind==Command.Kind.STOP){mute();return;}
        if(cmd.kind==Command.Kind.HELP){settings();return;}
        if(cmd.kind==Command.Kind.UNKNOWN){failure("Try “pause”, “back ten seconds” or “settings”.");return;}
        if(SystemClock.elapsedRealtime()>=expires || !Objects.equals(target,Hable.session(host))){
            failure("The player changed. Ask again.");return;
        }
        switch(cmd.kind){
            case PIN_CAPTION:case PIN_AUDIO:case PIN_SERVER:case LIGHTS:case SPARKS:
                if(!confirmed){
                    awaiting=cmd;send.setText("Confirm");
                    status.setText("Save this preference for future playback?");
                    return;
                }
                break;
            default:break;
        }
        cancelTurn();
        InputMethodManager ime=host.getSystemService(InputMethodManager.class);
        if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);
        String reply;
        try{
            reply=Hable.run(host,cmd,target);
            if(cmd.second!=null) reply+=" · "+Hable.run(host,cmd.second,target);
        }catch(IllegalStateException|SecurityException|ActivityNotFoundException ex){
            failure("Control unavailable. Try the player.");return;
        }
        if(!isShowing())return;
        status.setText(reply);
        input.setText("");
        begin();
        boolean unavailable=reply.contains("unavailable") || reply.contains("Unavailable") ||
                reply.contains("changed") || reply.startsWith("No ") || reply.startsWith("Couldn");
        orb.state(unavailable?HableOrb.State.ERROR:HableOrb.State.DONE);
        main.postDelayed(close,unavailable?3200:1950);
        if(p.spoken)say(reply);
    }
    private Locale locale(){return p.language==1?Locale.ENGLISH:p.language==2?Locale.forLanguageTag("hi-IN"):Locale.getDefault();}
    private void say(String message){
        int token=turn;
        main.removeCallbacks(close);main.postDelayed(close,6500);
        try{
            speech=new TextToSpeech(host.getApplicationContext(),ready->main.post(()->{
                if(turn!=token || speech==null || ready!=TextToSpeech.SUCCESS || !isShowing())return;
                Set<Voice> voices=speech.getVoices();
                if(voices==null)return;
                for(Voice voice:voices){
                    if(voice.isNetworkConnectionRequired() || !voice.getLocale().getLanguage().equals("en"))continue;
                    if(speech.setVoice(voice)!=TextToSpeech.SUCCESS)continue;
                    speech.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                        @Override public void onStart(String id){main.post(()->{if(turn==token)orb.state(HableOrb.State.SPEAKING);});}
                        @Override public void onAudioAvailable(String id,byte[] audio){
                            int peak=0;for(int i=1;i<audio.length;i+=8)peak=Math.max(peak,Math.abs(audio[i]));
                            final float level=peak/128f;main.post(()->{if(turn==token)orb.signal(level);});
                        }
                        @Override public void onDone(String id){main.post(()->{if(turn==token)dismiss();});}
                        @Override public void onError(String id){onDone(id);}
                    });
                    speech.speak(message,TextToSpeech.QUEUE_FLUSH,null,"hable");return;
                }
            }));
        }catch(RuntimeException e){main.postDelayed(close,1900);}
    }
    void startVoice(boolean auto){
        if(!isShowing() || !p.voice || !permitted()) {failure("Enable voice in Hable settings");return;}
        cancelTurn();begin();
        int token=turn;
        try{
            boolean local=Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(host);
            if(!local && (!p.system || auto)){
                failure(p.system?"Tap Speak for system recognition":"No offline recognizer. Type or open settings.");
                if(auto) main.postDelayed(close,3000);
                return;
            }
            recognition=local?SpeechRecognizer.createOnDeviceSpeechRecognizer(host):SpeechRecognizer.createSpeechRecognizer(host);
            mic.setText("Stop");status.setText(local?"Starting on device…":"Starting system speech…");
            orb.state(HableOrb.State.THINKING);
            recognition.setRecognitionListener(new RecognitionListener(){
                private boolean active(){return isShowing() && token==turn && recognition!=null;}
                @Override public void onReadyForSpeech(Bundle p){if(active()){status.setText(local?"Listening":"Listening · System");orb.state(HableOrb.State.LISTENING);}}
                @Override public void onBeginningOfSpeech(){}
                @Override public void onRmsChanged(float n){if(active())orb.signal((n+3)/14f);}
                @Override public void onBufferReceived(byte[] b){}
                @Override public void onEndOfSpeech(){if(active()){status.setText("Processing…");orb.state(HableOrb.State.THINKING);}}
                @Override public void onError(int e){if(active()){failure("No clear command. Speak again or type.");if(auto)main.postDelayed(close,2500);}}
                @Override public void onEvent(int e,Bundle b){}
                @Override public void onPartialResults(Bundle b){if(active() && !words(b).isEmpty())status.setText(words(b));}
                @Override public void onResults(Bundle b){
                    if(!active())return;
                    String text=words(b);cancelTurn();
                    if(text.isEmpty()){failure("No command heard");return;}
                    input.setText(text);execute(Command.parse(text),false);
                }
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale().toLanguageTag())
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,local);
            main.postDelayed(timeout,12500);
            recognition.startListening(intent);
        }catch(RuntimeException e){failure("Speech unavailable. Type a command.");}
    }
    private static String words(Bundle b){
        List<String> results=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return results==null || results.isEmpty() || results.get(0)==null?"":results.get(0);
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus && (speech!=null || recognition!=null || awaiting!=null)) {cancelTurn();status.setText("Stopped");}
    }
    @Override protected void onStop(){cancelTurn();super.onStop();}
}
