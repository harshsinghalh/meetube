package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.view.View;
import android.widget.ImageView;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JoiEditorTest {
    @Test public void defaultsDoNotCopyTitlesOrLogos() {
        Application a=org.robolectric.RuntimeEnvironment.getApplication();
        JoiStyle s=new JoiStyle();
        s.put("title","Private title");
        s.put("logo","content://images/42");
        s.put("c0",0xff3399ff);
        s.save(a,"album",true,false);
        assertEquals("",JoiStyle.read(a,"other").string("title"));
        assertEquals("",JoiStyle.read(a,"other").string("logo"));
        assertEquals(0xff3399ff,JoiStyle.read(a,"other").color(0,0));
        assertEquals("Private title",JoiStyle.read(a,"album").string("title"));
        s.put("c0",0xffbb66ff);
        s.save(a,"playlist",false,false);
        assertEquals(0xff3399ff,JoiStyle.read(a,"album").color(0,0));
        s.save(a,"playlist",false,true);
        assertEquals(0xff3399ff,JoiStyle.read(a,"playlist").color(0,0));
        assertEquals(0,new JoiStyle("broken").get("filter"));
    }

    @Test public void editUndoRedoAndPreviewAllPages() throws Exception {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            a.setTheme(R.style.Theme_NewTube);
            Joi.Option.MOTION.set(a,0);
            MeeTuneAdapter.Host host=(MeeTuneAdapter.Host)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{MeeTuneAdapter.Host.class},(o,m,args)->null);
            MeeTuneAdapter.Row row=new MeeTuneAdapter.Row(MeeTuneAdapter.HEADER);
            MusicApi.Item head=new MusicApi.Item(),track=new MusicApi.Item();
            head.title="Echoes of the ocean"; head.artist="North Shore"; head.meta="Album • Waves • 2026";
            head.phoneSave=true;
            track.title="By the water"; track.videoId="1";
            row.item=head;
            row.siblings=Arrays.asList(track,track,track);
            int[] saves={0};
            JoiEditor dialog=new JoiEditor(a,host,row,"MPREtest",logo->{},()->saves[0]++);
            dialog.show();
            View root=ReflectionHelpers.getField(dialog,"root");
            View done=ReflectionHelpers.getField(dialog,"done");
            assertFalse(done.isEnabled());
            ReflectionHelpers.callInstanceMethod(dialog,"set",ReflectionHelpers.ClassParameter.from(String.class,"size"),
                    ReflectionHelpers.ClassParameter.from(Object.class,8));
            assertTrue(done.isEnabled());
            ((View)ReflectionHelpers.getField(dialog,"undo")).performClick();
            assertFalse(done.isEnabled());
            ((View)ReflectionHelpers.getField(dialog,"redo")).performClick();
            assertTrue(done.isEnabled());
            JoiAlbum album=ReflectionHelpers.getField(dialog,"album");
            JoiArtwork art=ReflectionHelpers.getField(album,"art");
            String path=System.getenv("JOI_CAPTURES");
            if(path!=null) {
                Bitmap cover=BitmapFactory.decodeFile(path+"/cover.jpg");
                ((ImageView)art.getChildAt(0)).setImageBitmap(cover);
                ((JoiArtwork.Detail)ReflectionHelpers.getField(album,"strip")).bitmap(cover);
            }
            for(int i=0;i<10;i++) {
                ReflectionHelpers.callInstanceMethod(dialog,"showPage",ReflectionHelpers.ClassParameter.from(int.class,i%5));
                int width=i<5?405:320, height=i<5?876:568;
                root.measure(View.MeasureSpec.EXACTLY|width, View.MeasureSpec.EXACTLY|height);
                root.layout(0,0,width,height);
                android.widget.LinearLayout tabs=ReflectionHelpers.getField(dialog,"tabs");
                View tab=tabs.getChildAt(i%5);
                View rail=(View)tabs.getParent();
                assertTrue(tab.isSelected());
                assertTrue("left edge, tab "+i, tab.getLeft()>=rail.getScrollX());
                assertTrue("right edge, tab "+i, tab.getRight()<=rail.getScrollX()+rail.getWidth());
                View preview=ReflectionHelpers.getField(dialog,"preview");
                assertTrue(preview.getScaleY()>.2f);
                assertTrue(preview.getScaleY()<1f);
                if(path!=null) {
                    Bitmap frame=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                    root.draw(new Canvas(frame));
                    try(FileOutputStream stream=new FileOutputStream(path+"/editor"+i+".png")) {
                        frame.compress(Bitmap.CompressFormat.PNG,100,stream);
                    }
                }
            }
            assertEquals(0,JoiStyle.read(a,"MPREtest").get("size"));
            done.performClick();
            assertEquals(1,saves[0]);
            assertEquals(8,JoiStyle.read(a,"MPREtest").get("size"));
            JoiEditor cancelled=new JoiEditor(a,host,row,"MPREtest",logo->{},()->saves[0]++);
            cancelled.show();
            cancelled.photo("content://art/42",true);
            cancelled.cancel();
            assertEquals(1,saves[0]);
            assertEquals("",JoiStyle.read(a,"MPREtest").string("logo"));
        }
    }
}
