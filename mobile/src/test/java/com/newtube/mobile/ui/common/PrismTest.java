package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.app.Application;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import java.io.*;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PrismTest {
    @Test public void mountTouchFadeAndDetach()throws Exception{
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            FrameLayout glass=new FrameLayout(a);
            a.setContentView(glass,new FrameLayout.LayoutParams(360,70));
            controller.windowFocusChanged(true);
            Prism.configure(false);
            Prism.attach(glass);
            glass.layout(0,0,360,70);
            Map<Prism,Boolean> mounted=ReflectionHelpers.getStaticField(Prism.class,"mounted");
            assertEquals(1,mounted.size());
            Prism light=mounted.keySet().iterator().next();
            light.onVisibilityAggregated(true);
            int[] pos=new int[2];light.getLocationOnScreen(pos);
            Bitmap b=Bitmap.createBitmap(1080,210,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(b);c.scale(3,3);
            light.draw(c);
            assertEquals(0,b.getPixel(540,2));
            MotionEvent e=MotionEvent.obtain(20,20,MotionEvent.ACTION_DOWN,pos[0]+55,pos[1]+22,0);
            Prism.touch(e);e.recycle();
            long start=ReflectionHelpers.getField(light,"start");
            assertTrue(start>=0);
            ReflectionHelpers.setField(light,"start",SystemClock.uptimeMillis()-150L);
            // Finger movement must not reset the attack on every frame.
            for(int i=0;i<240;i++){
                MotionEvent move=MotionEvent.obtain(20,20+i*8,MotionEvent.ACTION_MOVE,
                    pos[0]+40+i,pos[1]+22,0);
                Prism.touch(move);
                move.recycle();
            }
            light.draw(c);
            assertNotEquals(0,b.getPixel(540,2));
            assertEquals(0,b.getPixel(540,105));
            assertEquals(0,b.getPixel(0,0));
            String dir=System.getenv("JOI_CAPTURES");
            if(dir!=null)try(var out=new FileOutputStream(new File(dir,"prism.png"))){
                assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
            }
            b.eraseColor(Color.TRANSPARENT);
            ReflectionHelpers.setField(light,"last",SystemClock.uptimeMillis()-1800L);
            light.draw(c);
            assertEquals(0,b.getPixel(540,2));b.recycle();
            glass.getOverlay().remove(light);
            assertTrue(mounted.isEmpty());
        }
    }
}
