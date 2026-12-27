package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class HableBoundaryTest {
    private void flush() throws Exception {
        ExecutorService queue=ReflectionHelpers.getStaticField(Profile.class,"FILES");
        queue.submit(()->{}).get(15,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    private Profile reload(Activity a) throws Exception {
        AtomicReference<Profile> read=new AtomicReference<>();
        Profile.load(a,read::set);
        flush();
        assertNotNull(read.get());
        return read.get();
    }

    @Test public void muteSurvivesProfileReloadAndUnrelatedEdits() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            Profile p=new Profile();
            p.voice=true;p.wake=true;
            p.save(a,true);
            assertFalse(reload(a).wake);
            p.samples=new float[3][31][WakePhrase.DIM];
            p.save(a,true);
            assertTrue(reload(a).wake);
            Profile.mute(a);
            assertFalse(reload(a).wake);
            p.palette=2;p.save(a,false);
            assertFalse(reload(a).wake);
            assertEquals(2,reload(a).palette);
            p.save(a,true);
            assertTrue(reload(a).wake);
            p.show=false;p.save(a,false);
            assertFalse(reload(a).wake);
            p.samples=null;p.save(a,false);
            assertNull(reload(a).samples);
            File preferences=new File(a.getNoBackupFilesDir(),"hable-preferences");
            try(var f=new FileOutputStream(preferences)){f.write(3);}
            Profile safe=reload(a);
            assertFalse(safe.voice);assertFalse(safe.system);assertFalse(safe.wake);
        }
    }

    @Test public void lockClosesThePanelAndInvalidatesDispatch() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            controller.windowFocusChanged(true);
            FrameLayout root=(FrameLayout)a.getWindow().getDecorView();
            Hable.Dock dock=new Hable.Dock(a,root);
            flush();
            assertSame(dock.touch,a.getWindow().getCallback());
            assertNull(dock.mic);
            dock.open(false);
            assertNotNull(dock.panel);
            HablePanel panel=dock.panel;
            assertTrue(panel.isShowing());
            Shadows.shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
            dock.update();
            assertFalse(panel.isShowing());
            dock.open(false);assertFalse(panel.isShowing());
            assertNull(dock.mic);
            assertTrue(Hable.run(a,Command.parse("turn on lighting"),null).contains("changed"));
            Shadows.shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
            assertTrue(Hable.run(a,Command.parse("open settings"),"stale").contains("changed"));
            dock.close();
            assertSame(dock.original,a.getWindow().getCallback());
        }
    }

    @Test public void closingBeforeProfileLoadDoesNotReattach() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            FrameLayout root=(FrameLayout)a.getWindow().getDecorView();
            int count=root.getChildCount();
            for(int i=0;i<100;i++) new Hable.Dock(a,root).close();
            flush();
            assertEquals(count,root.getChildCount());
        }
    }
}
