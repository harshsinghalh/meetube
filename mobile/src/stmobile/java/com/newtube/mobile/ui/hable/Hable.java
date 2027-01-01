package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import com.newtube.mobile.ui.playback.MobilePlaybackActivity;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;
import com.newtube.mobile.ui.browse.MobileBrowseActivity;
import com.newtube.mobile.ui.meetune.MeeTune;
import com.newtube.mobile.ui.meetune.MeeTuneActivity;
import com.newtube.mobile.ui.search.MobileSearchActivity;
import com.newtube.mobile.ui.settings.MobileSettingsActivity;
import com.newtube.mobile.ott.MyOttActivity;
import com.newtube.mobile.ott.OttPlayer;
import com.newtube.mobile.cinema.Cinema;
import java.util.Objects;

/** The active app window owns foreground input, including when My OTT runs in its own process. */
public final class Hable implements Application.ActivityLifecycleCallbacks {
    public interface Ott { String command(Activity owner,String action,int amount,String language); }
    public static Ott ott;
    private static Hable instance;
    private Dock dock;
    private HableService.Lease lease;
    private Activity resumed;
    private int generation;
    static final String MUTED="com.newtube.mobile.hable.MUTED";

    private final BroadcastReceiver stopReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            generation++;
            if(lease!=null){lease.close();lease=null;}
            if(dock!=null){
                dock.stop();dock.unpark();
                if(dock.profile!=null){
                    dock.profile.wake=false;
                    dock.profile.background=false;
                }
                if(dock.panel!=null)dock.panel.dismiss();
            }
            if(resumed instanceof HableSettings settings)settings.disarm();
        }
    };

    /** A small, static glass lens. The 48dp target is larger than the visible icon. */
    public static View shortcut(Activity a) {
        HableViews ui=new HableViews(a);
        FrameLayout hit=new FrameLayout(a);
        hit.setMinimumWidth(ui.dp(48));hit.setMinimumHeight(ui.dp(48));
        FrameLayout lens=new FrameLayout(a);
        lens.setBackground(com.newtube.mobile.ui.common.LensSurface.panel(lens,20));
        HableOrb mark=new HableOrb(a);
        mark.style(0,false,HableOrb.HALO);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        lens.addView(mark,new FrameLayout.LayoutParams(ui.dp(36),ui.dp(36),Gravity.CENTER));
        hit.addView(lens,new FrameLayout.LayoutParams(ui.dp(39),ui.dp(39),Gravity.CENTER));
        boolean joyride = JoyrideAccess.supported();
        hit.setContentDescription(joyride ? "Ask Hable with Joyride" : "Ask Hable");
        hit.setFilterTouchesWhenObscured(true);
        hit.setFocusable(true);
        hit.setForeground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x55c4ddff),null,null));
        hit.setOnClickListener(v -> {
            if (!joyride || !JoyrideAccess.open(a, true)) activate(a);
        });
        hit.setOnLongClickListener(v -> {
            if (joyride) activate(a);
            else if (!blocked(a)) HableSettings.open(a);
            return true;
        });
        hit.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(v,info);
                info.setClassName(android.widget.Button.class.getName());
                if (joyride) {
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, "Review screen sharing"));
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                            android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK, "Open local Hable"));
                }
            }
        });
        if (com.newtube.mobile.Profiles.isKids()) hit.setVisibility(View.GONE);
        return hit;
    }
    public static void activate(Activity a){
        if(blocked(a))return;
        Dock d=instance==null?null:instance.dock;
        if(d!=null && d.a==a && !d.closed){
            if(d.profile==null)d.pending=true;
            else if(!d.profile.show)HableSettings.open(a);
            else d.open(false);
        }
    }

    public static void install(Application app) {
        if(instance!=null) return;
        instance=new Hable();
        app.registerActivityLifecycleCallbacks(instance);
        androidx.core.content.ContextCompat.registerReceiver(app,instance.stopReceiver,
            new IntentFilter(MUTED),androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
    }
    public static void lockChanged(Activity a) {
        if(instance!=null && instance.dock!=null && instance.dock.a==a) instance.dock.update();
    }
    private static java.lang.ref.WeakReference<Activity> localTarget;
    private static long localDeadline;

    static void returnFromJoyride(Activity a) {
        if (instance==null || blocked(a)) return;
        if (a instanceof HableSettings) {
            a.startActivity(new Intent(a,HableEntry.class).putExtra("lighting.type",true));
            return;
        }
        localTarget=new java.lang.ref.WeakReference<>(a);
        localDeadline=SystemClock.elapsedRealtime()+5000;
        if(instance.dock!=null && instance.dock.a==a) instance.dock.update();
    }

    @Override public void onActivityResumed(Activity a) {
        if(dock!=null){ dock.close(); dock=null; }
        if(lease!=null){lease.close();lease=null;}
        resumed=a;
        int ticket=++generation;
        if(com.newtube.mobile.Profiles.isKids() || JoyrideAccess.ACTIVITY.equals(a.getClass().getName())){
            if(a instanceof HableEntry) a.finish();
            HableService.stop(a);
            return;
        }
        if(a instanceof HableSettings)return;
        Profile.load(a,p->{
            if(ticket==generation && resumed==a && !a.isFinishing() && !a.isDestroyed() && p.background)
                lease=HableService.hold(a);
        });
        if (!(a instanceof HableEntry || a instanceof OttPlayer || a instanceof MobilePlaybackActivity || a instanceof MeeTuneActivity ||
              a instanceof MobileBrowseActivity || a instanceof MobileSettingsActivity ||
              a instanceof MobileSearchActivity || (ott!=null && a.getClass().getName().equals("com.euthopiar.MainActivity")))) return;
        if(a.getWindow().getDecorView() instanceof FrameLayout)
            dock=new Dock(a,(FrameLayout)a.getWindow().getDecorView());
        if(a instanceof HableEntry && dock!=null)dock.pending=true;
    }
    @Override public void onActivityPaused(Activity a) {
        if(dock!=null && dock.a==a){ dock.close(); dock=null; }
        if(resumed==a){
            resumed=null;
            if(lease!=null){lease.close();lease=null;}
        }
    }
    @Override public void onActivityDestroyed(Activity a){onActivityPaused(a);}
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}

    static boolean blocked(Activity a){
        return a.isFinishing() || a.isDestroyed() || com.newtube.mobile.Profiles.isKids() ||
                com.newtube.mobile.Profiles.needsUnlock(a) ||
                (Build.VERSION.SDK_INT>=24 && a.isInPictureInPictureMode()) ||
                a.getSystemService(KeyguardManager.class).isKeyguardLocked() ||
                a instanceof OttPlayer player && player.hableSession()==null ||
                a instanceof MobilePlaybackActivity && ((MobilePlaybackActivity)a).hableLocked() ||
                ott!=null && "Locked".equals(ott.command(a,"LOCK",0,""));
    }
    static String session(Activity a) {
        if(a instanceof OttPlayer player)return player.hableSession();
        if(ott!=null) return ott.command(a,"SESSION",0,"");
        if(a instanceof MeeTuneActivity) {
            String active=((MeeTuneActivity)a).hableSession();
            if(active!=null) return active;
        }
        var video=a instanceof MobilePlaybackActivity?((MobilePlaybackActivity)a).getVideo():MiniPlayerBridge.getVideo();
        return video==null ? null : System.identityHashCode(video)+"/"+video.videoId;
    }
    static String run(Activity a, Command cmd,String expected){
        if(blocked(a) || !Objects.equals(session(a),expected)) return "Screen changed. Try again.";
        if(cmd.kind==Command.Kind.JOYRIDE)
            return JoyrideAccess.open(a) ? "Opening Joyride" : "Unavailable. Joyride needs Android 13 or later on ARM.";
        if(ott!=null || a instanceof OttPlayer) {
            // Use the host activity in its own process. Do not initialize
            // MeeTune playback or read its preferences in the OTT process.
            if(cmd.kind==Command.Kind.TUNES || cmd.kind==Command.Kind.AETHER) {
                Intent intent=new Intent(a,MeeTuneActivity.class);
                if(cmd.kind==Command.Kind.AETHER) intent.putExtra("lighting.mode",true);
                a.startActivity(intent);
                return cmd.kind==Command.Kind.AETHER?"Opening AETHER":"Opening MeeTune";
            }
        }
        if(a instanceof OttPlayer player)return player.hableCommand(cmd);
        if(ott!=null){
            String reply=ott.command(a,cmd.kind.name(),cmd.amount,cmd.text);
            if(reply!=null) return reply;
            if(cmd.kind==Command.Kind.SETTINGS || cmd.kind==Command.Kind.STUDIO){
                a.startActivity(new Intent().setClassName(a,"com.euthopiar.StudioActivity"));
                return "My OTT settings";
            }
            return "Use the My OTT player controls";
        }
        if(cmd.kind==Command.Kind.LYRIC_STYLE){
            com.newtube.mobile.ui.meetune.LyricsStudio.show(a,null);
            return "Lyrics studio";
        }
        if(a instanceof MeeTuneActivity){
            String answer=((MeeTuneActivity)a).hableCommand(cmd);
            if(answer!=null) return answer;
        }
        if(a instanceof MobilePlaybackActivity){
            String answer=((MobilePlaybackActivity)a).hableCommand(cmd);
            if(answer!=null) return answer;
        } else {
            String answer=MiniPlayerBridge.hableCommand(cmd);
            if(answer!=null) return answer;
        }
        switch(cmd.kind){
            case TUNES: MeeTune.open(a); return "Opening MeeTune";
            case AETHER:
                a.startActivity(new Intent(a,MeeTuneActivity.class).putExtra("lighting.mode",true));
                return "Opening AETHER";
            case OTT: MyOttActivity.open(a); return "Opening My OTT";
            case STUDIO: MyOttActivity.studio(a); return "My OTT settings";
            case SETTINGS: a.startActivity(MobileSettingsActivity.intent(a,null)); return "Settings";
            case FIND: case SEARCH:
                com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter.instance(a)
                        .startSearch(cmd.text.isEmpty()?null:cmd.text);
                return "Search";
            case LIGHTS: case SPARKS:
                String key=cmd.kind==Command.Kind.LIGHTS?"edges":"particles";
                boolean on=cmd.amount==1;
                Cinema.prefs(a).edit().putBoolean(key,on).apply();
                return "MeeTube setting "+(on?"on":"off")+". Reopen the video to refresh.";
            default: return "Unavailable on this screen";
        }
    }

    static final class Dock implements ViewTreeObserver.OnWindowFocusChangeListener {
        final Activity a;
        final FrameLayout root;
        final Window.Callback original, touch;
        Profile profile;
        HablePanel panel;
        HableOrb resting;
        WakeRecorder mic;
        boolean closed,pending;
        int failures;
        long retryAfter;
        final Runnable check=this::update;
        final Runnable arm=this::listen;
        Dock(Activity activity, FrameLayout view){
            a=activity;root=view;
            original=a.getWindow().getCallback();
            touch=new androidx.appcompat.view.WindowCallbackWrapper(original){
                final TwoFingerTap taps=new TwoFingerTap(Math.max(ViewConfiguration.get(a).getScaledTouchSlop()*2,12));
                @Override public boolean dispatchTouchEvent(MotionEvent event){
                    if(!closed)com.newtube.mobile.ui.common.Prism.touch(event);
                    if(!closed && profile!=null && profile.show && panel==null && taps.accept(event)
                            && a.hasWindowFocus() && !blocked(a)){
                        MotionEvent cancel=MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        try { super.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
                        root.post(()->open(false));
                        return true;
                    }
                    return super.dispatchTouchEvent(event);
                }
            };
            a.getWindow().setCallback(touch);
            Profile.load(a,p->{
                if(closed)return;
                com.newtube.mobile.ui.common.Prism.configure(p.shimmer);
                profile=p;
                if(!p.show){
                    if(pending)HableSettings.open(a);
                    if(a instanceof HableEntry)a.finish();
                    return;
                }
                root.getViewTreeObserver().addOnWindowFocusChangeListener(this);
                update();
            });
        }
        void update(){
            root.removeCallbacks(check);
            if(closed || profile==null || !profile.show) return;
            boolean blocked=blocked(a);
            if(blocked && panel!=null) panel.dismiss();
            if(resting!=null && (blocked || videoScreen()))unpark();
            boolean visible=!blocked && panel==null && a.hasWindowFocus();
            if(visible && ((localTarget!=null && localTarget.get()==a && SystemClock.elapsedRealtime()<localDeadline)
                    || (pending && a instanceof HableEntry && a.getIntent().getBooleanExtra("lighting.type",false)))){
                localTarget=null;
                pending=false;
                a.getIntent().removeExtra("lighting.type");
                open(false,true);
                return;
            }
            if(visible && pending){
                pending=false;
                open(false);
                return;
            }
            if(visible && profile.wake && SystemClock.elapsedRealtime()>=retryAfter) {
                if(mic==null){root.removeCallbacks(arm);root.postDelayed(arm,400);}
            } else stop();
            if((ott!=null && (panel!=null || resting!=null)) || profile.wake) root.postDelayed(check,850);
        }
        void stop(){
            root.removeCallbacks(arm);
            if(mic!=null){mic.stop();mic=null;}
        }
        void listen(){
            if(closed || panel!=null || !profile.wake || blocked(a) || !a.hasWindowFocus() || mic!=null ||
               a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) return;
            if(Profile.muted(a)){profile.wake=false;return;}
            if(JoyrideAccess.sharing(a)){retryAfter=SystemClock.elapsedRealtime()+4000;return;}
            mic=new WakeRecorder(a,profile.samples,profile.hey,new WakeRecorder.Result(){
                public void level(float value){}
                public void finished(float[][] sample,String error){
                    mic=null;stop();
                    if(closed || !a.hasWindowFocus() || blocked(a))return;
                    if(error!=null){
                        if(++failures==2)Toast.makeText(a,error,Toast.LENGTH_SHORT).show();
                        retryAfter=SystemClock.elapsedRealtime()+Math.min(15000,400L<<Math.min(failures,5));
                        update();return;
                    }
                    if(Profile.muted(a)){profile.wake=false;return;}
            if(JoyrideAccess.sharing(a)){retryAfter=SystemClock.elapsedRealtime()+4000;return;}
                    failures=0;
                    open(true);
                }
            });
        }
        private boolean videoScreen(){
            return a instanceof MobilePlaybackActivity || a instanceof OttPlayer ||
                (ott!=null && ott.command(a,"SESSION",0,"")!=null);
        }

        // No dialog, focus lease or global overlay while resting. Only this small
        // in-app target handles gestures. Leave playback and other apps clear.
        void park(){
            if(closed || blocked(a) || videoScreen() || resting!=null || panel!=null ||
                    profile==null || !profile.show || profile.design!=HableOrb.UNIVERSE || !profile.keepOrb)return;
            HableViews ui=new HableViews(a);
            resting=new HableOrb(a);
            resting.style(profile.palette,profile.motion,profile.design);
            resting.universe(profile);
            resting.setContentDescription("Ask Hable. Hold to dismiss");
            resting.setFocusable(true);
            resting.setOnClickListener(v->open(false));
            resting.setOnLongClickListener(v->{unpark();return true;});
            int side=ui.dp(52+profile.size*6);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(side,side,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            resting.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(resting==v)placeResting();
            });
            root.addView(resting,lp);
            placeResting();
        }
        void placeResting(){
            if(resting==null)return;
            int side=resting.getLayoutParams().height;
            resting.setTranslationY(HablePanel.center(root.getWidth(),root.getHeight(),side,profile.vertical)-side/2f);
        }
        void unpark(){
            if(resting!=null){root.removeView(resting);resting=null;}
        }
        void open(boolean auto){open(auto,false);}
        void open(boolean auto,boolean type){
            if(closed || panel!=null || profile==null || !a.hasWindowFocus() || blocked(a)) return;
            stop();
            unpark();
            panel=new HablePanel(a,profile);
            panel.setOnDismissListener(d->{
                boolean park=panel.parkAfterDismissal();
                panel=null;
                if(a instanceof HableEntry){a.finish();return;}
                if(park)park();
                update();
            });
            panel.show();
            if(type) panel.openEditor();
            else if(profile.voice) panel.startVoice(auto);
            com.newtube.mobile.ui.common.Prism.pulseAll();
        }
        @Override public void onWindowFocusChanged(boolean focus){update();}
        void close(){
            closed=true;stop();unpark();
            if(a.getWindow().getCallback()==touch)a.getWindow().setCallback(original);
            root.removeCallbacks(check);
            if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
            if(panel!=null) panel.dismiss();
        }
    }
}
