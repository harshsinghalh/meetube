package com.newtube.mobile.meesave;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** Non-exported, user-initiated dataSync service. No sticky restart, watchdog or
 * URL-bearing intents. An OS timeout pauses the queue until a new user action. */
@RequiresApi(29)
public final class MeeSaveService extends Service implements MeeSave.Foreground {
    private static final String CHANNEL = "meesave.transfers";
    private static final int NOTIFICATION = 0x4d5356;
    private static final String CANCEL = "meesave.cancel";
    private volatile boolean stopped;

    @Override public void onCreate() {
        super.onCreate();
        com.newtube.mobile.MediaWorkload.transferStarted();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT < 29 || !MeeSave.available(this)) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        MeeSave queue = MeeSave.instance(this);
        String cancel = intent == null ? null : intent.getStringExtra(CANCEL);
        try {
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"MeeSave downloads",
                    NotificationManager.IMPORTANCE_LOW));
            startForeground(NOTIFICATION,notification(null,MeeSave.State.QUEUED,0,-1),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            stopped = false;
            queue.attach(this,startId,cancel);
        } catch (RuntimeException denied) {
            stopped = true;
            queue.detached(this,true);
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    private Notification notification(String id, MeeSave.State stage, long bytes, long total) {
        PendingIntent open = PendingIntent.getActivity(this,0,
                new Intent(this,MeeSaveActivity.class).putExtra("meesave.page",1).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String label = switch (stage) {
            case DOWNLOADING -> "Downloading";
            case PROCESSING -> "Preparing media";
            case VERIFYING -> "Verifying and saving";
            default -> "Checking download";
        };
        boolean determinate = stage == MeeSave.State.DOWNLOADING && total > 0;
        int percent = determinate ? (int)Math.min(100,bytes*100/total) : 0;
        Notification.Builder builder = new Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_downloads_fill)
                .setContentTitle("MeeSave")
                .setContentText(determinate ? label+" · "+percent+"%" : label)
                .setProgress(100,percent,!determinate)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
        if (id != null) {
            Intent stop = new Intent(this,MeeSaveService.class)
                    .setData(Uri.parse("meesave:cancel/"+id)).putExtra(CANCEL,id);
            PendingIntent action = PendingIntent.getService(this,0,stop,PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(new Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this,R.drawable.ic_sheet_close),
                    "Cancel",action).build());
        }
        return builder.build();
    }

    @Override public void progress(String id, MeeSave.State stage, long bytes, long total) {
        if (stopped) return;
        try {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager.areNotificationsEnabled())
                manager.notify(NOTIFICATION,notification(id,stage,bytes,total));
        } catch (RuntimeException ignored) {
            // The ongoing foreground service remains visible in the system task manager.
        }
    }

    @Override public void finish(int token) { stopSelfResult(token); }

    @Override public void onTimeout(int startId, int type) {
        stopped = true;
        MeeSave.instance(this).detached(this,false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() {
        com.newtube.mobile.MediaWorkload.transferStopped();
        stopped = true;
        if (Build.VERSION.SDK_INT >= 29) MeeSave.instance(this).detached(this,false);
        super.onDestroy();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
}
