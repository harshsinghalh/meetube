package com.newtube.mobile.ui.hable;

import com.newtube.mobile.ui.common.LensSurface;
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
final class HablePanel extends androidx.activity.ComponentDialog {
    private final Activity host;
    private final Profile p;
    private final HableOrb orb;
    private final VoiceLight light;
    private final TextView status,mic,send,transcript;
    private final FrameLayout stage;
    private final LinearLayout field;
    private final EditText input;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HableViews ui;
    private boolean captionsAttached;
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
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(0);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        stage=new FrameLayout(a);
        stage.setOnClickListener(v->dismiss());
        stage.setContentDescription("Close Hable");
        light=new VoiceLight(a,p.motion);
        if(p.edges)stage.addView(light,new FrameLayout.LayoutParams(-1,-1));
        orb=new HableOrb(a);
        orb.style(p.palette,p.motion,p.design);
        orb.setContentDescription("Hable · tap to type, hold for settings");
        int size=ui.dp(58+10*p.size);
        stage.addView(orb,new FrameLayout.LayoutParams(HableOrb.widthFor(size,p.design),size,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        transcript=new TextView(a);
        status=ui.text("",14,0xfffafaff);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(ui.dp(14),ui.dp(6),ui.dp(14),ui.dp(6));
        status.setBackground(LensSurface.panel(status,21));
        status.setVisibility(View.GONE);
        status.setMaxWidth(ui.dp(330));
        FrameLayout.LayoutParams chip=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        chip.leftMargin=chip.rightMargin=ui.dp(14);
        stage.addView(status,chip);
        field=new LinearLayout(a){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int width=Math.min(ui.dp(358),MeasureSpec.getSize(widthSpec));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),heightSpec);
            }
        };
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(ui.dp(4),ui.dp(4),ui.dp(4),ui.dp(4));
        field.setBackground(LensSurface.panel(field,29));
        field.setElevation(ui.dp(5));
        input=new EditText(getContext());
        input.setHint("Ask Hable");input.setContentDescription("Hable command");
        input.setSingleLine();input.setTextSize(16);input.setTextColor(0xfff4f7ff);input.setHintTextColor(0xffaeb4cc);
        input.setBackground(null);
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
        send.setSelected(true);
        LinearLayout.LayoutParams go=new LinearLayout.LayoutParams(-2,-2);go.setMarginStart(ui.dp(6));
        field.addView(send,go);
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        bounds.leftMargin=bounds.rightMargin=ui.dp(14);
        stage.addView(field,bounds);
        mic=new TextView(a);
        orb.setOnClickListener(v->{
            cancelTurn();typing(true);
            input.requestFocus();
            input.post(()->host.getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT));
        });
        orb.setOnLongClickListener(v->{settings();return true;});
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place());
        status.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place());
        field.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place());
        setContentView(stage);
        typing(!p.voice);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int old,int n){}
            public void onTextChanged(CharSequence s,int i,int old,int n){
                if(awaiting!=null || recognition!=null || speech!=null)cancelTurn();
                main.removeCallbacks(close);
                if(s.length()>0){
                    status.setVisibility(View.GONE);
                    if(field.getVisibility()==View.VISIBLE)orb.state(HableOrb.State.THINKING);
                }
            }
            public void afterTextChanged(android.text.Editable e){}
        });
        begin();
    }

    // Opening the text field should not initialize a second UI toolkit. The
    // caption bridge reads the current transcript and listens for later partials.
    private void caption(String words){
        transcript.setText(words);
        if(captionsAttached||words.isEmpty())return;
        captionsAttached=true;
        try{
            Class.forName("com.euthopiar.HableCaptions").getMethod("attach",Activity.class,FrameLayout.class,TextView.class,View.class,boolean.class)
                .invoke(null,host,stage,transcript,orb,p.motion);
        }catch(ReflectiveOperationException|LinkageError absent){ /* Non-embedded Cinema. */ }
    }
    @Override public void show(){
        super.show();
        Window w=getWindow();
        w.setLayout(-1,-1);
        if(p.motion && (Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled())){
            orb.setScaleX(.68f);orb.setScaleY(.68f);orb.setAlpha(0f);
            orb.animate().scaleX(1).scaleY(1).alpha(1).setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2)).start();
        }
    }
    static int center(int width,int height,int size,float portrait){
        return Math.max(size/2,Math.min(height-size/2,Math.round(height*(width>height?.8f:portrait))));
    }
    private void place(){
        int height=stage.getHeight(), width=stage.getWidth();
        if(height<1||width<1)return;
        int size=orb.getLayoutParams().height;
        int y=center(width,height,size,p.vertical)-size/2;
        orb.setTranslationY(y);
        int above=y-ui.dp(6);
        if(field.getVisibility()==View.VISIBLE){
            above-=Math.max(field.getHeight(),ui.dp(56));field.setTranslationY(Math.max(0,above));
        }
        status.setTranslationY(Math.max(0,above-status.getHeight()-ui.dp(6)));
    }
    private void typing(boolean active){
        field.setVisibility(active?View.VISIBLE:View.GONE);
        status.setVisibility(View.GONE);
        if(active){transcript.setText("");orb.state(HableOrb.State.THINKING);}
        place();
    }
    private void message(String value){
        status.setText(value);status.setVisibility(View.VISIBLE);place();
    }
    private boolean permitted(){
        return host.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private void begin(){target=Hable.session(host);expires=SystemClock.elapsedRealtime()+45000;}
    private void settings(){dismiss();HableSettings.open(host);}
    private void mute(){p.wake=false;Profile.mute(host);cancelTurn();message("Wake word off");main.postDelayed(close,1200);}
    private void cancelTurn(){
        turn++;main.removeCallbacksAndMessages(null);
        awaiting=null;
        if(recognition!=null){recognition.destroy();recognition=null;}
        if(speech!=null){speech.stop();speech.shutdown();speech=null;}
        orb.state(HableOrb.State.STILL);light.signal(0);
        send.setText("Go");mic.setText(p.voice?"Speak":"Enable voice");
    }
    private void failure(String message){
        cancelTurn();typing(false);transcript.setText("");message(message);orb.state(HableOrb.State.ERROR);main.postDelayed(close,3200);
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
        if(SystemClock.elapsedRealtime()>=expires){
            failure("Command expired. Tap the orb to try again.");return;
        }
        if(!Objects.equals(target,Hable.session(host))){
            failure("The player changed. Ask again.");return;
        }
        switch(cmd.kind){
            case PIN_CAPTION:case PIN_AUDIO:case PIN_SERVER:case LIGHTS:case SPARKS:
                if(!confirmed){
                    awaiting=cmd;typing(true);send.setText("Confirm");
                    message("Save this preference for future playback?");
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
        String said=input.getText().toString();
        input.setText("");typing(false);
        caption(said);status.setText(reply);orb.announceForAccessibility(reply);
        begin();
        boolean unavailable=reply.contains("unavailable") || reply.contains("Unavailable") ||
                reply.contains("changed") || reply.startsWith("No ") || reply.startsWith("Couldn");
        if(unavailable){transcript.setText("");message(reply);}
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
                            final float level=peak/128f;main.post(()->{if(turn==token){orb.signal(level);light.signal(level);}});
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
        cancelTurn();begin();typing(false);transcript.setText("");
        int token=turn;
        try{
            boolean local=Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(host);
            if(!local && (!p.system || auto)){
                failure(p.system?"Double-tap with two fingers for system speech":"No offline recognizer. Tap the orb to type.");
                if(auto) main.postDelayed(close,3000);
                return;
            }
            recognition=local?SpeechRecognizer.createOnDeviceSpeechRecognizer(host):SpeechRecognizer.createSpeechRecognizer(host);
            mic.setText("Stop");status.setText(local?"Starting on device…":"Starting system speech…");
            orb.state(HableOrb.State.THINKING);
            recognition.setRecognitionListener(new RecognitionListener(){
                private boolean active(){return isShowing() && token==turn && recognition!=null;}
                @Override public void onReadyForSpeech(Bundle p){if(active()){orb.announceForAccessibility("Listening");status.setText(local?"Listening":"Listening · System");orb.state(HableOrb.State.LISTENING);}}
                @Override public void onBeginningOfSpeech(){}
                @Override public void onRmsChanged(float n){if(active()){orb.signal((n+3)/14f);light.signal((n+3)/14f);}}
                @Override public void onBufferReceived(byte[] b){}
                @Override public void onEndOfSpeech(){if(active()){status.setText("Processing…");orb.state(HableOrb.State.THINKING);}}
                @Override public void onError(int e){if(active()){failure("No clear command. Speak again or type.");if(auto)main.postDelayed(close,2500);}}
                @Override public void onEvent(int e,Bundle b){}
                @Override public void onPartialResults(Bundle b){if(active() && !words(b).isEmpty())caption(words(b));}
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
        if(!focus && (speech!=null || recognition!=null || awaiting!=null)) {cancelTurn();status.setText("Stopped");main.postDelayed(close,650);}
    }
    @Override protected void onStop(){cancelTurn();super.onStop();}
}
