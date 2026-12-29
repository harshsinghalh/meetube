package com.newtube.mobile.ui.hable;

import org.junit.Test;
import static org.junit.Assert.*;

/** Synthetic clocks check math and scheduling only. They do not measure FPS. */
public class UniverseMotionTest {
    @Test public void interruptionsStayContinuousAndNormalizedAtEveryRefreshRate(){
        for(int hz:new int[]{30,60,90,120,144}){
            UniverseMotion m=new UniverseMotion();
            m.preview(0);
            m.step(1,0,true);
            float dt=1f/hz;
            for(int i=0;i<24000;i++){
                int next=(i/13)%4;
                float old=m.weights[next];
                m.preview(next);
                m.step(1+(long)i*1000/hz,dt,true);
                float sum=0;
                for(float v:m.weights){
                    assertTrue(v>=0 && v<=1 && Float.isFinite(v));
                    sum+=v;
                }
                assertEquals(1,sum,.00001);
                assertTrue(m.weights[next]>=old && m.weights[next]-old<=3.61f*dt);
            }
            m.preview(1);m.step(1,0,false);
            m.preview(0);
            for(int i=0;i<hz;i++)m.step(i,dt,true);
            assertEquals(1-Math.exp(-3.6),m.weights[0],.00001);
        }
    }

    @Test public void everyIdlePeriodStartsFromLastActionOrTouch(){
        UniverseMotion m=new UniverseMotion();
        m.role(0,123);m.role(1,420);m.role(2,777);
        assertEquals(2,m.scene(30776));
        assertEquals(1,m.nextChange(30776));
        assertEquals(3,m.scene(30777));
        assertEquals(2,m.scene(60777));
        m.touch(.9f,.1f,60778);m.release();
        assertEquals(2,m.scene(90777));
        assertEquals(3,m.scene(90778));
        m.role(0,90779);
        assertEquals(0,m.scene(900000));assertEquals(0,m.nextChange(900000));
        m.role(1,900001);
        assertEquals(1,m.scene(1000000));assertEquals(0,m.nextChange(1000000));
        m.preview(3);assertEquals(3,m.scene(1000000));
        m.preview(-1);assertEquals(1,m.scene(1000000));
    }

    @Test public void reducedMotionPinsEveryPoseAndBoundsTouchInputs(){
        UniverseMotion m=new UniverseMotion();
        for(int i=0;i<12000;i++){
            m.preview(i%4);m.touch(.4f,.4f,i+1);
            m.drag(-1000,1000,20);m.pinch(i%2==0?10000:.0001f);m.release();
            m.step(i+1,.009f,false);
            assertEquals(1,m.weights[i%4],0);
            assertTrue(m.zoom>=3.6f && m.zoom<=10.5f);
            assertTrue(Math.abs(m.x)<=1.35f);
            assertEquals(0,m.seconds,0);
            assertEquals(0,m.strength,0);
        }
    }
}
