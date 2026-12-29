package com.newtube.mobile.ui.hable;

import android.app.Application;
import android.os.Looper;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@LooperMode(LooperMode.Mode.PAUSED)
public class UniverseSettingsTest {
    private final Application app=RuntimeEnvironment.getApplication();
    private final File file=new File(app.getNoBackupFilesDir(),"hable-preferences");

    private Profile load() throws Exception {
        AtomicReference<Profile> result=new AtomicReference<>();
        Profile.load(app,result::set);
        ExecutorService files=ReflectionHelpers.getStaticField(Profile.class,"FILES");
        files.submit(()->{}).get(15,TimeUnit.SECONDS);
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(result.get());
        return result.get();
    }

    @Test public void defaultUniverseAndPinAreIndependentOfVoicePermissions() throws Exception {
        Profile p=load();
        assertEquals(HableOrb.UNIVERSE,p.design);
        assertTrue(p.cycle());
        for(int i=0;i<4;i++){
            assertEquals(i,p.scene(i));
            p.scene(i,3-i);
        }
        p.pin(true,2);
        assertEquals(1,p.scene(0));
        p.scene(0,3);
        p.save(app,false);
        Profile pinned=load();
        assertTrue(pinned.pinned());
        assertFalse(pinned.cycle());
        for(int i=0;i<4;i++)assertEquals(3,pinned.scene(i));
        pinned.pin(false,0);
        assertTrue(pinned.cycle());
        pinned.alternate=false;
        pinned.save(app,false);
        Profile restored=load();
        assertFalse(restored.pinned() || restored.cycle());
        for(int i=0;i<4;i++)assertEquals(3-i,restored.scene(i));
        assertFalse(restored.voice || restored.wake || restored.system || restored.background);
    }

    @Test public void previousDesignAndPreferencesSurviveUpgrade() throws Exception {
        for(int design=0;design<3;design++){
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))){
                out.writeInt(3);
                for(boolean value:new boolean[]{true,false,false,false,false,false})out.writeBoolean(value);
                out.writeByte(2);out.writeByte(0);out.writeByte(1);
                out.writeFloat(.74f);out.writeBoolean(false);out.writeBoolean(false);
                out.writeBoolean(true);out.writeByte(design);
                out.writeBoolean(false);out.writeBoolean(false);out.writeBoolean(false);
            }
            Profile p=load();
            assertEquals(design,p.design);
            assertTrue(p.shimmer && p.cycle());
            assertFalse(p.motion || p.edges || p.voice || p.wake || p.background);
            assertEquals(2,p.palette);
            assertEquals(.74f,p.vertical,.001f);
            for(int i=0;i<4;i++)assertEquals(i,p.scene(i));
            p.save(app,false);
            assertEquals(design,load().design);
        }
    }

    @Test public void invalidSceneBytesDoNotIndexTheRendererOrArmVoice() throws Exception {
        new Profile().save(app,false);
        load();
        try(RandomAccessFile data=new RandomAccessFile(file,"rw")){
            data.seek(data.length()-10); // four scenes, pin, alternate, then four appearance bytes
            data.write(new byte[]{-1,85,4,99,100});
        }
        Profile p=load();
        for(int i=0;i<4;i++)assertEquals(i,p.scene(i));
        assertFalse(p.pinned());
        try(RandomAccessFile data=new RandomAccessFile(file,"rw")){
            data.setLength(data.length()-1);
        }
        Profile fallback=load();
        assertFalse(fallback.voice || fallback.wake || fallback.system || fallback.background);
    }

    @Test public void surfaceAndMotionSettingsSurviveDiskAndVersionFourUpgrades() throws Exception {
        Profile profile=load();
        profile.surface=2;
        profile.engine=3;
        profile.motionProfile=3;
        profile.reduceTransparency=profile.systemFont=true;
        profile.scene(0,2);
        profile.save(app,false);
        Profile restored=load();
        assertTrue(restored.systemFont && restored.reduceTransparency);
        assertEquals(2,restored.surface);
        assertEquals(3,restored.motionProfile);
        try(RandomAccessFile bytes=new RandomAccessFile(file,"rw")){
            assertEquals(3,restored.engine);
            bytes.seek(bytes.length()-1);
            bytes.writeByte(99);
        }
        assertEquals(0,load().engine);
        try(RandomAccessFile bytes=new RandomAccessFile(file,"rw")){
            bytes.writeInt(5);
            bytes.setLength(bytes.length()-1);
        }
        Profile v5=load();
        assertEquals(0,v5.engine);
        assertEquals(2,v5.surface);
        assertTrue(v5.systemFont && v5.reduceTransparency);
        try(RandomAccessFile bytes=new RandomAccessFile(file,"rw")){
            bytes.seek(bytes.length()-4);
            bytes.write(new byte[]{-1,5});
        }
        Profile invalid=load();
        assertEquals(0,invalid.surface);
        assertEquals(1,invalid.motionProfile);
        assertEquals(2,invalid.scene(0));
        try(RandomAccessFile bytes=new RandomAccessFile(file,"rw")){
            bytes.writeInt(4);
            bytes.setLength(bytes.length()-4);
        }
        Profile previous=load();
        assertFalse(previous.wake || previous.voice || previous.systemFont || previous.reduceTransparency);
        assertEquals(2,previous.scene(0));
        assertEquals(0,previous.surface);
        assertEquals(1,previous.motionProfile);
    }
}
