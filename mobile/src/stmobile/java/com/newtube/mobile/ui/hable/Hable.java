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

    static final class Dock implements ViewTreeObserver.OnWindowFocusChangeListener,View.OnLayoutChangeListener {
        final Activity a;
        final FrameLayout root;
        final FrameLayout hit;
        final HableViews ui;
        final HableOrb orb;
        Profile profile;
        HablePanel panel;
        WakeRecorder mic;
        boolean closed,unavailable;
        int top=-1;
        final Runnable check=this::update;
        final Runnable arm=this::listen;
        Dock(Activity activity, FrameLayout view){
            a=activity;root=view;ui=new HableViews(a);
            hit=new FrameLayout(a);
            hit.setFocusable(true);
            hit.setContentDescription("Hable");
            hit.setOnClickListener(v->open(false));
            hit.setOnLongClickListener(v->{HableSettings.open(a);return true;});
            orb=new HableOrb(a);
            hit.setVisibility(View.GONE);
            Profile.load(a,p->{
                if(closed || !p.show) return;
                profile=p;
                int size=ui.dp(36+6*p.size);
                hit.addView(orb,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
                orb.style(p.palette,p.motion);
                root.addView(hit,new FrameLayout.LayoutParams(ui.dp(48),ui.dp(48),Gravity.TOP|Gravity.LEFT));
                root.addOnLayoutChangeListener(this);
                root.getViewTreeObserver().addOnWindowFocusChangeListener(this);
                hit.setOnTouchListener(new View.OnTouchListener(){
                    float x,y;
                    boolean dragging;
                    @Override public boolean onTouch(View v,MotionEvent e){
                        switch(e.getActionMasked()){
                            case MotionEvent.ACTION_DOWN:
                                x=e.getRawX();y=e.getRawY();dragging=false;break;
                            case MotionEvent.ACTION_MOVE:
                                if(Math.hypot(e.getRawX()-x,e.getRawY()-y)>ui.dp(9)) {
                                    dragging=true;v.cancelLongPress();v.setPressed(false);
                                }
                                if(dragging){
                                    top=Math.round(e.getRawY())-ui.dp(24);
                                    position(e.getRawX()<root.getWidth()/2f);
                                    return true;
                                }
                                break;
                            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                                if(dragging){v.setPressed(false);return true;}
                        }
                        return false;
                    }
                });
                position(p.left);update();
            });
        }
        void position(boolean left){
            if(hit.getParent()==null) return;
            WindowInsets in=root.getRootWindowInsets();
            int padding=ui.dp(6);
            int l=padding,r=padding,t=ui.dp(52),b=ui.dp(78);
            if(in!=null){
                l+=in.getSystemWindowInsetLeft();r+=in.getSystemWindowInsetRight();
                t+=in.getSystemWindowInsetTop();b+=in.getSystemWindowInsetBottom();
            }
            int high=Math.max(0,root.getHeight()-ui.dp(48)-b);
            t=Math.min(high,t);
            int y=top<0?(int)(root.getHeight()*profile.vertical)-ui.dp(24):top;
            hit.setTranslationX(left?l:Math.max(l,root.getWidth()-r-ui.dp(48)));
            hit.setTranslationY(Math.max(t,Math.min(y,high)));
        }
        @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
            if(r-l!=or-ol || b-t!=ob-ot) {top=-1;position(profile.left);}
        }
        void update(){
            root.removeCallbacks(check);
            if(closed || profile==null) return;
            boolean blocked=blocked(a);
            if(blocked && panel!=null) panel.dismiss();
            boolean visible=!blocked && panel==null && a.hasWindowFocus();
            hit.setVisibility(visible?View.VISIBLE:View.GONE);
            if(visible && profile.wake && !unavailable) {
                if(mic==null){root.removeCallbacks(arm);root.postDelayed(arm,400);}
            } else stop();
            if(ott!=null || profile.wake || blocked) root.postDelayed(check,850);
        }
        void stop(){
            root.removeCallbacks(arm);
            if(mic!=null){mic.stop();mic=null;}
            orb.armed(false);
            hit.setContentDescription("Hable");
        }
        void listen(){
            if(closed || panel!=null || !profile.wake || blocked(a) || !a.hasWindowFocus() || mic!=null ||
               a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) return;
            orb.armed(true);
            hit.setContentDescription("Hable · Wake word on");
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
            if(closed || panel!=null || profile==null || blocked(a)) return;
            stop();
            hit.setVisibility(View.GONE);
            panel=new HablePanel(a,profile);
            panel.setOnDismissListener(d->{panel=null;update();});
            panel.show();
            if(auto) panel.startVoice(true);
        }
        @Override public void onWindowFocusChanged(boolean focus){update();}
        void close(){
            closed=true;stop();
            root.removeCallbacks(check);
            root.removeOnLayoutChangeListener(this);
            if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
            if(panel!=null) panel.dismiss();
            if(hit.getParent()==root)root.removeView(hit);
        }
    }
}
