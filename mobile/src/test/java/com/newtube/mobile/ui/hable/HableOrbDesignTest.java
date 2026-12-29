package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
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

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HableOrbDesignTest {
    private static void capture(Bitmap bitmap,String name) throws Exception {
        String dir=System.getenv("JOI_CAPTURES");
        if(dir==null)return;
        try(var stream=new FileOutputStream(new File(dir,name+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream));
        }
    }

    @Test public void threeVisuallyDistinctFormsRetainTransparencyAtEveryToneAndState() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            var orb=new HableOrb(controller.get());
            assertEquals(190,HableOrb.widthFor(68,HableOrb.LIQUID));
            assertEquals(68,HableOrb.widthFor(68,HableOrb.COSMOS));
            assertEquals(68,HableOrb.widthFor(68,HableOrb.HALO));
            assertEquals(68,HableOrb.widthFor(68,900));
            final int size=200;
            String[] names={"halo","cosmos","liquid"};
            int width=2*size+HableOrb.widthFor(size,HableOrb.LIQUID);
            Bitmap designs=Bitmap.createBitmap(width,3*size,Bitmap.Config.ARGB_8888);
            Bitmap states=Bitmap.createBitmap(width,6*size,Bitmap.Config.ARGB_8888);
            designs.eraseColor(0xff0a0c15);
            states.eraseColor(0xff0a0c15);
            Canvas choices=new Canvas(designs),all=new Canvas(states);
            for(int design=0;design<3;design++){
                int w=HableOrb.widthFor(size,design);
                orb.layout(0,0,w,size);
                Bitmap b=Bitmap.createBitmap(w,size,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(b);
                for(int tone=0;tone<3;tone++){
                    orb.style(tone,false,design);
                    for(HableOrb.State state:HableOrb.State.values()){
                        orb.state(state);orb.armed(state==HableOrb.State.STILL);
                        orb.signal(Float.POSITIVE_INFINITY);
                        if(state==HableOrb.State.LISTENING)
                            ReflectionHelpers.setField(orb,"started",SystemClock.elapsedRealtime()-4150);
                        ReflectionHelpers.setField(orb,"phase",.45+state.ordinal()*.27);
                        b.eraseColor(0);
                        orb.draw(c);
                        assertEquals(1,c.getSaveCount());
                        assertEquals(0,b.getPixel(0,0));
                        assertEquals(0,b.getPixel(w-1,size-1));
                        assertTrue((b.getPixel(w/2,size/2)>>>24)>0);
                        if(tone==0)all.drawBitmap(b,design*size,state.ordinal()*size,null);
                        if(state==HableOrb.State.LISTENING){
                            choices.drawBitmap(b,design*size,tone*size,null);
                            if(tone==0)capture(b,"hable-"+names[design]);
                        }
                    }
                }
                b.recycle();
            }
            assertNotEquals(designs.getPixel(85,66),designs.getPixel(size+85,66));
            capture(designs,"hable-designs");
            capture(states,"hable-orb-states");
            designs.recycle();states.recycle();
        }
    }

    @Test public void liquidClockKeepsElapsedTimeWithReducedMotionAndStopsWhenHidden(){
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            HableOrb orb=new HableOrb(controller.get());
            controller.get().setContentView(orb,new FrameLayout.LayoutParams(190,68));
            controller.windowFocusChanged(true);
            orb.layout(0,0,190,68);
            orb.onVisibilityAggregated(true);
            orb.style(0,false,HableOrb.LIQUID);
            orb.state(HableOrb.State.LISTENING);
            double phase=ReflectionHelpers.getField(orb,"phase");
            Bitmap bitmap=Bitmap.createBitmap(190,68,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(bitmap);
            for(int seconds:new int[]{0,59,60,389,6000}){
                ReflectionHelpers.setField(orb,"started",SystemClock.elapsedRealtime()-seconds*1000L);
                orb.draw(c);
                int capped=Math.min(5999,seconds);
                String expected=String.format(java.util.Locale.ROOT,"%02d:%02d",capped/60,capped%60);
                assertEquals(expected,display(orb));
                assertTrue((Boolean)ReflectionHelpers.getField(orb,"timerScheduled"));
                assertEquals(phase,(Double)ReflectionHelpers.getField(orb,"phase"),0);
            }
            orb.state(HableOrb.State.THINKING);
            assertFalse((Boolean)ReflectionHelpers.getField(orb,"timerScheduled"));
            orb.state(HableOrb.State.LISTENING);
            orb.draw(c);
            assertEquals("00:00",display(orb));
            orb.onVisibilityAggregated(false);
            orb.draw(c);
            assertFalse((Boolean)ReflectionHelpers.getField(orb,"timerScheduled"));
            bitmap.recycle();
        }
    }

    private static String display(HableOrb orb){
        HableLiquid liquid=ReflectionHelpers.getField(orb,"liquid");
        char[] digits=ReflectionHelpers.getField(liquid,"display");
        return new String(digits);
    }

    @Test public void nonFocusableOverlayKeepsResponseOnlyWhenVisibleAndAttached(){
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            HableOrb orb=new HableOrb(controller.get());
            controller.get().setContentView(orb,new FrameLayout.LayoutParams(190,68));
            controller.windowFocusChanged(true);
            controller.windowFocusChanged(false);
            orb.onVisibilityAggregated(true);
            assertFalse(orb.hasWindowFocus());
            Bitmap b=Bitmap.createBitmap(190,68,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(b);
            orb.state(HableOrb.State.LISTENING);
            for(int form=0;form<3;form++){
                orb.layout(0,0,HableOrb.widthFor(68,form),68);
                orb.style(0,true,form);
                orb.setOverlay(false);
                double start=ReflectionHelpers.getField(orb,"phase");
                orb.draw(c);
                assertEquals(start,(Double)ReflectionHelpers.getField(orb,"phase"),0);
                orb.setOverlay(true);
                for(int i=0;i<120;i++){
                    orb.signal(i%5==0?Float.NaN:(float)(.5+.5*Math.sin(i*.18)));
                    ReflectionHelpers.setField(orb,"lastFrame",orb.getDrawingTime()-(i%3==0?9L:8L));
                    orb.draw(c);
                    assertEquals(1,c.getSaveCount());
                    assertTrue(Float.isFinite((Float)ReflectionHelpers.getField(orb,"level")));
                }
                double animated=ReflectionHelpers.getField(orb,"phase");
                assertTrue(animated>start);
                orb.onVisibilityAggregated(false);
                orb.draw(c);
                assertEquals(animated,(Double)ReflectionHelpers.getField(orb,"phase"),0);
                orb.onVisibilityAggregated(true);
            }
            controller.get().setContentView(new FrameLayout(controller.get()));
            double detached=ReflectionHelpers.getField(orb,"phase");
            orb.draw(c);
            assertEquals(detached,(Double)ReflectionHelpers.getField(orb,"phase"),0);
            b.recycle();
        }
    }

    @Test public void voiceEdgesFadeInwardLeaveTheCenterClearAndRespectReducedMotion() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            VoiceLight light=new VoiceLight(controller.get(),false);
            controller.get().setContentView(light);
            controller.windowFocusChanged(true);
            for(int width:new int[]{320,586}){
                int height=width==320?586:242;
                light.layout(0,0,width,height);
                Bitmap first=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                Bitmap second=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                light.signal(Float.NaN);
                light.draw(new Canvas(first));
                light.signal(1);
                ReflectionHelpers.setField(light,"last",SystemClock.uptimeMillis()-32);
                light.draw(new Canvas(second));
                assertTrue(first.sameAs(second));
                assertEquals(0,first.getPixel(width/2,height/2));
                int span=Math.min(width,height);
                for(int side=0;side<4;side++){
                    int previous=256;
                    for(float fraction:new float[]{0,.025f,.07f,.14f,.3f}){
                        int inset=Math.round(span*fraction);
                        int x=side==0?inset:side==1?width-1-inset:width/2;
                        int y=side==2?inset:side==3?height-1-inset:height/2;
                        int alpha=first.getPixel(x,y)>>>24;
                        assertTrue("Opacity at side "+side+" and inset "+inset,alpha<previous);
                        previous=alpha;
                    }
                    assertEquals(0,previous);
                }
                capture(first,"hable-edge-"+width);
                first.recycle();second.recycle();
            }
        }
    }

    @Test public void compactConfirmationKeepsTheMaximumSizeCapsuleClearOfTextInBothOrientations() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Profile p=new Profile();
            p.design=HableOrb.LIQUID;p.motion=false;p.edges=true;p.size=2;
            HablePanel panel=new HablePanel(controller.get(),p);
            panel.show();
            try{
                EditText input=ReflectionHelpers.getField(panel,"input");
                TextView send=ReflectionHelpers.getField(panel,"send");
                TextView status=ReflectionHelpers.getField(panel,"status");
                View field=ReflectionHelpers.getField(panel,"field");
                HableOrb orb=ReflectionHelpers.getField(panel,"orb");
                View root=panel.findViewById(android.R.id.content);
                assertTrue(orb.performClick());
                input.setText("turn on lighting");
                assertTrue(send.performClick());
                assertEquals("Confirm",send.getText().toString());
                for(int width:new int[]{280,586}){
                    int height=width==280?520:242;
                    for(int i=0;i<2;i++){
                        root.measure(View.MeasureSpec.EXACTLY|width,View.MeasureSpec.EXACTLY|height);
                        root.layout(0,0,width,height);
                    }
                    assertEquals(HableOrb.widthFor(78,HableOrb.LIQUID),orb.getWidth());
                    assertEquals(width*.5f,orb.getX()+orb.getWidth()*.5f,.51f);
                    assertEquals(height*(width>height?.8f:.83f),orb.getY()+orb.getHeight()*.5f,.51f);
                    assertEquals(View.VISIBLE,status.getVisibility());
                    assertTrue(status.getY()>=0 && status.getY()+status.getHeight()<=field.getY());
                    assertTrue(field.getY()+field.getHeight()<=orb.getY());
                    assertTrue(orb.getX()>=0 && orb.getX()+orb.getWidth()<=width);
                    assertTrue(orb.getY()+orb.getHeight()<=height);
                    Bitmap image=Bitmap.createBitmap(3*width,3*height,Bitmap.Config.ARGB_8888);
                    image.eraseColor(0xff101527);
                    Canvas canvas=new Canvas(image);
                    canvas.scale(3,3);
                    root.draw(canvas);
                    capture(image,"hable-confirm-"+width);
                    image.recycle();
                }
            } finally {
                panel.dismiss();
            }
            p.edges=false;
            HablePanel plain=new HablePanel(controller.get(),p);
            VoiceLight light=ReflectionHelpers.getField(plain,"light");
            assertNull(light.getParent());
            plain.dismiss();
        }
    }
}
