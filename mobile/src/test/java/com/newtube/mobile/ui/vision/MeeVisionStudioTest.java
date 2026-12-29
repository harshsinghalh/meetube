package com.newtube.mobile.ui.vision;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import com.newtube.mobile.ui.designsystem.GlassTheme;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/** Actual editor views at three window sizes. No document provider, network or account. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w360dp-h800dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MeeVisionStudioTest {
    private static View find(View v,String name){
        if((v instanceof TextView text && name.contentEquals(text.getText())) ||
                name.equals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            View child=find(group.getChildAt(i),name);
            if(child!=null)return child;
        }
        return null;
    }
    private static View loaded(VisionStudio studio) throws Exception{
        View root=studio.findViewById(android.R.id.content);
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(35);
        while(find(root,"Looks")==null && System.nanoTime()<deadline){
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(40,TimeUnit.MILLISECONDS);
            Thread.sleep(12);
        }
        assertNotNull(find(root,"Looks"));
        return root;
    }
    private static void layout(View root,int w,int h){
        for(int i=0;i<2;i++){
            root.measure(View.MeasureSpec.EXACTLY|w,View.MeasureSpec.EXACTLY|h);
            root.layout(0,0,w,h);
        }
    }
    private static void capture(View root,String name)throws Exception{
        String output=System.getenv("JOI_CAPTURES");
        if(output==null)return;
        Bitmap frame=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(frame));
        try(var file=new FileOutputStream(new File(output,"vision-"+name+".png"))){
            assertTrue(frame.compress(Bitmap.CompressFormat.PNG,100,file));
        }finally{frame.recycle();}
    }
    private static void portrait(VisionStudio studio,View root,String name)throws Exception{
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
        bounds(studio,root,360,800);
        capture(root,"360-"+name);
    }
    private static void click(View root,String label){
        View item=find(root,label);
        assertNotNull(label,item);
        if (item instanceof android.widget.CompoundButton toggle) {
            // performClick returns whether a click listener ran. A Switch with
            // only an OnCheckedChangeListener toggles even when it returns false.
            boolean before = toggle.isChecked();
            toggle.performClick();
            assertNotEquals(label, before, toggle.isChecked());
        } else {
            assertTrue(label,item.performClick());
        }
    }
    private static void bounds(VisionStudio studio,View root,int w,int h){
        layout(root,w,h);
        for(String name:new String[]{"Looks","Match","Adjust","Library","Export","Done","Reset","Use in all players"}){
            View item=find(root,name);
            assertNotNull(name,item);
            assertTrue(name+" tap area",item.getHeight()>=48 && item.getWidth()>=48);
        }
        ScrollView scroll=ReflectionHelpers.getField(studio,"scroll");
        assertTrue("The last control must be reachable above the action bar",
                scroll.getHeight()-scroll.getPaddingBottom()>=48);
        Rect button=new Rect();
        assertTrue(find(root,"Use in all players").getGlobalVisibleRect(button));
        assertTrue(button.height()>=48);
        Rect viewport=new Rect();
        assertTrue(scroll.getGlobalVisibleRect(viewport));
        viewport.bottom-=scroll.getPaddingBottom();
        assertFalse("Action button must stay clear of the controls", Rect.intersects(button,viewport));
    }

    @Test public void themeAndTypographyChangesKeepEditedGradeWithoutApplyingIt() throws Exception{
        try(var controller=Robolectric.buildActivity(VisionStudio.class).setup()){
            VisionStudio studio=controller.get();
            String before=GradeStore.read(studio).encode();
            View root=loaded(studio);
            portrait(studio,root,"default");
            click(root,"Analog Film");
            portrait(studio,root,"profiles");
            click(root,"Adjust");
            portrait(studio,root,"adjust");
            click(root,"Looks");
            Look draft=ReflectionHelpers.getField(studio,"look");
            assertEquals(3,draft.profile);
            click(root,"Editor appearance");
            for(String name:new String[]{"Midnight","Sky","AMOLED"}){
                click(root,name);
                layout(root,360,800);
                assertTrue(find(root,name).isSelected());
                GlassTheme theme=ReflectionHelpers.getField(studio,"theme");
                assertEquals(name.equals("Sky"),theme.light);
                assertEquals(name.equals("AMOLED"),theme.amoled);
                capture(root,"appearance-"+name);
            }
            click(root,"Reduce transparency");
            click(root,"Use system font");
            click(root,"Animate controls");
            GlassTheme theme=ReflectionHelpers.getField(studio,"theme");
            assertTrue(theme.solid);assertFalse(theme.animate);
            click(root,"Back");
            portrait(studio,root,"profiles-solid");
            assertTrue(find(root,"Analog Film").isSelected());
            assertSame(draft,ReflectionHelpers.getField(studio,"look"));
            assertEquals(before,GradeStore.read(studio).encode());
            click(root,"Adjust");
            portrait(studio,root,"adjust-solid");
            for(String knob:Look.KNOBS)assertNotNull(knob,find(root,knob));
            GradeSlider slider=instrument(root,"Exposure");
            assertNotNull(slider);
            assertTrue(slider.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT,new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT)));
            assertEquals(1,draft.v[9]);
            click(root,"Looks");
            click(root,"Adaptive");
            click(root,"Export");
            click(root,"Choose a look");
            assertTrue(find(root,"Looks").isSelected());
            assertEquals(before,GradeStore.read(studio).encode());
        }
    }
    private static GradeSlider instrument(View v,String label){
        if(v instanceof GradeSlider slider && label.equals(slider.getContentDescription()))return slider;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            GradeSlider child=instrument(group.getChildAt(i),label);
            if(child!=null)return child;
        }
        return null;
    }

    private void checkSize(int width,int height)throws Exception{
        try(var controller=Robolectric.buildActivity(VisionStudio.class).setup()){
            VisionStudio studio=controller.get();
            View root=loaded(studio);
            click(root,"Nature Ultra");
            bounds(studio,root,width,height);
            capture(root,width+"-profiles");
            click(root,"Adjust");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
            bounds(studio,root,width,height);
            capture(root,width+"-adjust");
        }
    }
    @Test @Config(qualifiers="w280dp-h560dp-port-mdpi")
    public void narrowEditorKeepsControlsReachable()throws Exception{checkSize(280,560);}

    @Test @Config(qualifiers="w720dp-h360dp-land-mdpi")
    public void landscapeRetainsPreviewBesideControls()throws Exception{checkSize(720,360);}
}
