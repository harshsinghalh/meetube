package com.newtube.mobile.ui.hable;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.GlassSource;
import com.newtube.mobile.ui.designsystem.CommandGlass;
import com.newtube.mobile.ui.search.GlowEditText;
import android.graphics.*;
import android.graphics.drawable.Drawable;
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
    private final TextView status,send,transcript;

    private final int[] origin=new int[2];
    private int imeInset;
    private final FrameLayout stage;
    private final CommandGlass field;
    private final GlowEditText input;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HableViews ui;
    private View captionGuard;
    private SpeechRecognizer recognition;
    private TinyVoice offline;
    private TextToSpeech speech;
    private int turn;
    private String target;
    private long expires;
    private Command awaiting;
    private boolean completed, parked, rejectedPaste;
    private final Runnable close=this::finishPanel;
    private void finishPanel(){
        parked=completed && p.keepOrb && p.design==HableOrb.UNIVERSE;
        dismiss();
    }
    boolean parkAfterDismissal(){return parked;}
    private final Runnable timeout=()->failure("No command heard. Try typing.");

    HablePanel(Activity a,Profile profile){
        super(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        host=a;p=profile;ui=new HableViews(a,p);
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
        light.setVisibility(View.INVISIBLE);
        GlassSource backdrop=null;
        if(p.edges){
            backdrop=new GlassSource(a);
            backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            backdrop.addView(light,new FrameLayout.LayoutParams(-1,-1));
            stage.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        }
        orb=new HableOrb(a);
        orb.style(p.palette,p.motion,p.design);
        orb.universe(p);
        orb.setFocusable(true);
        orb.setContentDescription("Hable · tap to type, hold for settings");
        int size=ui.dp(58+10*p.size);
        stage.addView(orb,new FrameLayout.LayoutParams(HableOrb.widthFor(size,p.design),size,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        transcript=new TextView(a);
        status=ui.text("",14,ui.theme.ink);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(ui.dp(14),ui.dp(6),ui.dp(14),ui.dp(6));
        status.setBackground(ui.pane(21,false));
        status.setVisibility(View.GONE);
        status.setMaxWidth(ui.dp(330));
        FrameLayout.LayoutParams chip=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        chip.leftMargin=chip.rightMargin=ui.dp(14);
        stage.addView(status,chip);
        LinearLayout row=ui.box(false);
        row.setPadding(ui.dp(4),ui.dp(4),ui.dp(4),ui.dp(4));
        field=new CommandGlass(a,backdrop,row,ui.theme);
        input=new GlowEditText(a,null);
        input.setGlowMotion(ui.theme.animate);
        input.setHint("Ask Hable");input.setContentDescription("Hable command");
        input.setSingleLine();input.setTextSize(18);input.setTypeface(ui.body);
        input.setTextColor(ui.theme.ink);input.setHintTextColor(ui.theme.secondary);
        input.setBackground(null);input.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        input.setPaddingRelative(ui.dp(14),0,ui.dp(4),0);input.setMinHeight(ui.dp(48));
        input.setSaveEnabled(false);
        if(Build.VERSION.SDK_INT>=29){
            input.setTextCursorDrawable(R.drawable.meetube_search_cursor);
            input.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        }
        // Reject the whole overlong paste. Truncating can turn an invalid phrase
        // into a different valid command that the user did not enter.
        input.setFilters(new android.text.InputFilter[]{(src,start,end,dest,dstart,dend)->{
            rejectedPaste=dest.length()-(dend-dstart)+(end-start)>160;
            if(!rejectedPaste)return null;
            if(awaiting!=null)cancelTurn();
            updateSend();
            message("Use up to 160 characters.");
            return dest.subSequence(dstart,dend);
        }});
        input.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|
                EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_FULLSCREEN);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        input.setOnEditorActionListener((v,id,e)->{
            if(id==EditorInfo.IME_ACTION_GO || (e!=null && e.getKeyCode()==KeyEvent.KEYCODE_ENTER && e.getAction()==KeyEvent.ACTION_DOWN)){
                if(awaiting==null && (e==null || e.getRepeatCount()==0)) submit();
                return true;
            }
            return false;
        });
        ui.weight(row,input,0);
        send=ui.button("",this::submit);
        send.setSelected(true);
        send.setMaxLines(1);
        send.setMinHeight(ui.dp(48));
        send.setTextColor(ui.theme.accentInk);
        send.setFilterTouchesWhenObscured(true);
        // Layer the glyph on the actual 48 dp button. A start compound drawable
        // can disappear on an empty TextView and does not center under RTL.
        Drawable surface=send.getBackground();
        send.setBackground(new android.graphics.drawable.LayerDrawable(
                new Drawable[]{surface,new SendArrow(send,ui.theme.accentInk,ui.dp(24))}));
        LinearLayout.LayoutParams go=new LinearLayout.LayoutParams(-2,-2);go.setMarginStart(ui.dp(4));
        row.addView(send,go);
        sendAction(false);
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        bounds.leftMargin=bounds.rightMargin=ui.dp(14);
        stage.addView(field,bounds);
        orb.setOnClickListener(v->openEditor());
        orb.setOnLongClickListener(v->{settings();return true;});
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place());
        status.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place());
        field.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->place());
        if(Build.VERSION.SDK_INT>=30){
            stage.setOnApplyWindowInsetsListener((v,insets)->{
                imeInset=insets.getInsets(WindowInsets.Type.ime()).bottom;
                place();
                return v.onApplyWindowInsets(insets);
            });
        }
        setContentView(stage);
        typing(false);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int old,int n){}
            public void onTextChanged(CharSequence s,int i,int old,int n){
                if(awaiting!=null || recognition!=null || offline!=null || speech!=null)cancelTurn();
                main.removeCallbacks(close);
                clearComparison();
                if(!rejectedPaste && status.getVisibility()==View.VISIBLE){status.setVisibility(View.GONE);place();}
                updateSend();
                if(field.getVisibility()==View.VISIBLE)
                    orb.state(s.length()==0 ? HableOrb.State.STILL : HableOrb.State.THINKING);
            }
            public void afterTextChanged(android.text.Editable e){}
        });
        begin();
    }

    private static final class SendArrow extends Drawable {
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow=new Path();
        private final TextView button;
        private final float unit;
        SendArrow(TextView button,int color,int size){
            this.button=button;
            unit=size/24f;
            pen.setColor(color);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(2.5f);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStrokeCap(Paint.Cap.ROUND);
            arrow.moveTo(-7,0);arrow.lineTo(0,-7);arrow.lineTo(7,0);
            arrow.moveTo(0,-7);arrow.lineTo(0,8);
        }
        @Override public void draw(Canvas canvas){
            if(button.length()!=0)return;
            int restore=canvas.save();
            canvas.translate(getBounds().exactCenterX(),getBounds().exactCenterY());
            canvas.scale(unit,unit);
            canvas.drawPath(arrow,pen);
            canvas.restoreToCount(restore);
        }
        @Override public void setAlpha(int alpha){pen.setAlpha(alpha);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter filter){pen.setColorFilter(filter);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    private void sendAction(boolean confirm){
        send.setContentDescription(confirm ? "Confirm preference" : "Send command");
        send.setText(confirm ? "Confirm" : "");
        send.invalidate();
        updateSend();
    }
    private void updateSend(){
        boolean ready=!rejectedPaste && android.text.TextUtils.getTrimmedLength(input.getText())>0;
        send.setEnabled(ready);
        send.setVisibility(ready ? View.VISIBLE : View.INVISIBLE);
    }
    private void openEditor(){
        if(!isShowing() || Hable.blocked(host)){dismiss();return;}
        if(field.getVisibility()!=View.VISIBLE){
            cancelTurn();begin();typing(true);
        }
        input.requestFocus();
        input.post(()->{
            if(!isShowing() || !input.isShown() || !input.hasFocus())return;
            InputMethodManager ime=host.getSystemService(InputMethodManager.class);
            if(ime!=null)ime.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
        });
    }

    // Opening the text field should not initialize a second UI toolkit. The
    // caption bridge reads the current transcript and listens for later partials.
    private void caption(String words){
        transcript.setText(words);
        if(captionGuard!=null || words.isEmpty())return;
        // The caption bridge avoids a single rectangular region. Include the
        // "Listening" chip so the live transcript never covers that indicator.
        captionGuard=new View(host);
        captionGuard.setVisibility(View.INVISIBLE);
        stage.addView(captionGuard,new FrameLayout.LayoutParams(0,orb.getLayoutParams().height));
        place();
        try{
            Class.forName("com.euthopiar.HableCaptions").getMethod("attach",Activity.class,FrameLayout.class,TextView.class,View.class,boolean.class)
                .invoke(null,host,stage,transcript,captionGuard,p.motion);
        }catch(ReflectiveOperationException|LinkageError absent){ /* Non-embedded Cinema. */ }
    }
    @Override public void show(){
        super.show();
        Window w=getWindow();
        w.setLayout(-1,-1);
        if(p.design==HableOrb.UNIVERSE && p.motion){
            float hz=HableOrb.refresh(host);
            if(hz>0){
                WindowManager.LayoutParams attrs=w.getAttributes();
                attrs.preferredRefreshRate=hz;
                w.setAttributes(attrs);
            }
        }
        if(ui.theme.animate){
            orb.setScaleX(.68f);orb.setScaleY(.68f);orb.setAlpha(0f);
            orb.animate().scaleX(1).scaleY(1).alpha(1).setDuration(ui.theme.popMs*2/3)
                .setInterpolator(ui.theme.bounce).start();
        }
    }
    static int center(int width,int height,int size,float portrait){
        return Math.max(size/2,Math.min(height-size/2,Math.round(height*(width>height?.8f:portrait))));
    }
    private void place(){
        int height=stage.getHeight(), width=stage.getWidth();
        if(height<1||width<1)return;
        if(imeInset>0){
            // adjustResize may already have shrunk the content. Intersect the
            // visible window instead of subtracting the keyboard height twice.
            stage.getLocationInWindow(origin);
            int free=stage.getRootView().getHeight()-origin[1]-imeInset;
            if(free>0)height=Math.min(height,free);
        }
        boolean editing=field.getVisibility()==View.VISIBLE;
        int size=orb.getLayoutParams().height, gap=ui.dp(8);
        int pill=editing ? Math.max(field.getHeight(),ui.dp(56)) : 0;
        int chip=status.getVisibility()==View.VISIBLE ? status.getHeight()+gap : 0;
        // Landscape split screens and large keyboards can leave only one row.
        // Keep the input and the confirmation reachable and restore the orb as
        // soon as the keyboard retracts. Never squash a 48dp touch target.
        int required=pill+chip+(editing ? gap : 0);
        boolean cramped=editing && required+size>height;
        orb.setVisibility(cramped ? View.INVISIBLE : View.VISIBLE);
        int y=cramped ? height : Math.min(height-size,
                Math.max(required,center(width,height,size,p.vertical)-size/2));
        orb.setTranslationY(y);
        int above=editing ? Math.max(0,y-gap-pill) : y;
        if(editing)field.setTranslationY(above);
        status.setTranslationY(Math.max(0,above-chip));
        if(captionGuard!=null){
            int top=status.getVisibility()==View.VISIBLE ? (int)status.getTranslationY() : y;
            captionGuard.setTranslationY(top);
            ViewGroup.LayoutParams lp=captionGuard.getLayoutParams();
            int occupied=y+size-top;
            if(lp.height!=occupied){lp.height=occupied;captionGuard.setLayoutParams(lp);}
        }
    }
    private void typing(boolean active){
        status.setVisibility(View.GONE);
        if(active){
            transcript.setText("");
            field.open();
            light.setVisibility(View.VISIBLE);
            orb.state(input.length()==0 ? HableOrb.State.STILL : HableOrb.State.THINKING);
        } else {
            field.hide();
        }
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
        clearComparison();
        completed=false;turn++;main.removeCallbacksAndMessages(null);
        awaiting=null;
        if(offline!=null){offline.close();offline=null;}
        if(recognition!=null){recognition.destroy();recognition=null;}
        if(speech!=null){speech.stop();speech.shutdown();speech=null;}
        orb.state(HableOrb.State.STILL);light.signal(0);
        sendAction(false);
    }
    private void failure(String message){
        cancelTurn();typing(false);transcript.setText("");message(message);orb.state(HableOrb.State.ERROR);main.postDelayed(close,3200);
        begin();
    }
    private void submit(){
        if(!isShowing() || field.getVisibility()!=View.VISIBLE || !send.isEnabled())return;
        if(awaiting!=null){execute(awaiting,true);return;}
        cancelTurn();
        Command typed=Command.parse(input.getText().toString());
        if(typed.kind==Command.Kind.UNKNOWN){
            message("Try “pause”, “back ten seconds” or “settings”.");
            return;
        }
        execute(typed,false);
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
                    String prompt="Save this preference for future playback?";
                    if(cmd.kind==Command.Kind.PIN_SERVER && Hable.ott!=null){
                        String name=Hable.ott.command(host,"PIN_TARGET",0,"");
                        if(name==null || name.isEmpty()){failure("Choose a server first.");return;}
                        prompt="Always prefer "+name+"?";
                    }
                    awaiting=cmd;typing(true);sendAction(true);
                    message(prompt);
                    return;
                }
                break;
            default:break;
        }
        cancelTurn();
        InputMethodManager ime=host.getSystemService(InputMethodManager.class);
        if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);
        orb.state(HableOrb.State.THINKING);
        String reply;
        try{
            reply=Hable.run(host,cmd,target);
            if(cmd.second!=null && !unavailable(reply) && !Hable.blocked(host) &&
                    Objects.equals(target,Hable.session(host)))reply+=" · "+Hable.run(host,cmd.second,target);
        }catch(IllegalStateException|SecurityException|ActivityNotFoundException ex){
            failure("Control unavailable. Try the player.");return;
        }
        if(!isShowing())return;
        String said=input.getText().toString();
        typing(false);input.setText("");
        caption(said);status.setText(reply);orb.announceForAccessibility(reply);
        begin();
        boolean unavailable=unavailable(reply);
        if(unavailable){transcript.setText("");message(reply);}
        completed=!unavailable;
        if(!unavailable && p.design==HableOrb.UNIVERSE && p.motion){
            // A synchronous transport call may return between two display frames.
            // Keep its action visible without delaying the actual command.
            int token=turn;
            main.postDelayed(()->{
                if(turn==token && isShowing() && speech==null)orb.state(HableOrb.State.DONE);
            },480);
        } else orb.state(unavailable?HableOrb.State.ERROR:HableOrb.State.DONE);
        main.postDelayed(close,unavailable?3200:1950);
        if(p.spoken)say(reply);
    }
    private static boolean unavailable(String reply){
        return reply==null || reply.contains("unavailable") || reply.contains("Unavailable") ||
                reply.contains("changed") || reply.startsWith("No ") || reply.startsWith("Couldn") ||
                reply.startsWith("Finish ") || reply.startsWith("Wait ") || reply.startsWith("Choose ") ||
                reply.startsWith("Locked") || reply.startsWith("Use the ");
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
                        @Override public void onDone(String id){main.post(()->{if(turn==token)close.run();});}
                        @Override public void onError(String id){onDone(id);}
                    });
                    speech.speak(message,TextToSpeech.QUEUE_FLUSH,null,"hable");return;
                }
            }));
        }catch(RuntimeException e){main.postDelayed(close,1900);}
    }
    private void clearComparison(){
        if(!status.isClickable())return;
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setMinHeight(0);
    }

    // A user can inspect either original script even when the two decoders
    // disagree. Changing the selection never submits it or refreshes its expiry.
    private void compare(String primary,String alternate,int index){
        if(!isShowing() || Hable.blocked(host)){dismiss();return;}
        clearComparison();
        input.setText(index<0?"":index==0?primary:alternate);
        input.setSelection(input.length());
        typing(true);
        status.setMinHeight(ui.dp(48));
        message(index<0?"Two readings · Tap to compare":
                index==0?"English · Tap for हिन्दी":"हिन्दी · Tap for English");
        int generation=turn;
        status.setOnClickListener(v->{
            if(generation!=turn || !isShowing())return;
            if(SystemClock.elapsedRealtime()>=expires || !Objects.equals(target,Hable.session(host))){
                failure("The player or command changed. Try again.");
                return;
            }
            compare(primary,alternate,index==0?1:0);
        });
    }

    void reviewOffline(String text,String other){
        Command cmd=other==null?Command.parse(text):Command.consensus(text,other);
        if(cmd.kind==Command.Kind.CANCEL){dismiss();return;}
        String suggestion=cmd.kind!=Command.Kind.UNKNOWN || other==null?text:Command.review(text,other);
        if(suggestion==null && Command.canCompare(text,other)){
            compare(text,other,-1);
            return;
        }
        // Endpoint probability describes a pause, not transcription accuracy.
        // Always require Send even for a syntactically valid offline result.
        clearComparison();
        input.setText(suggestion==null?"":suggestion);
        input.setSelection(input.length());
        typing(true);
        message(suggestion==null?"Readings disagree. Type your command.":"Review, then tap Send.");
    }

    private void listenOffline(int token){
        message("Preparing offline speech…");
        orb.state(HableOrb.State.THINKING);
        offline=new TinyVoice(host,p.engine,new TinyVoice.Listener(){
            private boolean active(){return isShowing() && token==turn && offline!=null && !Hable.blocked(host);}
            public void ready(){
                if(active()){
                    message("Listening");
                    orb.state(HableOrb.State.LISTENING);
                    orb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
            public void level(float value){if(active()){orb.signal(value);light.signal(value);}}
            public void partial(String value){if(active())caption(value);}
            public void working(){if(active()){message("Checking your words…");orb.state(HableOrb.State.THINKING);}}
            public void error(String reason){if(active())failure(reason);}
            public void result(String text,String other){
                if(!active())return;
                cancelTurn();
                if(!Objects.equals(target,Hable.session(host)) || !permitted() || JoyrideAccess.sharing(host)){
                    failure("The player or microphone changed. Try again.");return;
                }
                reviewOffline(text,other);
            }
        });
        main.postDelayed(timeout,14500);
        offline.start();
    }

    void startVoice(boolean auto){
        light.setVisibility(View.VISIBLE);
        if(JoyrideAccess.sharing(host)){failure("Stop Joyride to use voice. You can still type.");return;}
        if(!isShowing() || !p.voice || !permitted()) {failure("Enable voice in Hable settings");return;}
        cancelTurn();begin();typing(false);transcript.setText("");
        int token=turn;
        if(p.engine!=0){listenOffline(token);return;}
        try{
            boolean local=Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(host);
            if(!local && (!p.system || auto)){
                failure(p.system?"Double-tap with two fingers for system speech":"No offline recognizer. Tap the orb to type.");
                if(auto) main.postDelayed(close,3000);
                return;
            }
            recognition=local?SpeechRecognizer.createOnDeviceSpeechRecognizer(host):SpeechRecognizer.createSpeechRecognizer(host);
            message(local?"Starting on device…":"Starting system speech…");
            orb.state(HableOrb.State.THINKING);
            recognition.setRecognitionListener(new RecognitionListener(){
                private boolean active(){return isShowing() && token==turn && recognition!=null;}
                @Override public void onReadyForSpeech(Bundle p){if(active()){message(local?"Listening":"Listening · System");orb.state(HableOrb.State.LISTENING);}}
                @Override public void onBeginningOfSpeech(){}
                @Override public void onRmsChanged(float n){if(active()){float level=HableOrb.rms(n);orb.signal(level);light.signal(level);}}
                @Override public void onBufferReceived(byte[] b){}
                @Override public void onEndOfSpeech(){if(active()){message("Processing…");orb.state(HableOrb.State.THINKING);}}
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
        if(results==null || results.isEmpty())return "";
        String text=results.get(0);
        // Never execute a truncated command or attach an unbounded caption.
        return text!=null && text.length()<=160 ? text : "";
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus && (status.isClickable() || speech!=null || recognition!=null || offline!=null || awaiting!=null)) {cancelTurn();status.setText("Stopped");main.postDelayed(close,650);}
    }
    @Override protected void onStop(){cancelTurn();super.onStop();}
}
