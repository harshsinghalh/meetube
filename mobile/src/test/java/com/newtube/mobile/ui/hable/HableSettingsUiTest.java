package com.newtube.mobile.ui.hable;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HableSettingsUiTest {
    private View find(View view, String name) {
        if(view instanceof TextView t && name.contentEquals(t.getText())) return view;
        if(view instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++){
            View hit=find(g.getChildAt(i),name);
            if(hit!=null)return hit;
        }
        return null;
    }
    private View loaded(HableSettings screen) throws Exception {
        View root=screen.findViewById(android.R.id.content);
        for(int i=0;i<500 && find(root,"Ember")==null;i++){
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(32,TimeUnit.MILLISECONDS);
            Thread.sleep(10);
        }
        assertNotNull(find(root,"Ember"));
        return root;
    }
    @Test public void offlineChoiceSurvivesRecreationWithoutEnablingRecording() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()){
            HableSettings screen=controller.get();
            View root=loaded(screen);
            assertTrue(find(root,"Offline speech  ·  TinyASR").performClick());
            assertTrue(find(root,"Hinglish").performClick());
            assertTrue(find(root,"Hinglish").isSelected());
            controller.recreate();
            screen=controller.get();
            root=screen.findViewById(android.R.id.content);
            for(int i=0;i<500 && find(root,"Hinglish")==null;i++){
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(32,TimeUnit.MILLISECONDS);
                Thread.sleep(10);
            }
            assertTrue(find(root,"Hinglish").isSelected());
            Profile p=ReflectionHelpers.getField(screen,"p");
            assertEquals(3,p.engine);
            assertFalse(p.wake || p.voice || p.background || p.system);
            for(int width:new int[]{280,320,360,411,720}){
                int height=width==720?360:840;
                root.measure(View.MeasureSpec.EXACTLY|width,View.MeasureSpec.EXACTLY|height);
                root.layout(0,0,width,height);
                for(String name:new String[]{"Android","English","हिन्दी","Hinglish","Back"}){
                    View button=find(root,name);
                    assertTrue(name,button.getHeight()>=48 && button.getWidth()>=48);
                }
                String dest=System.getenv("JOI_CAPTURES");
                if(dest==null)continue;
                Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(b));
                try(var out=new FileOutputStream(new File(dest,"hable-offline-"+width+".png"))){
                    assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
                }
                b.recycle();
            }
            assertTrue(find(root,"Back").performClick());
            assertTrue(find(root,"TinyASR  ·  Hinglish")!=null);
            assertNull(find(root,"Hinglish"));
        }
    }

    @Test public void assignAllActivitiesAndPinWithoutChangingTheirSavedChoices() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()){
            HableSettings screen=controller.get();
            View root=loaded(screen);
            HableOrb orb=ReflectionHelpers.getField(screen,"orb");
            Profile profile=ReflectionHelpers.getField(screen,"p");
            assertTrue(find(root,"Universe").isSelected());
            String[] roles={"Listening","Working","Resting","After 30 s"};
            String[] names={"Galactic Spiral","Sagittarius A*","Tidal Collision","Supernova Shock"};
            for(int i=0;i<4;i++){
                View role=find(root,roles[i]);
                assertTrue(role.performClick());
                assertTrue(role.isSelected());
                assertTrue(find(root,names[i]).isSelected());
                int chosen=(i+1)%4;
                View tile=find(root,names[chosen]);
                assertTrue(tile.performClick());
                assertTrue(tile.isSelected());
                assertEquals(chosen,profile.scene(i));
                assertEquals(roles[i]+", "+names[chosen],role.getContentDescription());
                assertEquals(names[chosen]+", "+roles[i],tile.getContentDescription());
                assertEquals("Explore "+names[chosen],orb.getContentDescription());
            }
            View pin=find(root,"Pin one scene");
            View cycle=find(root,"Alternate resting scenes every 30 s");
            pin.performClick();
            assertTrue(profile.pinned());
            assertEquals(View.GONE,cycle.getVisibility());
            assertTrue(find(root,names[2]).performClick());
            for(int i=0;i<4;i++)assertEquals(2,profile.scene(i));
            assertFalse(profile.cycle());
            pin.performClick();
            assertFalse(profile.pinned());
            for(int i=0;i<4;i++)assertEquals((i+1)%4,profile.scene(i));
            assertTrue(profile.cycle());
            cycle.performClick();
            assertEquals(View.GONE,find(root,roles[3]).getVisibility());
            assertTrue(find(root,roles[2]).isSelected());
            assertFalse(profile.cycle());
            assertTrue(find(root,"Cosmos").performClick());
            assertEquals(View.GONE,((View)pin.getParent()).getVisibility());
            assertTrue(find(root,"Universe").performClick());
            assertEquals(View.VISIBLE,((View)pin.getParent()).getVisibility());
            assertSame(orb,ReflectionHelpers.getField(screen,"orb"));
            assertFalse(profile.voice || profile.wake || profile.background);
        }
    }

    @Test public void fullPreviewIsInteractiveAndDoesNotEditTheProfile() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()){
            HableSettings activity=controller.get();
            loaded(activity);
            HableOrb hero=ReflectionHelpers.getField(activity,"orb");
            Profile p=ReflectionHelpers.getField(activity,"p");
            assertTrue(hero.performClick());
            android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            View root=dialog.findViewById(android.R.id.content);
            assertTrue(find(root,"SUPERNOVA").performClick());
            assertNotNull(find(root,"04. SUPERNOVA SHOCK"));
            assertEquals(0,p.scene(0));
            assertFalse(p.voice || p.wake);
            for(int width:new int[]{360,740}){
                int height=width==360?800:340;
                root.measure(View.MeasureSpec.EXACTLY|width,View.MeasureSpec.EXACTLY|height);
                root.layout(0,0,width,height);
                assertTrue(find(root,"SUPERNOVA").getWidth()>=48);
                String dest=System.getenv("JOI_CAPTURES");
                if(dest!=null)try(var out=new FileOutputStream(new File(dest,"explorer-"+width+".png"))){
                    Bitmap b=Bitmap.createBitmap(width*2,height*2,Bitmap.Config.ARGB_8888);
                    Canvas c=new Canvas(b);
                    c.drawColor(0xff020308);c.scale(2,2);
                    root.draw(c);
                    assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
                    b.recycle();
                }
            }
            find(root,"Done").performClick();
            assertFalse(dialog.isShowing());
        }
    }

    @Test public void largeLabelsReflowWithoutClippingOrLosingTargets() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()){
            View root=loaded(controller.get());
            for(String group:new String[]{"Universe","Working","Tidal Collision"}){
                ViewGroup picker=(ViewGroup)find(root,group).getParent();
                for(int i=0;i<4;i++)((TextView)picker.getChildAt(i)).setTextSize(26);
                for(int width:new int[]{320,405,740}){
                    root.measure(View.MeasureSpec.EXACTLY|width,View.MeasureSpec.EXACTLY|876);
                    root.layout(0,0,width,876);
                    for(int i=0;i<4;i++){
                        TextView item=(TextView)picker.getChildAt(i);
                        assertTrue(item.getLeft()>=0 && item.getRight()<=picker.getWidth());
                        assertTrue(item.getTop()>=0 && item.getBottom()<=picker.getHeight());
                        assertTrue(item.getWidth()>=48 && item.getHeight()>=48);
                        assertEquals(item.getText()+" at "+width+" dp, cell "+item.getWidth(),1,item.getLineCount());
                        assertEquals(0,item.getLayout().getEllipsisCount(0));
                    }
                }
            }
        }
    }

    @Test public void changeStyleAndPositionWithoutLosingTheFocusedControl() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()) {
            HableSettings screen=controller.get();
            View root=loaded(screen);
            HableOrb orb=ReflectionHelpers.getField(screen,"orb");
            assertNotNull(orb);
            View ember=find(root,"Ember"),silver=find(root,"Silver");
            assertTrue(ember.performClick());
            assertTrue(ember.isSelected());
            assertFalse(silver.isSelected());
            assertTrue(silver.performClick());
            assertFalse(ember.isSelected());
            assertTrue(silver.isSelected());
            assertTrue(find(root,"Large").performClick());
            assertTrue(find(root,"Lower").performClick());
            assertSame(orb,ReflectionHelpers.getField(screen,"orb"));
            assertSame(ember,find(root,"Ember"));
            Profile profile=ReflectionHelpers.getField(screen,"p");
            assertEquals(2,profile.palette);
            assertEquals(.89f,profile.vertical,.001);
            for(int width:new int[]{320,405}){
                root.measure(View.MeasureSpec.EXACTLY|width,View.MeasureSpec.EXACTLY|876);
                root.layout(0,0,width,876);
                assertTrue(silver.getWidth()>=48 && silver.getHeight()>=48);
                assertEquals(78,orb.getWidth());
                String dest=System.getenv("JOI_CAPTURES");
                if(dest!=null)try(var f=new FileOutputStream(new File(dest,"hable-settings-"+width+".png"))){
                    Bitmap bitmap=Bitmap.createBitmap(width*2,1752,Bitmap.Config.ARGB_8888);
                    Canvas canvas=new Canvas(bitmap);
                    canvas.scale(2,2);
                    root.draw(canvas);
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,f));
                    bitmap.recycle();
                }
            }
        }
    }

    @Test public void surfacesApplyLiveWithoutEditingAssistantOrPermissions() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()){
            HableSettings activity=controller.get();
            View root=loaded(activity);
            Profile p=ReflectionHelpers.getField(activity,"p");
            assertTrue(find(root,"Working").performClick());
            assertTrue(find(root,"Supernova Shock").performClick());
            assertTrue(find(root,"Jelly").performClick());
            assertEquals(3,p.motionProfile);
            for(String label:new String[]{"Sky","AMOLED","Midnight"}){
                assertTrue(find(root,label).performClick());
                assertTrue(find(root,label).isSelected());
                assertTrue(find(root,"Working").isSelected());
                assertTrue(find(root,"Supernova Shock").isSelected());
                assertTrue(find(root,"Jelly").isSelected());
                assertFalse(p.wake || p.voice || p.background || p.system);
                HableViews ui=ReflectionHelpers.getField(activity,"ui");
                assertEquals(label.equals("Sky"),ui.theme.light);
                assertEquals(label.equals("AMOLED"),ui.theme.amoled);
                if(ui.theme.amoled)assertEquals(0xff000000,ui.theme.background);
                int width=405,height=876;
                root.measure(View.MeasureSpec.EXACTLY|width,View.MeasureSpec.EXACTLY|height);
                root.layout(0,0,width,height);
                assertTrue(find(root,"Done").getHeight()>=48);
                Bitmap b=Bitmap.createBitmap(width*2,height*2,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(b);c.scale(2,2);
                root.draw(c); // First draw starts the wallpaper transition.
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(480,TimeUnit.MILLISECONDS);
                root.draw(c);
                if(ui.theme.amoled)assertEquals(0xff000000,b.getPixel(2,420));
                String dest=System.getenv("JOI_CAPTURES");
                if(dest!=null)try(var out=new FileOutputStream(new File(dest,"hable-"+label+".png"))){
                    assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
                }
                b.recycle();
            }
            find(root,"Reduce transparency").performClick();
            find(root,"Use system font").performClick();
            find(root,"Animate while active").performClick();
            HableViews ui=ReflectionHelpers.getField(activity,"ui");
            assertTrue(p.reduceTransparency && p.systemFont && ui.theme.solid);
            assertFalse(p.motion);
            assertEquals(0,ui.theme.popMs);
            assertNull(find(root,"Jelly"));
            find(root,"Animate while active").performClick();
            assertTrue(find(root,"Jelly").isSelected());
        }
    }
}
