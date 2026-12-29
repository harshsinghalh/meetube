package com.newtube.mobile.ui.hable;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import com.newtube.mobile.cinema.Cinema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, qualifiers="w360dp-h720dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HablePanelStressTest {
    private static void resize(View root,int w,int h) {
        for(int pass=0;pass<2;pass++){
            root.measure(View.MeasureSpec.EXACTLY|w,View.MeasureSpec.EXACTLY|h);
            root.layout(0,0,w,h);
        }
    }

    @Test public void rapidDismissalsCannotCommitStaleSpeechOrTypedCommands() {
        try(var owner=Robolectric.buildActivity(Activity.class).setup()){
            Activity host=owner.get();
            Cinema.prefs(host).edit().putBoolean("edges",false).commit();
            Profile profile=new Profile();
            profile.design=HableOrb.HALO;
            profile.motion=false;
            int[] widths={280,320,360,411};
            for(int i=0;i<200;i++){
                int width=widths[(i/8)%widths.length];
                HablePanel dialog=new HablePanel(host,profile);
                dialog.show();
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                View root=dialog.findViewById(android.R.id.content);
                HableOrb orb=ReflectionHelpers.getField(dialog,"orb");
                TextView send=ReflectionHelpers.getField(dialog,"send");
                TextView status=ReflectionHelpers.getField(dialog,"status");
                EditText input=ReflectionHelpers.getField(dialog,"input");
                try{
                    resize(root,width,720);
                    assertEquals("",input.getText().toString());
                    assertFalse(send.isEnabled());
                    switch(i%4){
                        case 0:
                            assertTrue(orb.performClick());
                            input.setText("turn on lighting");
                            break;
                        case 1:
                            dialog.reviewOffline("go forward ten seconds","दस सेकंड पीछे जाओ");
                            assertFalse(send.isEnabled());
                            assertTrue(status.performClick());
                            break;
                        case 2:
                            dialog.reviewOffline("turn on lighting",null);
                            assertTrue(send.performClick());
                            assertNotNull(ReflectionHelpers.getField(dialog,"awaiting"));
                            break;
                        default:
                            dialog.reviewOffline("pause","pause मत करो");
                            assertFalse(send.isEnabled());
                    }
                    // Exercise resized windows. OS rotation and lifecycle recreation need device tests.
                    if((i/4)%2==0)resize(root,720,360);
                    else resize(root,width,720);
                    assertTrue("Attached at turn "+i,input.isAttachedToWindow());
                    if(send.isEnabled()){
                        assertTrue(send.getWidth()>=48);
                        assertTrue(send.getHeight()>=48);
                    }
                }finally{
                    dialog.dismiss();
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                }
                assertFalse(dialog.isShowing());
                assertNull(ReflectionHelpers.getField(dialog,"awaiting"));
                assertFalse(input.isAttachedToWindow());
                send.performClick();
                status.performClick();
                assertFalse("Dismissed turn "+i,Cinema.prefs(host).getBoolean("edges",false));
            }
        }
    }
}
