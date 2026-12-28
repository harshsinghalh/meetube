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

    @Test public void changeStyleAndPositionWithoutLosingTheFocusedControl() throws Exception {
        try(var controller=Robolectric.buildActivity(HableSettings.class).setup()) {
            HableSettings screen=controller.get();
            View root=screen.findViewById(android.R.id.content);
            for(int i=0;i<500 && find(root,"Ember")==null;i++){
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(32,TimeUnit.MILLISECONDS);
                Thread.sleep(10);
            }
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
}
