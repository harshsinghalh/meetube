package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import androidx.activity.ComponentActivity;
import com.newtube.mobile.cinema.SakugaTimeline;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

/** Input cadence and drawing invariants only. A software canvas does not report display FPS. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JoiFrameStressTest {
    @Test public void twoMinutesOfReversalsAt120Hz() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            FrameLayout root=new FrameLayout(a);
            a.setContentView(root);
            Joi.Option.HAPTIC.set(a,0);
            JoiRail rail=new JoiRail(a);
            root.addView(rail,new FrameLayout.LayoutParams(180,48));
            int[] clicks=new int[3];
            for (int i=0;i<3;i++) {
                int k=i;
                rail.addView(new JoiButton(a,JoiButton.Icon.HOME,20,()->clicks[k]++),
                        new LinearLayout.LayoutParams(60,48));
            }
            root.measure(View.MeasureSpec.EXACTLY|405,View.MeasureSpec.EXACTLY|876);
            root.layout(0,0,405,876);
            rail.select(rail.getChildAt(0),0x77ffffff);
            Bitmap bitmap=Bitmap.createBitmap(480,128,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(bitmap);
            SakugaTimeline timeline=new SakugaTimeline(a.getSharedPreferences("stress",0));
            String output=System.getenv("JOI_CAPTURES");
            long[] ns=output==null?null:new long[14400];
            for (int i=0;i<14400;i++) {
                int tick=i%120, cycle=i/120;
                ShadowSystemClock.advanceBy(Duration.ofNanos(((i+1)*1000000000L/120)-(i*1000000000L/120)));
                float x=30f+Math.min(1,tick/104f)*120;
                if (cycle%2!=0) x=180-x;
                int action=tick==0 ? MotionEvent.ACTION_DOWN : tick==119 ? (cycle%5==0
                        ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP) : MotionEvent.ACTION_MOVE;
                long start=ns==null?0L:System.nanoTime();
                MotionEvent e=MotionEvent.obtain(cycle*1000L,i*1000L/120,action,x,24,0);
                rail.dispatchTouchEvent(e);
                e.recycle();
                bitmap.eraseColor(0);
                rail.draw(canvas);
                if (tick==58) assertTrue((bitmap.getPixel((int)x,7)>>>24)>0);
                int save=canvas.save();
                canvas.translate(0,64);
                float position=i%2==0 ? tick*4 : 480-tick*4;
                timeline.draw(canvas,480,56,1,position,6,tick<100,true,true);
                assertEquals(save+1,canvas.getSaveCount());
                canvas.restoreToCount(save);
                assertEquals(1,canvas.getSaveCount());
                if(ns!=null)ns[i]=System.nanoTime()-start;
            }
            assertArrayEquals(new int[]{48,0,48},clicks);
            bitmap.recycle();
            // Host-side timing of this isolated native software draw only. Write
            // after the loop so file output doesn't pollute the measurements.
            if(ns!=null)try(var out=new java.io.PrintWriter(new java.io.File(output,"joi-canvas.csv"))){
                out.println("sample,host_draw_ns");
                for(int i=0;i<ns.length;i++)out.println(i+","+ns[i]);
            }catch(java.io.FileNotFoundException e){throw new AssertionError(e);}
        }
    }

    @Test public void thousandTabChangesCommitExactlyOncePerSelection() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            Joi.Option.HAPTIC.set(a,0);
            JoiRail rail=new JoiRail(a);
            a.setContentView(rail);
            int[] clicks=new int[3];
            for (int i=0;i<3;i++) {
                int index=i;
                rail.addView(new JoiButton(a,JoiButton.Icon.HOME,20,()->{
                    clicks[index]++;
                    rail.select(rail.getChildAt(index),0x77ffffff);
                }),new LinearLayout.LayoutParams(60,48));
            }
            rail.measure(View.MeasureSpec.EXACTLY|180,View.MeasureSpec.EXACTLY|48);
            rail.layout(0,0,180,48);
            for (int i=0;i<1000;i++) assertTrue(rail.getChildAt(i%3).performClick());
            assertArrayEquals(new int[]{334,333,333},clicks);
        }
    }
}
