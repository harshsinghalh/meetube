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
import com.newtube.mobile.cinema.Cinema;
import java.util.Objects;

/** Scoped to the active app window. No accessibility service, system overlay, or screen sharing. */
public final class Hable implements Application.ActivityLifecycleCallbacks {
    public interface Ott { String command(Activity owner,String action,int amount,String language); }
    public static Ott ott;
    private static Hable instance;
    private Dock dock;

    public static void install(Application app) {
        if(instance!=null) return;
        instance=new Hable();
        app.registerActivityLifecycleCallbacks(instance);
    }
    public static void lockChanged(Activity a) {
        if(instance!=null && instance.dock!=null && instance.dock.a==a) instance.dock.update();
    }
    @Override public void onActivityResumed(Activity a) {
        if(dock!=null){ dock.close(); dock=null; }
        if (!(a instanceof MobilePlaybackActivity || a instanceof MeeTuneActivity ||
              a instanceof MobileBrowseActivity || a instanceof MobileSettingsActivity ||
              a instanceof MobileSearchActivity || (ott!=null && a.getClass().getName().equals("com.euthopiar.MainActivity")))) return;
        if(a.getWindow().getDecorView() instanceof FrameLayout)
            dock=new Dock(a,(FrameLayout)a.getWindow().getDecorView());
    }
    @Override public void onActivityPaused(Activity a) {
        if(dock!=null && dock.a==a){ dock.close(); dock=null; }
    }
    @Override public void onActivityDestroyed(Activity a){onActivityPaused(a);}
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}

    static boolean blocked(Activity a){
        return a.isFinishing() || a.isDestroyed() ||
                (Build.VERSION.SDK_INT>=24 && a.isInPictureInPictureMode()) ||
                a.getSystemService(KeyguardManager.class).isKeyguardLocked() ||
                a instanceof MobilePlaybackActivity && ((MobilePlaybackActivity)a).hableLocked() ||
                ott!=null && "Locked".equals(ott.command(a,"LOCK",0,""));
    }
    static String session(Activity a) {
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
        if(ott!=null){
            String reply=ott.command(a,cmd.kind.name(),cmd.amount,cmd.text);
            if(reply!=null) return reply;
            if(cmd.kind==Command.Kind.SETTINGS || cmd.kind==Command.Kind.STUDIO){
                a.startActivity(new Intent().setClassName(a,"com.euthopiar.StudioActivity"));
                return "My OTT settings";
            }
            return "Use the My OTT player controls";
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
        WakeRecorder mic;
        boolean closed,unavailable;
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
                if(!p.show)return;
                profile=p;
                root.getViewTreeObserver().addOnWindowFocusChangeListener(this);
                update();
            });
        }
        void update(){
            root.removeCallbacks(check);
            if(closed || profile==null) return;
            boolean blocked=blocked(a);
            if(blocked && panel!=null) panel.dismiss();
            boolean visible=!blocked && panel==null && a.hasWindowFocus();
            if(visible && profile.wake && !unavailable) {
                if(mic==null){root.removeCallbacks(arm);root.postDelayed(arm,400);}
            } else stop();
            if((ott!=null && panel!=null) || profile.wake) root.postDelayed(check,850);
        }
        void stop(){
            root.removeCallbacks(arm);
            if(mic!=null){mic.stop();mic=null;}
        }
        void listen(){
            if(closed || panel!=null || !profile.wake || blocked(a) || !a.hasWindowFocus() || mic!=null ||
               a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) return;
            mic=new WakeRecorder(a,profile.samples,new WakeRecorder.Result(){
                public void level(float value){}
                public void finished(float[][] sample,String error){
                    mic=null;stop();
                    if(closed || !a.hasWindowFocus() || blocked(a))return;
                    if(error!=null){unavailable=true;Toast.makeText(a,error,Toast.LENGTH_SHORT).show();return;}
                    open(true);
                }
            });
        }
        void open(boolean auto){
            if(closed || panel!=null || profile==null || !a.hasWindowFocus() || blocked(a)) return;
            stop();
            panel=new HablePanel(a,profile);
            panel.setOnDismissListener(d->{panel=null;update();});
            panel.show();
            if(profile.voice) panel.startVoice(auto);
            com.newtube.mobile.ui.common.Prism.pulseAll();
        }
        @Override public void onWindowFocusChanged(boolean focus){update();}
        void close(){
            closed=true;stop();
            if(a.getWindow().getCallback()==touch)a.getWindow().setCallback(original);
            root.removeCallbacks(check);
            if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
            if(panel!=null) panel.dismiss();
        }
    }
}
