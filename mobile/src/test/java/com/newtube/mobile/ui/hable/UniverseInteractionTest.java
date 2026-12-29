package com.newtube.mobile.ui.hable;

import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.speech.SpeechRecognizer;
import java.util.*;
import java.util.concurrent.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@LooperMode(LooperMode.Mode.PAUSED)
public class UniverseInteractionTest {
    private void flush() throws Exception{
        ExecutorService pool=ReflectionHelpers.getStaticField(Profile.class,"FILES");
        pool.submit(()->{}).get(15,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void confirmedActionLeavesOnlySmallInteractiveTargetAndReleasesItOnLock() throws Exception {
        try(var host=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=host.get();
            host.windowFocusChanged(true);
            FrameLayout root=(FrameLayout)a.getWindow().getDecorView();
            int initial=root.getChildCount();
            Hable.Dock dock=new Hable.Dock(a,root);
            flush();
            dock.open(false);
            HableOrb prompt=ReflectionHelpers.getField(dock.panel,"orb");
            assertTrue(prompt.performClick());
            EditText field=ReflectionHelpers.getField(dock.panel,"input");
            TextView go=ReflectionHelpers.getField(dock.panel,"send");
            field.setText("turn on lighting");
            go.performClick();assertEquals("Confirm",go.getText().toString());
            go.performClick();
            HableOrb active=ReflectionHelpers.getField(dock.panel,"orb");
            UniverseMotion motion=ReflectionHelpers.getField(active,"universe");
            assertEquals(1,motion.scene(SystemClock.elapsedRealtime()));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
            assertEquals(2,motion.scene(SystemClock.elapsedRealtime()));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1600,TimeUnit.MILLISECONDS);
            assertNull(dock.panel);assertNull(dock.mic);
            assertNotNull(dock.resting);
            assertEquals(initial+1,root.getChildCount());
            assertTrue(dock.resting.getLayoutParams().width>=48);
            motion=ReflectionHelpers.getField(dock.resting,"universe");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(30,TimeUnit.SECONDS);
            assertEquals(3,motion.scene(SystemClock.elapsedRealtime()));
            assertNull(dock.mic);
            dock.resting.performLongClick();
            assertNull(dock.resting);
            dock.park();
            Shadows.shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
            dock.update();assertNull(dock.resting);
            assertEquals(initial,root.getChildCount());
            dock.close();
        }
    }

    @Test public void dragDoesNotTriggerCommandOrReopenSettings() {
        try(var host=Robolectric.buildActivity(Activity.class).setup()){
            HableOrb orb=new HableOrb(host.get());
            host.get().setContentView(orb);
            orb.layout(0,0,200,200);
            orb.style(0,true,HableOrb.UNIVERSE);
            orb.universe(new Profile());
            int[] calls={0};
            orb.setOnClickListener(v->calls[0]++);
            long t=SystemClock.uptimeMillis();
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
                MotionEvent event=MotionEvent.obtain(t,t+10,action,action==MotionEvent.ACTION_DOWN?50:130,90,0);
                try{orb.dispatchTouchEvent(event);}finally{event.recycle();}
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            UniverseMotion state=ReflectionHelpers.getField(orb,"universe");
            assertTrue(state.y>0);
            assertEquals(0,calls[0]);
            orb.performClick();assertEquals(1,calls[0]);
            orb.state(HableOrb.State.LISTENING);assertEquals(0,state.scene(t));
            orb.state(HableOrb.State.THINKING);assertEquals(1,state.scene(t));
            orb.state(HableOrb.State.SPEAKING);assertEquals(1,state.scene(t));
            orb.state(HableOrb.State.DONE);assertEquals(2,state.scene(t));
        }
    }

    @Test public void commandAudioCallbacksChangeTheSceneAndReleaseRecognition(){
        try(var host=Robolectric.buildActivity(Activity.class).setup()){
            Activity activity=host.get();
            Shadows.shadowOf(activity.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
            org.robolectric.shadows.ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true);
            Profile profile=new Profile();
            profile.voice=true;profile.scene(0,3);profile.scene(1,2);
            HablePanel panel=new HablePanel(activity,profile);
            panel.show();panel.startVoice(true);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            SpeechRecognizer active=ReflectionHelpers.getField(panel,"recognition");
            assertNotNull(active);
            org.robolectric.shadows.ShadowSpeechRecognizer listener=org.robolectric.shadow.api.Shadow.extract(active);
            HableOrb orb=ReflectionHelpers.getField(panel,"orb");
            UniverseMotion motion=ReflectionHelpers.getField(orb,"universe");
            TextView status=ReflectionHelpers.getField(panel,"status");
            listener.triggerOnReadyForSpeech(new Bundle());
            assertEquals(3,motion.scene(1));
            assertEquals(View.VISIBLE,status.getVisibility());
            assertEquals("Listening",status.getText().toString());
            for(int i=0;i<1000;i++)listener.triggerOnRmsChanged(i%15-3);
            listener.triggerOnRmsChanged(8);
            float value=ReflectionHelpers.getField(orb,"target");
            assertEquals(11f/14,value,.001);
            listener.triggerOnEndOfSpeech();
            assertEquals(2,motion.scene(1));
            assertEquals("Processing…",status.getText().toString());
            Bundle words=new Bundle();
            words.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,new ArrayList<>(List.of("cancel")));
            listener.triggerOnResults(words);
            assertFalse(panel.isShowing());
            assertNull(ReflectionHelpers.getField(panel,"recognition"));
            assertTrue(listener.isDestroyed());
        }
    }

    @Test public void loudMalformedOrLongRecognizerInputIsBounded(){
        assertEquals(0,HableOrb.rms(Float.NaN),0);
        assertEquals(0,HableOrb.rms(Float.NEGATIVE_INFINITY),0);
        assertEquals(0,HableOrb.rms(-40),0);assertEquals(1,HableOrb.rms(140),0);
        Bundle b=new Bundle();
        for(String input:new String[]{"pause","pause"+" ".repeat(156)}){
            b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,new ArrayList<>(List.of(input)));
            String actual=ReflectionHelpers.callStaticMethod(HablePanel.class,"words",
                ReflectionHelpers.ClassParameter.from(Bundle.class,b));
            assertEquals(input.length()>160?"":input,actual);
        }
    }
}
