package com.newtube.mobile.ui.hable;

import android.app.Application;
import android.view.MotionEvent;
import android.view.MotionEvent.PointerCoords;
import android.view.MotionEvent.PointerProperties;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import static org.junit.Assert.*;
import static android.view.MotionEvent.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class HableGestureTest {
    private final TwoFingerTap gesture=new TwoFingerTap(16);
    private boolean send(int time,int action,int count,float x){
        PointerProperties[] ids=new PointerProperties[count];
        PointerCoords[] coords=new PointerCoords[count];
        for(int i=0;i<count;i++){
            ids[i]=new PointerProperties();
            ids[i].id=i;ids[i].toolType=TOOL_TYPE_FINGER;
            coords[i]=new PointerCoords();
            coords[i].x=x+50*i;coords[i].y=130;
        }
        MotionEvent e=MotionEvent.obtain(0,time,action,count,ids,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        try{return gesture.accept(e);}finally{e.recycle();}
    }
    private boolean chord(int t,int x){
        assertFalse(send(t,ACTION_DOWN,1,x));
        assertFalse(send(t+20,ACTION_POINTER_DOWN|256,2,x));
        assertFalse(send(t+55,ACTION_POINTER_UP|256,2,x));
        return send(t+65,ACTION_UP,1,x);
    }
    @Test public void opensOncePerDoubleChord(){
        for(int i=0;i<500;i++){
            assertFalse(chord(i*500,50));
            assertTrue(chord(i*500+147,52));
        }
        assertFalse(chord(300000,70));
        assertFalse(chord(301000,70));
        assertFalse(chord(301160,260));
    }
    @Test public void rejectsSingleDragCancelThirdFingerAndLongPress(){
        for(int i=0;i<5;i++){
            int t=i*1800;
            assertFalse(chord(t,50));
            assertFalse(send(t+135,ACTION_DOWN,1,50));
            if(i!=0)assertFalse(send(t+146,ACTION_POINTER_DOWN|256,2,50));
            if(i==1)assertFalse(send(t+155,ACTION_MOVE,2,94));
            if(i==2)assertFalse(send(t+155,ACTION_CANCEL,2,50));
            if(i==3)assertFalse(send(t+155,ACTION_POINTER_DOWN|512,3,50));
            if(i!=0)assertFalse(send(t+(i==4?440:170),ACTION_POINTER_UP|256,2,50));
            assertFalse(send(t+(i==4?460:180),ACTION_UP,1,50));
            assertFalse(chord(t+560,50));
        }
    }
    @Test public void centeredAndClamped(){
        assertEquals(864,HablePanel.center(2300,1080,130,.74f));
        assertEquals(1992,HablePanel.center(1080,2400,130,.83f));
        assertEquals(92,HablePanel.center(440,152,120,.89f));
        for(int h=66;h<1600;h++){
            int v=HablePanel.center(2133,h,66,.89f);
            assertTrue(v>=33 && v<=h-33);
        }
    }
}
