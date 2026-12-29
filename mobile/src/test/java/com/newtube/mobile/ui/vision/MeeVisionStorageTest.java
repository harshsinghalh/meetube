package com.newtube.mobile.ui.vision;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w411dp-h884dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MeeVisionStorageTest {
    @Test public void saveReloadAndSafeguardActiveLook()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        Look look=new Look();
        assertFalse(GradeStore.read(app).enabled);
        look.apply(4);look.split=true;look.quality=0;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        GradeStore.preset(look,out);
        assertEquals(look.encode(),GradeStore.preset(new ByteArrayInputStream(out.toByteArray())).encode());
        assertThrows(IOException.class,()->GradeStore.preset(new ByteArrayInputStream(new byte[4097])));
        look.lut=GradeStore.add(app,look.compile(17,null,null),"Sky\u202e\t#1");
        assertEquals("Sky#1",GradeStore.library(app).get(look.lut));
        GradeStore.save(app,look);
        assertTrue(GradeStore.read(app).split);
        assertEquals(17,GradeStore.load(app,look.lut).n);
        assertThrows(IOException.class,()->GradeStore.preset(look,out));
        assertThrows(IOException.class,()->GradeStore.remove(app,look.lut));
        GradeStore.save(app,new Look());
        GradeStore.remove(app,look.lut);
        assertThrows(IOException.class,()->GradeStore.save(app,look));
        assertFalse(GradeStore.read(app).enabled);
        assertThrows(IOException.class,()->GradeStore.load(app,"../file"));
        try(FileOutputStream f=new FileOutputStream(new File(GradeStore.home(app),GradeStore.ACTIVE))){
            f.write("corrupted".getBytes(StandardCharsets.UTF_8));
        }
        assertFalse(GradeStore.read(app).enabled);
    }
    private static View locate(View v,String label){
        if(v instanceof TextView t&&label.contentEquals(t.getText()))return v;
        if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){
            View x=locate(g.getChildAt(n),label);
            if(x!=null)return x;
        }
        return null;
    }
    private static void await(BooleanSupplier ready)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(35);
        do{
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(40,TimeUnit.MILLISECONDS);
            if(ready.getAsBoolean())return;
            Thread.sleep(12);
        }while(System.nanoTime()<end);
        fail("No response from editor");
    }
    private static void capture(View root,String file)throws Exception{
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
        int width=411,height=840;
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        Bitmap b=Bitmap.createBitmap(width*2,height*2,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        c.scale(2,2);root.draw(c);
        assertNotEquals(Color.TRANSPARENT,b.getPixel(100,100));
        String dir=System.getenv("JOI_CAPTURES");
        if(dir!=null)try(var out=new FileOutputStream(new File(dir,file+".png"))){
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        b.recycle();
    }
    @Test public void editorRendersAllPanelsRetainsPreviewAndSaves()throws Exception{
        try(var controller=Robolectric.buildActivity(VisionStudio.class).setup()){
            VisionStudio activity=controller.get();
            View root=activity.findViewById(android.R.id.content);
            await(()->locate(root,"Manual")!=null);
            Object original=ReflectionHelpers.getField(activity,"preview");
            View firstTile=locate(root,"Nature Ultra");
            assertTrue(locate(root,"Manual").performClick());
            for(int i=0;i<240;i++){
                View tile=locate(root,i%2==0?"Nature Ultra":"Analog Film");
                assertTrue(tile.performClick());
                assertTrue(tile.isSelected());
                assertSame(firstTile,locate(root,"Nature Ultra"));
                assertSame(original,ReflectionHelpers.getField(activity,"preview"));
            }
            assertTrue(locate(root,"Nature Ultra").performClick());
            await(()->ReflectionHelpers.getField(ReflectionHelpers.getField(activity,"preview"),"after")!=null);
            for(String tab:new String[]{"Looks","Match","Adjust","Library","Export"}){
                assertTrue(locate(root,tab).performClick());
                Object preview=ReflectionHelpers.getField(activity,"preview");
                assertSame(original,preview);
                assertNotNull(ReflectionHelpers.getField(preview,"before"));
                assertNotNull(ReflectionHelpers.getField(preview,"after"));
                capture(root,"vision-"+tab);
            }
            assertTrue(locate(root,"Use in all players").performClick());
            await(activity::isFinishing);
            assertEquals(2,GradeStore.read(activity).profile);
        }
    }
}
