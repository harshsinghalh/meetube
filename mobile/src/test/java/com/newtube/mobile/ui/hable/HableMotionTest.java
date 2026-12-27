package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/** Exercise the production draw path with simulated signal levels and frame intervals.
 * This tests animation logic. It does not measure the GPU or display refresh rate. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HableMotionTest {
    @Test public void motionRespondsToSignalAndStopsWithoutFocus() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity=controller.get();
            HableOrb orb=new HableOrb(activity);
            int side=186;
            activity.setContentView(orb,new FrameLayout.LayoutParams(side,side));
            controller.windowFocusChanged(true);
            orb.layout(0,0,side,side);
            orb.onVisibilityAggregated(true);
            assertTrue(orb.hasWindowFocus());
            Bitmap b=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(b);
            String dir=System.getenv("HABLE_MOTION_FRAMES");
            int active=0;
            for(int i=0;i<720;i++){
                HableOrb.State state=i<60?HableOrb.State.STILL : i<340?HableOrb.State.LISTENING :
                        i<480?HableOrb.State.THINKING : i<660?HableOrb.State.SPEAKING : HableOrb.State.DONE;
                orb.state(state);
                b.eraseColor(0xff111426);
                double old=ReflectionHelpers.getField(orb,"phase");
                orb.signal((float)(.44+.22*Math.sin(i*.117)+.24*Math.sin(i*.21)));
                ReflectionHelpers.setField(orb,"lastFrame",orb.getDrawingTime()-(i%3==0?9L:8L));
                orb.draw(canvas);
                double next=ReflectionHelpers.getField(orb,"phase");
                assertTrue(Double.isFinite(next));
                if(i<60 || i>=660) assertEquals(old,next,0.0);
                else if(next>old)active++;
                if(dir!=null && i%2==0) {
                    try (var out=new FileOutputStream(new File(dir,"frame"+(i/2)+".png"))) {
                        assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
                    }
                }
            }
            assertEquals(600,active);
            orb.state(HableOrb.State.LISTENING);
            double phase=ReflectionHelpers.getField(orb,"phase");
            orb.style(0,false);
            orb.draw(canvas);
            assertEquals(phase,(Double)ReflectionHelpers.getField(orb,"phase"),0.0);
            orb.style(0,true);
            controller.windowFocusChanged(false);
            orb.draw(canvas);
            assertEquals(phase,(Double)ReflectionHelpers.getField(orb,"phase"),0.0);
            b.recycle();
        }
    }
}
