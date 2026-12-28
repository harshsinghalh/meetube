package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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
    private static View label(View root, String name) {
        if (root instanceof TextView && name.contentEquals(((TextView)root).getText())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)root;
            for (int i=0;i<group.getChildCount();i++) {
                View found=label(group.getChildAt(i),name);
                if (found!=null) return found;
            }
        }
        return null;
    }

    private static void tap(View root, String name) {
        View v=label(root,name);
        assertNotNull(name,v);
        while (!v.isClickable() && v.getParent() instanceof View) v=(View)v.getParent();
        assertTrue(name,v.isEnabled() && v.performClick());
    }

    @Test public void editorIsReachableFromAllSettingsEvenWithJoiOff() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            a.setTheme(R.style.Theme_NewTube);
            for (int enabled : new int[]{0,1}) {
                Joi.Option.ENABLE.set(a,enabled);
                for (int which : new int[]{MeeTuneSettings.SETTINGS,MeeTuneSettings.CUSTOMIZE,MeeTuneSettings.JOI}) {
                    int[] opened={0};
                    View root=MeeTuneSettings.page(a,which,id->opened[0]=id);
                    tap(root,"Joi editor");
                    assertEquals(MeeTuneSettings.JOI_EDITOR,opened[0]);
                    assertEquals(enabled,Joi.Option.ENABLE.value(a));
                }
            }
        }
    }

    @Test public void defaultsEditorNeedsNoPlaybackAndRespectsPlaylistOverrides() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            a.setTheme(R.style.Theme_NewTube);
            Joi.Option.MOTION.set(a,0);
            String local=MeeTuneLibrary.PLAYLIST+"saved";
            JoiStyle style=new JoiStyle();
            style.put("crop",3);
            style.save(a,local,false,false);
            MeeTuneAdapter.Host host=(MeeTuneAdapter.Host)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{MeeTuneAdapter.Host.class},(o,m,args)->{ throw new AssertionError(m); });
            int[] saves={0};
            MeeTuneAdapter.Row sample=JoiEditor.defaultsPreview(a);
            assertTrue(sample.item.art.startsWith("android.resource://"));
            android.graphics.drawable.Drawable cover=a.getDrawable(R.drawable.joi_afterglow);
            assertTrue(cover.getIntrinsicWidth()>0);
            Bitmap frame=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
            cover.setBounds(0,0,256,256);
            cover.draw(new Canvas(frame));
            assertNotEquals(frame.getPixel(132,90),frame.getPixel(132,248));
            frame.recycle();
            JoiEditor dialog=new JoiEditor(a,host,sample,null,
                    logo->fail("Unexpected picker"),()->saves[0]++);
            dialog.show();
            View root=ReflectionHelpers.getField(dialog,"root");
            assertNotNull(label(root,"Joi defaults"));
            assertNull(label(root,"Photo"));
            tap(root,"Framed");
            tap(root,"TITLE");
            assertNull(label(root,"Logo"));
            tap(root,"Two lines");
            assertFalse(MeeTune.prefs(a).contains(JoiStyle.DEFAULT));
            tap(root,"Done");
            assertEquals(1,saves[0]);
            assertEquals(1,JoiStyle.read(a,"MPREnew").get("crop"));
            assertEquals(1,JoiStyle.read(a,"VLnew").get("wrap"));
            assertEquals(3,JoiStyle.read(a,local).get("crop"));
            assertFalse(MeeTune.prefs(a).contains("joi_design:null"));
            assertFalse(MeeTune.prefs(a).contains("joi_cover:null"));
            JoiEditor cancelled=new JoiEditor(a,host,JoiEditor.defaultsPreview(a),null,
                    logo->fail("Unexpected picker"),()->saves[0]++);
            cancelled.show();
            View second=ReflectionHelpers.getField(cancelled,"root");
            tap(second,"Square");
            tap(second,"Cancel");
            assertEquals(1,saves[0]);
            assertEquals(1,JoiStyle.read(a,null).get("crop"));
        }
    }

    @Test public void albumsAndPlaylistsHaveAnIndependentEditorShortcut() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            a.setTheme(R.style.Theme_NewTube);
            Joi.Option.MOTION.set(a,0);
            assertFalse(MeeTuneActivity.designPage(null));
            assertFalse(MeeTuneActivity.designPage("UCartist"));
            int[] opened={0};
            for (String id:new String[]{"MPREa","VLb","PLc",MeeTuneLibrary.PLAYLIST+"empty"}) {
                assertTrue(MeeTuneActivity.designPage(id));
                MeeTuneAdapter.Row row=JoiEditor.defaultsPreview(a);
                row.siblings=java.util.Collections.emptyList();
                JoiAlbum album=new JoiAlbum(a,null,row,id,new JoiAlbum.Actions() {
                    public int height() { return 600; }
                    public int bottom() { return 145; }
                    public void tracks() { fail(); }
                    public void library() { fail(); }
                    public void artwork() { fail(); }
                    public void more(View view) { fail(); }
                    public void theme(JoiAlbum source,Joi.Palette colors) {}
                });
                assertNull(label(album,"Joi editor"));
                album.onEdit(()->opened[0]++);
                album.measure(View.MeasureSpec.EXACTLY|320, View.MeasureSpec.EXACTLY|600);
                album.layout(0,0,320,600);
                View button=label(album,"Joi editor");
                assertTrue(button.getLeft()>=0 && button.getRight()<=320 && button.getHeight()>=48);
                tap(album,"Joi editor");
            }
            assertEquals(4,opened[0]);
        }
    }

    @Test public void manualColorsAndFramingSurviveAutoAndOnlyOverridesStayPinned() {
        Application c=org.robolectric.RuntimeEnvironment.getApplication();
        JoiStyle global=new JoiStyle();
        global.put("crop",1);
        global.put("c0",0xffc3c3c3);
        global.save(c,null,false,false);
        JoiStyle page=JoiStyle.read(c,"VLmine");
        page.put("c0",0xfffdf1cd);
        page.put("zoom",34);
        page.put("contrast",28);
        page.put("motion",1);
        page.put("logo","content://private");
        page.put("title","private");
        page.automatic();
        page.save(c,"VLmine",false,false);
        global.put("crop",2);
        global.save(c,null,false,false);
        JoiStyle reopened=JoiStyle.read(c,"VLmine");
        assertEquals(2,reopened.get("crop"));
        assertEquals(0xfffdf1cd,reopened.get("c0"));
        assertEquals(34,reopened.get("zoom"));
        assertEquals(28,reopened.get("contrast"));
        assertEquals(0,reopened.get("motion"));
        assertEquals("",reopened.portable().string("logo"));
        assertEquals("",reopened.portable().string("title"));
        assertEquals(0xffc3c3c3,JoiStyle.read(c,"VLother").get("c0"));
        reopened.put("c0",0);
        reopened.save(c,"VLmine",false,false);
        assertEquals(0,JoiStyle.read(c,"VLmine").get("c0"));
        for (int i=0;i<500;i++) {
            page.look(i%JoiStyle.LOOKS.length);
            page.save(c,"VLmine",false,false);
            assertEquals(page.get("c4"),JoiStyle.read(c,"VLmine").get("c4"));
            assertEquals("private",JoiStyle.read(c,"VLmine").string("title"));
        }
    }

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
        s.put("useLogo",1);
        s.save(a,null,false,false);
        assertEquals("",JoiStyle.read(a,null).string("title"));
        assertEquals("",JoiStyle.read(a,null).string("logo"));
        assertEquals(0,JoiStyle.read(a,null).get("useLogo"));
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

    @Test public void revisitToolsWithoutRebuildingOrReplayingOldEdits() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            a.setTheme(R.style.Theme_NewTube);
            Joi.Option.MOTION.set(a,0);
            MeeTuneAdapter.Host host=(MeeTuneAdapter.Host)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{MeeTuneAdapter.Host.class},(o,m,args)->null);
            JoiEditor dialog=new JoiEditor(a,host,JoiEditor.defaultsPreview(a),null,
                    logo->fail("Unexpected picker"),()->fail("Unexpected save"));
            dialog.show();
            View root=ReflectionHelpers.getField(dialog,"root");
            View original=label(root,"Framed");
            assertNotNull(original);
            tap(root,"TITLE");
            assertNull(label(root,"Framed"));
            View wrap=label(root,"Two lines");
            assertNotNull(wrap);
            tap(root,"COLORS");
            tap(root,"FONTS");
            tap(root,"BACKGROUND");
            tap(root,"ARTWORK");
            assertSame(original,label(root,"Framed"));
            tap(root,"TITLE");
            assertSame(wrap,label(root,"Two lines"));
            tap(root,"Two lines");
            assertTrue(label(root,"Two lines").isSelected());
            tap(root,"ARTWORK");
            assertNotSame(original,label(root,"Framed"));
            tap(root,"TITLE");
            assertTrue(label(root,"Two lines").isSelected());
            ((View)ReflectionHelpers.getField(dialog,"undo")).performClick();
            tap(root,"ARTWORK");
            tap(root,"TITLE");
            assertFalse(label(root,"Two lines").isSelected());
            ((View)ReflectionHelpers.getField(dialog,"redo")).performClick();
            tap(root,"FONTS");
            tap(root,"TITLE");
            assertTrue(label(root,"Two lines").isSelected());
            tap(root,"Cancel");
            assertFalse(MeeTune.prefs(a).contains(JoiStyle.DEFAULT));
        }
    }

    @Test public void repeatedEditorOpenAndCancelNeverWritesThrough() {
        try (var controller=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a=controller.get();
            a.setTheme(R.style.Theme_NewTube);
            Joi.Option.MOTION.set(a,0);
            MeeTuneAdapter.Host host=(MeeTuneAdapter.Host)Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[]{MeeTuneAdapter.Host.class},(o,m,args)->null);
            MeeTuneAdapter.Row sample=JoiEditor.defaultsPreview(a);
            var main=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
            for (int i=0;i<200;i++) {
                JoiEditor dialog=new JoiEditor(a,host,sample,null,logo->fail("Picker opened"),()->fail("Unexpected save"));
                dialog.show();
                View root=ReflectionHelpers.getField(dialog,"root");
                tap(root,"Framed");
                tap(root,"Cancel");
                main.idle();
                assertFalse(dialog.isShowing());
                assertFalse(MeeTune.prefs(a).contains(JoiStyle.DEFAULT));
            }
        }
    }
}
