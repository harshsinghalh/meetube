package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.hable.HableSettings;
import com.newtube.mobile.ui.vision.VisionStudio;
import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/** Replays input and draws each complete content view. These are host timings, never display FPS. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GlassScreenStressTest {
    private static View find(View v, String name) {
        if (v instanceof TextView t && name.contentEquals(t.getText())) return v;
        if (v instanceof ViewGroup g) for (int i=0; i<g.getChildCount(); i++) {
            View result=find(g.getChildAt(i),name);
            if (result!=null) return result;
        }
        return null;
    }

    private static void await(BooleanSupplier ready) throws Exception {
        long stop=System.nanoTime()+TimeUnit.SECONDS.toNanos(35);
        while (!ready.getAsBoolean()) {
            if (System.nanoTime()>stop) fail("Content did not appear");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(32,TimeUnit.MILLISECONDS);
            Thread.sleep(10);
        }
    }

    private static void layout(View root) {
        root.measure(View.MeasureSpec.EXACTLY|405, View.MeasureSpec.EXACTLY|876);
        root.layout(0,0,405,876);
    }

    private static void exercise(String name, View root, int count, IntConsumer input,
                                 IntConsumer check) throws Exception {
        String output=System.getenv("JOI_CAPTURES");
        long[] timings=new long[output==null ? Math.min(120,count) : count];
        long[] scheduled=new long[timings.length],started=new long[timings.length];
        long[] inputTime=new long[timings.length],layoutTime=new long[timings.length];
        Bitmap bitmap=Bitmap.createBitmap(405,876,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        layout(root);
        try {
            long origin=System.nanoTime();
            long slot=0;
            for (int i=0;i<timings.length;i++) {
                long step=(i+1)*1_000_000_000L/120-i*1_000_000_000L/120;
                ShadowSystemClock.advanceBy(Duration.ofNanos(step));
                // A host-paced stress run is opt-in. Use monotonic wall time, separate
                // from the simulated Android clock. Never replay a burst to catch up.
                if (output!=null) {
                    scheduled[i]=slot*1_000_000_000L/120;
                    long target=origin+scheduled[i];
                    long remaining;
                    while ((remaining=target-System.nanoTime())>0) {
                        LockSupport.parkNanos(remaining);
                        if (Thread.interrupted()) throw new InterruptedException();
                    }
                }
                long start=System.nanoTime();
                input.accept(i);
                long dispatched=System.nanoTime();
                if (root.isLayoutRequested()) layout(root);
                long laidOut=System.nanoTime();
                bitmap.eraseColor(0);
                root.draw(canvas);
                long finish=System.nanoTime();
                timings[i]=finish-start;
                inputTime[i]=dispatched-start;
                layoutTime[i]=laidOut-dispatched;
                started[i]=start-origin;
                slot=Math.max(slot+1,(finish-origin)*120/1_000_000_000L+1);
                assertEquals(1,canvas.getSaveCount());
                assertTrue("Empty screen at "+i,(bitmap.getPixel(203,410)>>>24)>0);
                check.accept(i);
            }
        } finally {
            bitmap.recycle();
        }
        if (output!=null) try (var log=new PrintWriter(new File(output,name+".csv"))) {
            log.println("sample,host_draw_ns,scheduled_offset_ns,start_offset_ns,input_ns,layout_ns,draw_ns");
            for (int i=0;i<timings.length;i++) log.println(
                    i+","+timings[i]+","+scheduled[i]+","+started[i]+","+inputTime[i]+","+
                    layoutTime[i]+","+(timings[i]-inputTime[i]-layoutTime[i]));
        }
    }

    @Test public void compareGradeWhileSweepingTheDivider() throws Exception {
        try (var controller=Robolectric.buildActivity(VisionStudio.class).setup()) {
            VisionStudio studio=controller.get();
            View root=studio.findViewById(android.R.id.content);
            await(()->find(root,"Manual")!=null);
            assertTrue(find(root,"Manual").performClick());
            assertTrue(find(root,"Nature Ultra").performClick());
            View preview=ReflectionHelpers.getField(studio,"preview");
            await(()->ReflectionHelpers.getField(preview,"after")!=null);
            long start=SystemClock.uptimeMillis();
            exercise("vision-drag",root,3600,i->{
                int tick=i%120;
                float fraction=.1f+.8f*Math.abs(tick%40-20)/20f;
                int action=tick==0 ? MotionEvent.ACTION_DOWN
                        : tick==119 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
                MotionEvent event=MotionEvent.obtain(start+(i/120)*1000L,start+i*1000L/120,action,
                        fraction*preview.getWidth(),preview.getHeight()/2f,0);
                try { assertTrue(preview.dispatchTouchEvent(event)); }
                finally { event.recycle(); }
            },i->{
                int tick=Math.min(i%120,118);
                float divider=ReflectionHelpers.getField(preview,"divider");
                assertEquals(.1f+.8f*Math.abs(tick%40-20)/20f,divider,.001f);
                assertSame(preview,ReflectionHelpers.getField(studio,"preview"));
            });
        }
    }

    @Test public void changeOrbAppearanceWithoutReplacingSettings() throws Exception {
        try (var controller=Robolectric.buildActivity(HableSettings.class).setup()) {
            HableSettings settings=controller.get();
            View root=settings.findViewById(android.R.id.content);
            await(()->find(root,"Ember")!=null);
            View[] choices={find(root,"Ember"),find(root,"Silver")};
            View orb=ReflectionHelpers.getField(settings,"orb");
            assertNotNull(orb);
            exercise("hable-choice",root,240,i->assertTrue(choices[i%2].performClick()),i->{
                assertTrue(choices[i%2].isSelected());
                assertFalse(choices[(i+1)%2].isSelected());
                assertSame(orb,ReflectionHelpers.getField(settings,"orb"));
            });
        }
    }

    @Test public void switchEditorPagesAndKeepActiveToolVisible() throws Exception {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity activity=controller.get();
            activity.setTheme(R.style.Theme_NewTube);
            MeeTuneAdapter.Host host=(MeeTuneAdapter.Host)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{MeeTuneAdapter.Host.class},(o,m,args)->null);
            JoiEditor dialog=new JoiEditor(activity,host,JoiEditor.defaultsPreview(activity),null,
                    logo->fail("Unexpected picker"),()->fail("Unexpected save"));
            dialog.show();
            try {
                View root=ReflectionHelpers.getField(dialog,"root");
                ViewGroup tabs=ReflectionHelpers.getField(dialog,"tabs");
                assertEquals(5,tabs.getChildCount());
                exercise("joi-pages",root,120,i->assertTrue(tabs.getChildAt((i+1)%5).performClick()),i->{
                    View tab=tabs.getChildAt((i+1)%5);
                    View viewport=(View)tabs.getParent();
                    assertTrue(tab.isSelected());
                    assertTrue(tab.getLeft()>=viewport.getScrollX());
                    assertTrue(tab.getRight()<=viewport.getScrollX()+viewport.getWidth());
                });
            } finally {
                dialog.dismiss();
            }
        }
    }
}
