package com.newtube.mobile.ui.hable;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import com.newtube.mobile.ui.search.GlowEditText;
import com.newtube.mobile.ui.designsystem.CommandGlass;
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
        int height=width>600?380:760;
        for(int pass=0;pass<2;pass++){
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
            root.layout(0,0,width,height);
        }
        Bitmap b=Bitmap.createBitmap(width*3,root.getHeight()*3,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        c.drawColor(0xff0a0c15);c.scale(3,3);
        root.draw(c);
        save(b,name);
        b.recycle();
    }

    @Test public void activePanelUsesSensorAndLandscapePlacement() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Profile p=new Profile();
            p.design=HableOrb.HALO;p.motion=false;
            for(int width:new int[]{380,816}){
                HablePanel panel=new HablePanel(controller.get(),p);
                panel.show();
                View root=panel.findViewById(android.R.id.content);
                HableOrb lens=ReflectionHelpers.getField(panel,"orb");
                CommandGlass field=ReflectionHelpers.getField(panel,"field");
                assertEquals(View.GONE,field.getVisibility());
                assertTrue(lens.isFocusable());
                render(root,width,"hable-"+(width==380?"portrait":"landscape"));
                assertEquals(width*.5,lens.getX()+lens.getWidth()*.5,.51);
                assertEquals(width==380?760*.83:380*.80,lens.getY()+lens.getHeight()*.5,.51);
                assertEquals(HableOrb.State.STILL,ReflectionHelpers.getField(lens,"mode"));
                assertTrue(lens.performClick());
                render(root,width,"hable-editor-"+(width==380?"portrait":"landscape"));
                assertEquals(View.VISIBLE,field.getVisibility());
                assertEquals(1,field.getScaleX(),0);
                assertTrue(field.getX()>=14);
                assertTrue(field.getWidth()<=358);
                assertEquals(width/2f,field.getX()+field.getWidth()*.5f,.6f);
                assertTrue(field.getY()+field.getHeight()<=lens.getY());
                assertEquals(HableOrb.State.STILL,ReflectionHelpers.getField(lens,"mode"));
                panel.dismiss();
            }
        }
    }

    @Test public void confirmationAndDismissalNeverApplyUnapprovedChanges() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            Cinema.prefs(a).edit().putBoolean("edges",false).commit();
            Profile profile=new Profile();
            profile.motion=false;
            assertFalse(profile.wake);assertFalse(profile.voice);assertFalse(profile.system);
            HablePanel dialog=new HablePanel(a,profile);
            dialog.show();
            EditText input=ReflectionHelpers.getField(dialog,"input");
            TextView send=ReflectionHelpers.getField(dialog,"send");
            TextView status=ReflectionHelpers.getField(dialog,"status");
            HableOrb orb=ReflectionHelpers.getField(dialog,"orb");
            assertTrue(orb.performClick());
            assertFalse(send.isEnabled());
            assertEquals(View.INVISIBLE,send.getVisibility());
            render(dialog.findViewById(android.R.id.content),358,"hable-input");
            input.setText("turn on lighting");
            send.performClick();
            assertEquals("Confirm",send.getText().toString());
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            input.setText("turn off lighting");
            assertEquals("Send command",send.getContentDescription());
            send.performClick();
            dialog.onWindowFocusChanged(false);
            assertEquals("Send command",send.getContentDescription());
            input.setText("turn on lighting");
            send.performClick();
            ReflectionHelpers.setField(dialog,"expires",-1L);
            send.performClick();
            assertTrue(status.getText().toString().contains("expired"));
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            assertTrue(orb.performClick());
            ReflectionHelpers.setField(dialog,"target","other player");
            send.performClick();
            assertTrue(status.getText().toString().contains("changed"));
            assertTrue(orb.performClick());
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            input.setText("turn on lighting");
            send.performClick();
            send.performClick();
            assertTrue(Cinema.prefs(a).getBoolean("edges",false));
            assertTrue(orb.performClick());
            input.setText("turn off lighting");
            send.performClick();
            dialog.dismiss();
            send.performClick();
            assertTrue(Cinema.prefs(a).getBoolean("edges",false));
        }
    }

    @Test public void offlineDraftsRequireChoiceAndConfirmation() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            Cinema.prefs(a).edit().putBoolean("edges",false).commit();
            Profile profile=new Profile();
            profile.motion=false;
            HablePanel dialog=new HablePanel(a,profile);
            dialog.show();
            EditText input=ReflectionHelpers.getField(dialog,"input");
            TextView send=ReflectionHelpers.getField(dialog,"send");
            TextView status=ReflectionHelpers.getField(dialog,"status");
            dialog.reviewOffline("go forward ten seconds","दस सेकंड पीछे जाओ");
            assertEquals("",input.getText().toString());
            assertFalse(send.isEnabled());
            assertTrue(status.performClick());
            assertEquals("go forward ten seconds",input.getText().toString());
            assertTrue(status.performClick());
            assertEquals("दस सेकंड पीछे जाओ",input.getText().toString());
            render(dialog.findViewById(android.R.id.content),320,"hable-compare");
            Bitmap submit=Bitmap.createBitmap(send.getWidth(),send.getHeight(),Bitmap.Config.ARGB_8888);
            send.draw(new Canvas(submit));
            int ink=0;
            int cx=submit.getWidth()/2,cy=submit.getHeight()/2;
            for(int y=cy-11;y<=cy+11;y++)for(int x=cx-11;x<=cx+11;x++){
                if(Color.red(submit.getPixel(x,y))<100 && Color.alpha(submit.getPixel(x,y))>180)ink++;
            }
            submit.recycle();
            assertTrue("The centered Send arrow must be visible",ink>18);
            input.setText("pause");
            assertFalse(status.isClickable());
            dialog.reviewOffline("pause","pause मत करो");
            assertFalse(send.isEnabled());
            assertFalse(status.isClickable());
            dialog.reviewOffline("turn on lighting",null);
            assertTrue(send.isEnabled());
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            send.performClick();
            assertEquals("Confirm",send.getText().toString());
            assertFalse(Cinema.prefs(a).getBoolean("edges",false));
            dialog.dismiss();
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
            HableOrb orb=ReflectionHelpers.getField(dialog,"orb");
            assertTrue(orb.performClick());
            input.setText("cancel");
            TextView send=ReflectionHelpers.getField(dialog,"send");
            send.performClick();
            assertFalse(dialog.isShowing());
        }
    }

    @Test public void orbTogglesAnAccessibleSearchEditorWithoutAccidentalSubmission() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            Cinema.prefs(a).edit().putBoolean("edges",false).commit();
            for(int surface=0;surface<3;surface++){
                Profile p=new Profile();
                p.surface=surface;p.reduceTransparency=surface==2;p.motion=false;
                HablePanel dialog=new HablePanel(a,p);
                dialog.show();
                try{
                    View root=dialog.findViewById(android.R.id.content);
                    HableOrb orb=ReflectionHelpers.getField(dialog,"orb");
                    GlowEditText query=ReflectionHelpers.getField(dialog,"input");
                    CommandGlass field=ReflectionHelpers.getField(dialog,"field");
                    TextView send=ReflectionHelpers.getField(dialog,"send");
                    TextView status=ReflectionHelpers.getField(dialog,"status");
                    assertEquals(View.GONE,field.getVisibility());
                    assertEquals(View.GONE,status.getVisibility());
                    render(root,360,"hable-orb-first-"+surface);
                    assertTrue(orb.performClick());
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                    render(root,360,"hable-empty-"+surface);
                    assertTrue(query.hasFocus());
                    assertFalse(query.isSaveEnabled());
                    assertTrue((query.getImeOptions() & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0);
                    assertFalse(send.isEnabled());
                    assertTrue(send.getFilterTouchesWhenObscured());
                    query.setText("turn on lighting"+" ".repeat(145));
                    assertEquals(0,query.length());
                    assertFalse(send.isEnabled());
                    assertTrue(query.isAttachedToWindow());
                    query.append("turn on lighting");
                    assertNotNull("Typing glow should color the command",query.getPaint().getShader());
                    assertTrue(send.isEnabled());
                    assertEquals(View.VISIBLE,send.getVisibility());
                    assertEquals(HableOrb.State.THINKING,ReflectionHelpers.getField(orb,"mode"));
                    render(root,360,"hable-typing-"+surface);
                    assertTrue(send.getWidth()>=48 && send.getHeight()>=48);
                    query.onEditorAction(EditorInfo.IME_ACTION_GO);
                    query.onEditorAction(EditorInfo.IME_ACTION_GO);
                    assertEquals("Confirm",send.getText().toString());
                    assertFalse(Cinema.prefs(a).getBoolean("edges",false));
                    query.setText("");
                    assertFalse(send.isEnabled());
                    assertNull(query.getPaint().getShader());
                    assertNull(ReflectionHelpers.getField(dialog,"awaiting"));
                    assertEquals(HableOrb.State.STILL,ReflectionHelpers.getField(orb,"mode"));
                    assertEquals(View.GONE,status.getVisibility());
                    View stage=ReflectionHelpers.getField(dialog,"stage");
                    stage.performClick();assertFalse(dialog.isShowing());
                } finally {
                    dialog.dismiss();
                }
            }
        }
    }

    @Test public void compactKeyboardLeavesTheCommandAccessible() throws Exception {
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Profile p=new Profile();
            p.motion=false;
            HablePanel dialog=new HablePanel(controller.get(),p);
            dialog.show();
            View root=dialog.findViewById(android.R.id.content);
            HableOrb orb=ReflectionHelpers.getField(dialog,"orb");
            CommandGlass field=ReflectionHelpers.getField(dialog,"field");
            orb.performClick();
            for(int height:new int[]{96,240,112,480}){
                root.measure(View.MeasureSpec.EXACTLY|580,View.MeasureSpec.EXACTLY|height);
                root.layout(0,0,580,height);
                assertTrue(field.getY()>=0 && field.getY()+field.getHeight()<=height);
                assertEquals(height<132 ? View.INVISIBLE:View.VISIBLE,orb.getVisibility());
            }
            dialog.dismiss();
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
