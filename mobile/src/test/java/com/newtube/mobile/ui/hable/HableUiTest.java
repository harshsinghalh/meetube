package com.newtube.mobile.ui.hable;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import com.newtube.mobile.cinema.Cinema;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HableUiTest {
    private static void save(Bitmap image,String name) throws Exception {
        String output=System.getenv("JOI_CAPTURES");
        if(output==null)return;
        try(var out=new FileOutputStream(new File(output,name+".png"))){
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
        }
    }
    private static void render(View root,int width,String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(620,View.MeasureSpec.AT_MOST));
        root.layout(0,0,width,root.getMeasuredHeight());
        Bitmap b=Bitmap.createBitmap(width*3,root.getHeight()*3,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        c.drawColor(0xff0a0c15);c.scale(3,3);
        root.draw(c);
        save(b,name);
        b.recycle();
    }

    @Test public void confirmationAndDismissalNeverApplyUnapprovedChanges() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            Cinema.prefs(a).edit().putBoolean("edges",false).commit();
            Profile profile=new Profile();
            assertFalse(profile.wake);assertFalse(profile.voice);assertFalse(profile.system);
            HablePanel dialog=new HablePanel(a,profile);
            dialog.show();
            EditText input=ReflectionHelpers.getField(dialog,"input");
            TextView send=ReflectionHelpers.getField(dialog,"send");
            TextView status=ReflectionHelpers.getField(dialog,"status");
            render(dialog.findViewById(android.R.id.content),358,"hable-input");
            input.setText("turn on lighting");
            send.performClick();
            assertEquals("Confirm",send.getText().toString());
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            input.setText("turn off lighting");
            assertEquals("Go",send.getText().toString());
            send.performClick();
            dialog.onWindowFocusChanged(false);
            assertEquals("Go",send.getText().toString());
            input.setText("turn on lighting");
            send.performClick();
            ReflectionHelpers.setField(dialog,"expires",-1L);
            send.performClick();
            assertTrue(status.getText().toString().contains("changed"));
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            input.setText("turn on lighting");
            send.performClick();
            send.performClick();
            assertTrue(Cinema.prefs(a).getBoolean("edges",false));
            input.setText("turn off lighting");
            send.performClick();
            dialog.dismiss();
            send.performClick();
            assertTrue(Cinema.prefs(a).getBoolean("edges",false));
        }
    }

    @Test public void compactVoiceFallbackAndUnavailableService() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            Profile p=new Profile();
            p.voice=true;p.wake=true;
            HablePanel dialog=new HablePanel(a,p);
            dialog.show();
            dialog.startVoice(true);
            TextView status=ReflectionHelpers.getField(dialog,"status");
            assertFalse(status.getText().toString().equals("Listening"));
            assertNull(ReflectionHelpers.getField(dialog,"recognition"));
            render(dialog.findViewById(android.R.id.content),298,"hable-compact");
            EditText input=ReflectionHelpers.getField(dialog,"input");
            input.setText("cancel");
            TextView send=ReflectionHelpers.getField(dialog,"send");
            send.performClick();
            assertFalse(dialog.isShowing());
        }
    }

    @Test public void lensRendersAllPalettesAndHandlesExtremeSignals() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            HableOrb orb=new HableOrb(controller.get());
            int size=200;
            orb.layout(0,0,size,size);
            Bitmap b=Bitmap.createBitmap(6*size,3*size,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(b);
            c.drawColor(0xff0a0c15);
            for(int tone=0;tone<3;tone++){
                orb.style(tone,false);
                for(HableOrb.State state:HableOrb.State.values()){
                    orb.state(state);orb.armed(state==HableOrb.State.STILL);
                    orb.signal(Float.NaN);orb.signal(Float.POSITIVE_INFINITY);
                    orb.signal(16);
                    ReflectionHelpers.setField(orb,"phase",state.ordinal()*1.15+.26);
                    c.save();c.translate(size*state.ordinal(),size*tone);
                    orb.draw(c);c.restore();
                    assertNotEquals(0xff0a0c15,b.getPixel(size*state.ordinal()+size/2,size*tone+size/2));
                }
            }
            save(b,"hable-states");b.recycle();
        }
    }
}
