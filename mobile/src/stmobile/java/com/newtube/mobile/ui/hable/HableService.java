package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.ContextCompat;

/** Opt-in local wake detection on an unlocked phone. No boot receiver or silent restart.
 * Visible windows, including the separate My OTT process, take precedence via a binding.
 * Bind/unbind is reference-counted by the OS, including on client process death. */
public final class HableService extends Service {
    private static final String CHANNEL="hable_listening", HIT="hable_wake", STOP="stop";
    private static final int ACTIVE=43180, REQUEST=43181;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final IBinder token=new Binder();
    private WakeRecorder mic;
    private HomeLens lens;
    private boolean bound,started,registered;
    private int revision,errors;
    private final Runnable arm=this::listen;
    private final BroadcastReceiver display=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(!started)return;
            // Re-read the effective grants. An unrelated notification channel
            // changing must neither interrupt speech nor restart the recorder.
            if(!permitted(HableService.this,true)){halt();return;}
            String action=intent.getAction();
            if(Intent.ACTION_SCREEN_OFF.equals(action) || Intent.ACTION_SCREEN_ON.equals(action)
                    || Intent.ACTION_USER_PRESENT.equals(action)){
                release();
                schedule(600);
            }
        }
    };

    static boolean permitted(Context c){
        return permitted(c,false);
    }
    private static boolean permitted(Context c,boolean requireChannel){
        if(com.newtube.mobile.Profiles.hidesBackgroundWork() || com.newtube.mobile.Profiles.needsUnlock(c))return false;
        if(Build.VERSION.SDK_INT<26 || c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED ||
                (Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))
            return false;
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager==null || !manager.areNotificationsEnabled())return false;
        // A first launch creates this channel in onStartCommand. Once running,
        // the Stop action must have an enabled channel throughout the session.
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return channel==null ? !requireChannel : channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static boolean unlocked(Context c){
        return c.getSystemService(PowerManager.class).isInteractive() &&
                !c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    static void stop(Context c){
        c.stopService(new Intent(c,HableService.class));
    }

    /** Start only during a visible activity, while microphone permission is in use. */
    static Lease hold(Activity activity){
        if(!permitted(activity) || Profile.muted(activity) || JoyrideAccess.sharing(activity))return null;
        Intent service=new Intent(activity,HableService.class);
        Lease lease=new Lease(activity);
        try {
            if(!activity.bindService(service,lease,BIND_AUTO_CREATE))return null;
            ContextCompat.startForegroundService(activity,service);
            return lease;
        }catch(RuntimeException e){
            lease.close();
            Toast.makeText(activity,"Background listening unavailable. Use the player button.",Toast.LENGTH_SHORT).show();
            return null;
        }
    }
    static final class Lease implements ServiceConnection{
        private Activity owner;
        Lease(Activity activity){owner=activity;}
        @Override public void onServiceConnected(ComponentName n,IBinder binder){}
        @Override public void onServiceDisconnected(ComponentName n){}
        void close(){
            if(owner==null)return;
            try{owner.unbindService(this);}catch(IllegalArgumentException ignored){}
            owner=null;
        }
    }
    @Override public IBinder onBind(Intent i){bound=true;release();return token;}
    @Override public boolean onUnbind(Intent i){bound=false;schedule(750);return true;}
    @Override public void onRebind(Intent i){bound=true;release();}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(Build.VERSION.SDK_INT<26 || i==null || STOP.equals(i.getAction()) || !permitted(this) || Profile.muted(this)){
            if(i!=null && STOP.equals(i.getAction()))Profile.mute(this);
            halt();
            return START_NOT_STICKY;
        }
        try {
            NotificationManager manager=getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Hable listening",NotificationManager.IMPORTANCE_LOW));
            manager.createNotificationChannel(new NotificationChannel(HIT,"Hable wake phrase",NotificationManager.IMPORTANCE_HIGH));
            if(!permitted(this,true)){
                halt();return START_NOT_STICKY;
            }
            Notification status=notification(false);
            if(Build.VERSION.SDK_INT>=30)startForeground(ACTIVE,status,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(ACTIVE,status);
            started=true;
            if(!registered){
                IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
                filter.addAction(Intent.ACTION_SCREEN_ON);
                filter.addAction(Intent.ACTION_USER_PRESENT);
                if(Build.VERSION.SDK_INT>=28){
                    filter.addAction(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED);
                    filter.addAction(NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED);
                }
                ContextCompat.registerReceiver(this,display,filter,ContextCompat.RECEIVER_NOT_EXPORTED);
                registered=true;
            }
            schedule(800);
        }catch(RuntimeException unavailable){
            halt();
            Toast.makeText(this,"Android stopped background listening. Open Hable settings.",Toast.LENGTH_SHORT).show();
        }
        return START_NOT_STICKY;
    }
    private Notification notification(boolean wake){
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        Intent tap=wake?HableEntry.intent(this):new Intent(this,HableSettings.class);
        PendingIntent open=PendingIntent.getActivity(this,wake?2:1,tap,flags);
        PendingIntent stop=PendingIntent.getService(this,3,new Intent(this,HableService.class).setAction(STOP),flags);
        Notification.Builder b=new Notification.Builder(this,wake?HIT:CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentTitle(wake?"Hable is ready":"Hable wake detection")
                .setContentText(wake?"Tap to give a command":"On-device microphone access · Tap for settings")
                .setContentIntent(open).setOnlyAlertOnce(!wake).setOngoing(!wake)
                .addAction(new Notification.Action.Builder(null,"Stop listening",stop).build());
        if(wake)b.setTimeoutAfter(12000).setAutoCancel(true);
        return b.build();
    }

    private void release(){
        revision++;
        handler.removeCallbacksAndMessages(null);
        if(mic!=null){mic.stop();mic=null;}
        if(lens!=null){lens.close();lens=null;}
        getSystemService(NotificationManager.class).cancel(REQUEST);
    }
    private void schedule(long delay){
        handler.removeCallbacks(arm);
        if(started && !bound && mic==null && lens==null && unlocked(this))
            handler.postDelayed(arm,delay);
    }
    private void listen(){
        int ticket=++revision;
        Profile.load(this,p->{
            if(ticket!=revision || bound || !started)return;
            if(!p.background || !p.wake || !permitted(this,true) || JoyrideAccess.sharing(this)){halt();return;}
            if(!unlocked(this))return;
            mic=new WakeRecorder(this,p.samples,p.hey,new WakeRecorder.Result(){
                public void level(float ignored){}
                public void finished(float[][] sample,String error){
                    if(revision!=ticket)return;
                    mic=null;
                    if(!started || bound || !unlocked(HableService.this))return;
                    if(!permitted(HableService.this,true) || Profile.muted(HableService.this)){halt();return;}
                    if(error!=null || sample==null){
                        schedule(Math.min(15000,500L<<Math.min(5,++errors)));return;
                    }
                    errors=0;
                    if(Settings.canDrawOverlays(HableService.this)){
                        lens=new HomeLens(HableService.this,p,()->{
                            if(ticket!=revision)return;
                            release();schedule(950);
                        });
                        if(lens.show())return;
                        lens.close();lens=null;
                    }
                    getSystemService(NotificationManager.class).notify(REQUEST,notification(true));
                    schedule(3200);
                }
            });
        });
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(lens!=null){release();schedule(650);}
    }
    private void halt(){
        started=false;release();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        started=false;release();
        if(registered)unregisterReceiver(display);
        super.onDestroy();
    }
}
