package com.newtube.mobile.ui.hable;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.view.WindowManager;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowAudioRecord;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Synthetic PCM exercises the detector. No microphone, real voice or network is used. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@LooperMode(LooperMode.Mode.PAUSED)
public class HableWakeTest {
    private final Application app = RuntimeEnvironment.getApplication();

    private Profile reload() throws Exception {
        var result = new AtomicReference<Profile>();
        Profile.load(app, result::set);
        // FIFO barrier on the profile writer, including pending mute / rearm changes.
        ExecutorService files = ReflectionHelpers.getStaticField(Profile.class, "FILES");
        files.submit(() -> {}).get(15, TimeUnit.SECONDS);
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(result.get());
        return result.get();
    }

    private static Profile enrolled() {
        var p = new Profile();
        p.voice = p.wake = p.background = p.hey = true;
        p.samples = new float[WakePhrase.EXAMPLES][29][WakePhrase.DIM];
        p.samples[2][28][12] = -.25f;
        return p;
    }

    @Test public void v3RestoresOptInsAndEditingAppearanceDoesNotUnmute() throws Exception {
        var p = enrolled();
        p.design = 2;
        p.edges = false;
        p.shimmer = true;
        p.vertical = .89f;
        p.save(app, true);
        var saved = reload();
        assertTrue(saved.voice && saved.wake && saved.background && saved.hey);
        assertEquals(2, saved.design);
        assertFalse(saved.edges);
        assertTrue(saved.shimmer);
        assertEquals(.89f, saved.vertical, .0001f);
        assertEquals(-.25f, saved.samples[2][28][12], 0f);

        Profile.mute(app);
        saved.design = 1;
        saved.save(app, false);
        var muted = reload();
        assertTrue(Profile.muted(app));
        assertEquals(1, muted.design);
        assertFalse(muted.wake);
        assertFalse(muted.background);
        assertTrue(muted.hey);
        saved.save(app, true);
        assertTrue(reload().background);
        for (int off = 0; off < 4; off++) {
            var incomplete = enrolled();
            if (off == 0) incomplete.show = false;
            if (off == 1) incomplete.voice = false;
            if (off == 2) incomplete.wake = false;
            if (off == 3) incomplete.samples = null;
            incomplete.save(app, false);
            assertFalse(reload().background);
        }
    }

    @Test public void legacyEnrollmentNeverOptsIntoBackgroundOrChangesThePhrase() throws Exception {
        var file = new File(app.getNoBackupFilesDir(), "hable-preferences");
        try (var out = new DataOutputStream(new FileOutputStream(file))) {
            out.writeInt(2);
            for (boolean value : new boolean[]{true, false, true, true, false, false})
                out.writeBoolean(value);
            out.writeByte(2);
            out.writeByte(1);
            out.writeByte(0);
            out.writeFloat(.76f);
            out.writeBoolean(true);
            out.writeBoolean(true);
            WakePhrase.write(out, enrolled().samples);
            out.writeBoolean(true);
        }
        var p = reload();
        assertTrue(p.wake && p.voice && p.shimmer && p.edges);
        assertFalse(p.background);
        assertFalse(p.hey);
        assertEquals(0, p.design);
        assertEquals(.76f, p.vertical, .0001f);
        assertEquals(-.25f, p.samples[2][28][12], 0f);
        p.save(app, false);
        assertFalse(reload().background);
    }

    // Distinct, deterministic test signals simulate two bursts separated by a breath.
    private static short[] pulse(int period) {
        short[] block = new short[WakePhrase.HOP];
        for (int i = 0; i < block.length; i++) block[i] = (short) (i % period == 0 ? 8000 : -300);
        return block;
    }

    private static float[][] segment(int pause) {
        var detector = new Segmenter(true);
        short[] first = pulse(27), second = pulse(11), quiet = new short[WakePhrase.HOP];
        for (int i = 0; i < 12; i++) assertNull(detector.accept(first));
        for (int i = 0; i < pause; i++) assertNull(detector.accept(quiet));
        for (int i = 0; i < 18; i++) assertNull(detector.accept(second));
        for (int i = 0; i < 14; i++) assertNull(detector.accept(quiet));
        var sample = detector.accept(quiet);
        assertNotNull(sample);
        assertEquals(30 + pause, sample.length);
        for (int i = 0; i < 30; i++) assertNull(detector.accept(quiet));
        return sample;
    }

    @Test public void speechStartingImmediatelySurvivesShortPausesAndThenClosesOnce() {
        for (int pause = 0; pause < 15; pause++) segment(pause);
        var examples = new float[][][]{segment(8), segment(10), segment(12)};
        assertTrue(WakePhrase.matches(examples, segment(11)));
        assertFalse(WakePhrase.matches(examples, new float[41][WakePhrase.DIM]));

        var legacy = new Segmenter(false);
        var silence = new short[WakePhrase.HOP];
        var block = pulse(27);
        for (int i = 0; i < WakePhrase.LIMIT; i++) assertNull(legacy.accept(block));
        for (int i = 0; i < 7; i++) assertNull(legacy.accept(silence));
        assertEquals(WakePhrase.LIMIT, legacy.accept(silence).length);
    }

    @Test public void transcriptionAliasesDoNotExpandTheCommandAllowlist() {
        for (String alias : new String[]{"Hey Habble", "hey hubble", "HEY HABLE", "Habble"}) {
            assertEquals(Command.Kind.PAUSE, Command.parse(alias + ", please pause.").kind);
            assertEquals(Command.Kind.STOP, Command.parse(alias + ", stop listening!").kind);
            assertEquals(Command.Kind.UNKNOWN, Command.parse(alias).kind);
            assertEquals(Command.Kind.UNKNOWN, Command.parse(alias + ", play and pause").kind);
            assertEquals(Command.Kind.UNKNOWN, Command.parse(alias + ", open https://example.org").kind);
        }
    }

    @Test @Config(sdk = {30, 34})
    public void foregroundLeaseRequiresMicAndVisibleNotificationsAndClosesIdempotently() throws Exception {
        try (var host = Robolectric.buildActivity(Activity.class).setup()) {
            var activity = host.get();
            var context = shadowOf(app);
            var alerts = shadowOf(activity.getSystemService(NotificationManager.class));
            alerts.setNotificationsEnabled(true);
            context.denyPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
            assertNull(HableService.hold(activity));
            context.grantPermissions(Manifest.permission.RECORD_AUDIO);
            assertEquals(Build.VERSION.SDK_INT < 33, HableService.permitted(activity));
            if (Build.VERSION.SDK_INT >= 33) {
                assertNull(HableService.hold(activity));
                context.grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
            }
            alerts.setNotificationsEnabled(false);
            assertNull(HableService.hold(activity));
            assertNull(context.peekNextStartedService());
            alerts.setNotificationsEnabled(true);
            var lease = HableService.hold(activity);
            assertNotNull(lease);
            // Robolectric 4.16 puts bindService and startForegroundService in
            // the same queue. Verify both before testing a subsequent mute.
            assertEquals(HableService.class.getName(), context.getNextStartedService().getComponent().getClassName());
            assertEquals(HableService.class.getName(), context.getNextStartedService().getComponent().getClassName());
            assertNull(context.peekNextStartedService());
            assertTrue(context.getBoundServiceConnections().contains(lease));
            lease.close();
            lease.close();
            assertFalse(context.getBoundServiceConnections().contains(lease));
            Profile.mute(app);
            reload();
            assertNull(HableService.hold(activity));
            assertNull(context.peekNextStartedService());
        }
    }

    @Test public void blockingStopChannelPreventsStartingTheListener() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        var manager=app.getSystemService(NotificationManager.class);
        shadowOf(manager).setNotificationsEnabled(true);
        assertTrue(HableService.permitted(app));
        manager.createNotificationChannel(new NotificationChannel("hable_listening","Listening",NotificationManager.IMPORTANCE_NONE));
        assertFalse(HableService.permitted(app));
        try(var host=Robolectric.buildActivity(Activity.class).setup()){
            assertNull(HableService.hold(host.get()));
            assertNull(shadowOf(app).peekNextStartedService());
        }
    }

    @Test public void blockingStopChannelWhileRecordingReleasesMicAndCancelsRearm() throws Exception {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        var manager=app.getSystemService(NotificationManager.class);
        shadowOf(manager).setNotificationsEnabled(true);
        enrolled().save(app,true);
        assertTrue(reload().background);
        var controller=Robolectric.buildService(HableService.class).create();
        var service=controller.get();
        shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(service.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        var reading=new CountDownLatch(1);
        var resume=new CountDownLatch(1);
        ShadowAudioRecord.setSourceProvider(record -> new ShadowAudioRecord.AudioRecordSource(){
            @Override public int readInShortArray(short[] dest,int from,int length,boolean blocking){
                reading.countDown();
                try{resume.await(15,TimeUnit.SECONDS);}
                catch(InterruptedException e){Thread.currentThread().interrupt();}
                return -1;
            }
        });
        try {
            service.onStartCommand(new Intent(app,HableService.class),0,1);
            var main=shadowOf(Looper.getMainLooper());
            main.idleFor(850,TimeUnit.MILLISECONDS);
            reload();
            assertTrue(reading.await(15,TimeUnit.SECONDS));
            WakeRecorder recorder=ReflectionHelpers.getField(service,"mic");
            assertNotNull(recorder);
            var change=new Intent(NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
                    .setPackage(app.getPackageName());
            manager.createNotificationChannel(new NotificationChannel("other","Other",NotificationManager.IMPORTANCE_NONE));
            app.sendBroadcast(change);
            main.idle();
            assertSame(recorder,ReflectionHelpers.getField(service,"mic"));
            manager.createNotificationChannel(new NotificationChannel("hable_listening","Listening",NotificationManager.IMPORTANCE_NONE));
            app.sendBroadcast(change);
            main.idle();
            assertTrue(shadowOf(service).isStoppedBySelf());
            assertTrue(shadowOf(service).isForegroundStopped());
            assertEquals(Boolean.TRUE,ReflectionHelpers.getField(recorder,"closed"));
            assertNull(ReflectionHelpers.getField(service,"mic"));
            Handler handler=ReflectionHelpers.getField(service,"handler");
            Runnable arm=ReflectionHelpers.getField(service,"arm");
            assertFalse(handler.hasCallbacks(arm));
        } finally {
            resume.countDown();
            controller.destroy();
            ExecutorService audio=ReflectionHelpers.getStaticField(WakeRecorder.class,"AUDIO");
            audio.submit(()->{}).get(20,TimeUnit.SECONDS);
            ShadowAudioRecord.clearSource();
        }
    }

    @Test public void appNotificationBlockCancelsPendingStart() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        var alerts=shadowOf(app.getSystemService(NotificationManager.class));
        alerts.setNotificationsEnabled(true);
        var controller=Robolectric.buildService(HableService.class).create();
        var service=controller.get();
        shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(service.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        try {
            service.onStartCommand(new Intent(app,HableService.class),0,1);
            Handler handler=ReflectionHelpers.getField(service,"handler");
            Runnable arm=ReflectionHelpers.getField(service,"arm");
            assertTrue(handler.hasCallbacks(arm));
            alerts.setNotificationsEnabled(false);
            app.sendBroadcast(new Intent(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED).setPackage(app.getPackageName()));
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(shadowOf(service).isStoppedBySelf());
            assertFalse(handler.hasCallbacks(arm));
        } finally {
            controller.destroy();
        }
    }

    // Return partial reads like a real recorder, including a pause between words.
    private static final class PhraseInput implements ShadowAudioRecord.AudioRecordSource {
        final short[] first=pulse(27), second=pulse(11);
        int offset;
        @Override public int readInShortArray(short[] dest,int from,int length,boolean blocking){
            int size=Math.min(length,123);
            if(offset>=60*WakePhrase.HOP)return -1;
            for(int i=0;i<size;i++,offset++){
                int frame=offset/WakePhrase.HOP, col=offset%WakePhrase.HOP;
                dest[from+i]=frame<12?first[col]:frame>=22 && frame<40?second[col]:0;
            }
            return size;
        }
    }

    @Test public void twoWordAudioAfterHomeShowsLensOrTapNotificationAndRebindCleansUp() throws Exception {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        var notifications=shadowOf(app.getSystemService(NotificationManager.class));
        notifications.setNotificationsEnabled(true);
        var p=enrolled();
        p.motion=false;
        p.samples=new float[][][]{segment(8),segment(10),segment(12)};
        p.save(app,true);
        assertTrue(reload().background);
        var streams=new java.util.WeakHashMap<android.media.AudioRecord,PhraseInput>();
        ShadowAudioRecord.setSourceProvider(record -> streams.computeIfAbsent(record, key -> new PhraseInput()));
        var controller=Robolectric.buildService(HableService.class).create();
        var service=controller.get();
        shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
        shadowOf(service.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
        var intent=new Intent(app,HableService.class);
        try {
            service.onBind(intent);
            service.onStartCommand(intent,0,1);
            for(boolean overlay:new boolean[]{false,true}){
                ShadowSettings.setCanDrawOverlays(overlay);
                service.onUnbind(intent);
                shadowOf(Looper.getMainLooper()).idleFor(800,TimeUnit.MILLISECONDS);
                reload();
                ExecutorService audio=ReflectionHelpers.getStaticField(WakeRecorder.class,"AUDIO");
                audio.submit(()->{}).get(20,TimeUnit.SECONDS);
                shadowOf(Looper.getMainLooper()).idle();
                HomeLens lens=ReflectionHelpers.getField(service,"lens");
                assertEquals(overlay,lens!=null);
                assertEquals(!overlay,notifications.getNotification(43181)!=null);
                if(!overlay){
                    var tap=shadowOf(notifications.getNotification(43181).contentIntent).getSavedIntent();
                    assertEquals(HableEntry.class.getName(),tap.getComponent().getClassName());
                }
                service.onRebind(intent);
                assertNull(notifications.getNotification(43181));
                assertNull(ReflectionHelpers.getField(service,"lens"));
                assertNull(ReflectionHelpers.getField(service,"mic"));
            }
        } finally {
            controller.destroy();
            ShadowSettings.setCanDrawOverlays(false);
            ShadowAudioRecord.clearSource();
        }
    }

    @Test public void homeLensNeedsAnUnlockedScreenAndDisplayGrantAndAlwaysDetaches() {
        var controller = Robolectric.buildService(HableService.class).create();
        HableService service = controller.get();
        var lock = shadowOf(service.getSystemService(KeyguardManager.class));
        shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
        var p = enrolled();
        p.motion = false;
        try {
            for (int i=0; i<3; i++) {
                p.design=i;
                var lens = new HomeLens(service, p, () -> {});
                View body=ReflectionHelpers.getField(lens, "body");
                View light=ReflectionHelpers.getField(lens, "light");
                try {
                    lock.setKeyguardLocked(false);
                    ShadowSettings.setCanDrawOverlays(false);
                    assertFalse(lens.show());
                    assertNull(body.getParent());
                    ShadowSettings.setCanDrawOverlays(true);
                    lock.setKeyguardLocked(true);
                    assertFalse(lens.show());
                    assertNull(light.getParent());
                    lock.setKeyguardLocked(false);
                    assertTrue(lens.show());
                    var glow=(WindowManager.LayoutParams)light.getLayoutParams();
                    assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, glow.type);
                    assertTrue((glow.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)!=0);
                    assertTrue(glow.alpha <= .7f);
                    var controls=(WindowManager.LayoutParams)body.getLayoutParams();
                    assertTrue((controls.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)!=0);
                    assertTrue(controls.width > 0);
                    assertEquals(WindowManager.LayoutParams.WRAP_CONTENT, controls.height);
                    assertNotNull(light.getParent());
                    assertNotNull(body.getParent());
                } finally {
                    lens.close();
                    lens.close();
                }
                assertNull(body.getParent());
                assertNull(light.getParent());
            }
        } finally {
            ShadowSettings.setCanDrawOverlays(false);
            controller.destroy();
        }
    }

    @Test public void settingsHoldsAndReleasesTheBackgroundListenerOnHome() throws Exception {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(app.getSystemService(NotificationManager.class)).setNotificationsEnabled(true);
        enrolled().save(app,true);
        assertTrue(reload().background);
        try(var host=Robolectric.buildActivity(HableSettings.class).setup()){
            reload();
            reload();
            HableSettings settings=host.get();
            HableService.Lease lease=ReflectionHelpers.getField(settings,"lease");
            assertNotNull(lease);
            assertTrue(shadowOf(app).getBoundServiceConnections().contains(lease));
            host.pause();
            assertFalse(shadowOf(app).getBoundServiceConnections().contains(lease));
            Profile.mute(app);
            reload();
            host.resume();
            reload();
            assertNull(ReflectionHelpers.getField(settings,"lease"));
            Profile current=ReflectionHelpers.getField(settings,"p");
            assertFalse(current.wake);
            assertFalse(current.background);
        }
    }

    @Test public void bindingCancelsPendingMicAndStopActionDisarmsFutureSessions() throws Exception {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(app.getSystemService(NotificationManager.class)).setNotificationsEnabled(true);
        enrolled().save(app, true);
        assertTrue(reload().background);
        var controller = Robolectric.buildService(HableService.class).create();
        HableService service = controller.get();
        try {
            var start = new Intent(app, HableService.class);
            var power = shadowOf(service.getSystemService(PowerManager.class));
            var keyguard = shadowOf(service.getSystemService(KeyguardManager.class));
            power.setIsInteractive(true);
            keyguard.setKeyguardLocked(false);
            Handler handler = ReflectionHelpers.getField(service, "handler");
            Runnable arm = ReflectionHelpers.getField(service, "arm");
            assertNotNull(service.onBind(start));
            assertEquals(Service.START_NOT_STICKY, service.onStartCommand(start, 0, 1));
            assertFalse(handler.hasCallbacks(arm));
            Notification status = shadowOf(service).getLastForegroundNotification();
            assertNotNull(status);
            assertTrue((status.flags & Notification.FLAG_ONGOING_EVENT) != 0);
            assertEquals(Notification.VISIBILITY_PRIVATE, status.visibility);
            for (int i = 0; i < 100; i++) {
                assertTrue(service.onUnbind(start));
                assertTrue(handler.hasCallbacks(arm));
                service.onRebind(start);
                assertFalse(handler.hasCallbacks(arm));
            }
            keyguard.setKeyguardLocked(true);
            service.onUnbind(start);
            assertFalse(handler.hasCallbacks(arm));
            service.onRebind(start);
            keyguard.setKeyguardLocked(false);
            power.setIsInteractive(false);
            service.onUnbind(start);
            assertFalse(handler.hasCallbacks(arm));
            power.setIsInteractive(true);
            service.onRebind(start);
            service.onUnbind(start);
            assertTrue(handler.hasCallbacks(arm));
            Intent stop = shadowOf(status.actions[0].actionIntent).getSavedIntent();
            assertEquals("stop", stop.getAction());
            assertEquals(HableService.class.getName(), stop.getComponent().getClassName());
            assertEquals(Service.START_NOT_STICKY, service.onStartCommand(stop, 0, 2));
            assertFalse(handler.hasCallbacks(arm));
            assertTrue(shadowOf(service).isStoppedBySelf());
            assertTrue(shadowOf(service).isForegroundStopped());
            assertFalse(reload().background);
            assertTrue(Profile.muted(app));
            assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 3));
            assertFalse(handler.hasCallbacks(arm));
        } finally {
            controller.destroy();
        }
    }
}
