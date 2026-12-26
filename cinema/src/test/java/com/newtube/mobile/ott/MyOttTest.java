package com.newtube.mobile.ott;

import android.app.Application;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.FileOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,qualifiers="w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MyOttTest {
    @Test public void independentUpdatesIgnoreDraftsAndForgedPackageLinks() throws Exception {
        JSONArray data=new JSONArray();
        for (int i=1; i<5000; i++) {
            data.put(new JSONObject().put("tag_name","lighting-1.0."+i+"-1").put("draft",i%2==1)
                    .put("browser_download_url","https://example.invalid/wrong.apk"));
        }
        LightingRelease picked=LightingRelease.newer(data,10011);
        assertEquals("1.0.4998",picked.version);
        assertTrue(picked.downloadUrl("arm64-v8a").endsWith("/MeeTube-Lighting-1.0.4998.apk"));
        assertTrue(picked.downloadUrl("x86_64").endsWith("/MeeTube-Lighting-1.0.4998-x86_64.apk"));
        assertNull(LightingRelease.newer(data,picked.code));
    }

    @Test public void builtInUpdatesCannotFollowOtherChannelsOrDowngrade() throws Exception {
        JSONArray releases = new JSONArray();
        for (String tag : new String[]{"v1.9.9","lighting-1.0.12-1/forged","lighting-apk-1.0.12-1",
                "lighting-1.0.8-1","lighting-1.0.11-1","lighting-1.0.10-1"}) {
            releases.put(new JSONObject().put("tag_name",tag).put("draft",false).put("url","https://example.org/"));
        }
        releases.put(new JSONObject().put("tag_name","lighting-1.0.13-1").put("draft",true));
        LightingRelease update = LightingRelease.newer(releases,10009);
        assertEquals("1.0.11",update.version);
        assertEquals("https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.11-1/MeeTube-Lighting-1.0.11.apk",update.url);
        assertEquals(update.url,update.downloadUrl("arm64-v8a"));
        assertEquals(update.url,update.downloadUrl("armeabi-v7a"));
        assertTrue(update.downloadUrl("x86_64").endsWith("/MeeTube-Lighting-1.0.11-x86_64.apk"));
        assertNull(LightingRelease.newer(releases,10011));
        assertFalse(update.accepts(new PackageInfo(),new PackageInfo()));
        String path = System.getenv("LIGHTING_PUBLIC_DER");
        if (path == null) return;
        Signature cert = new Signature(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path)));
        PackageInfo current = new PackageInfo(), candidate = new PackageInfo();
        current.signatures = candidate.signatures = new Signature[]{cert};
        current.packageName = candidate.packageName = LightingRelease.PACKAGE;
        current.setLongVersionCode(10009);
        candidate.setLongVersionCode(10011);
        candidate.versionName = "1.0.11 Lighting";
        candidate.applicationInfo = new android.content.pm.ApplicationInfo();
        assertTrue(update.accepts(current,candidate));
        candidate.setLongVersionCode(10009);
        assertFalse(update.accepts(current,candidate));
        candidate.setLongVersionCode(10011);
        candidate.packageName = Euthopiar.ID;
        assertFalse(update.accepts(current,candidate));
        candidate.packageName = LightingRelease.PACKAGE;
        candidate.signatures = new Signature[]{new Signature(new byte[]{12,13})};
        assertFalse(update.accepts(current,candidate));
    }

    @Test public void stableContractRejectsCrossProjectOrUnboundedDownloads() throws Exception {
        JSONObject asset = new JSONObject().put("size",33359688).put("browser_download_url",
                "https://github.com/TheARCreactorGUY/Euthopiar/releases/download/v1.9.9/Euthopiar-v1.9.9.apk");
        JSONObject json = new JSONObject().put("tag_name","v1.9.9").put("assets",new JSONArray().put(asset));
        assertEquals("1.9.9",Euthopiar.parse(json).version);
        json.put("draft",true);
        assertThrows(Exception.class, () -> Euthopiar.parse(json));
        json.put("draft",false).put("prerelease",true);
        assertThrows(Exception.class, () -> Euthopiar.parse(json));
        json.put("prerelease",false);
        asset.put("size",Integer.MAX_VALUE);
        assertThrows(Exception.class, () -> Euthopiar.parse(json));
        asset.put("size",1000).put("browser_download_url","https://github.com/harshsinghalh/meetube/releases/latest");
        assertThrows(Exception.class, () -> Euthopiar.parse(json));
    }

    @Test public void wrongSignerAndPackageAreBlocked() throws Exception {
        assertFalse(Euthopiar.trusted(null));
        PackageInfo info = new PackageInfo();
        info.packageName = Euthopiar.ID;
        info.signatures = new Signature[]{new Signature(new byte[]{1,2,3})};
        assertFalse(Euthopiar.trusted(info));
        assertNull(Euthopiar.launcher(RuntimeEnvironment.getApplication().getPackageManager()));
        String cert = System.getenv("MYOTT_PUBLIC_DER");
        if (cert == null) return;
        info.signatures = new Signature[]{new Signature(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(cert)))};
        assertTrue(Euthopiar.trusted(info));
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.versionName = "1.9.9";
        info.setLongVersionCode(27);
        assertTrue(Euthopiar.canInstall(null,info,"1.9.9"));
        assertFalse(Euthopiar.canInstall(null,info,"2.0.0"));
        assertFalse(Euthopiar.canInstall(info,info,"1.9.9"));
        info.packageName = "io.github.harshsinghalh.meetube.lighting";
        assertFalse(Euthopiar.trusted(info));
        assertFalse(Euthopiar.canInstall(null,info,"1.9.9"));
    }

    @Test @Config(sdk={30,34}) public void chooserAcceptsThreeVideoTypesAndFiltersUntrustedInput() {
        for (String mime : new String[]{"video/*","application/x-mpegURL","application/dash+xml"}) {
            Intent stream = new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("https://media.example.org/film"),mime)
                    .putExtra("title","New film").putExtra("headers",new String[]{"Referer","https://example.org",
                    "Cookie","private","Host","wrong","User-Agent","a\r\nCookie: secret","Origin","https://example.org"});
            StreamRequest request = StreamRequest.read(stream);
            assertNotNull(request);
            assertEquals("New film",request.title);
            assertEquals(2,request.headers.size());
            assertEquals("https://example.org",request.headers.get("referer"));
            assertFalse(request.headers.containsKey("cookie"));
            if (!mime.startsWith("video")) assertEquals(mime,request.mime);
        }
        for (String input : new String[]{"file:///sdcard/movie","content://files/x","https://foo@bar.test/video",
                "javascript:alert(1)","http:","https:///relative","data:text/plain,test"})
            assertNull(StreamRequest.read(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(input),"video/*")));
        assertNull(StreamRequest.read(new Intent(Intent.ACTION_SEND)));
    }

    @Test public void libraryStressNeverSavesRemoteUrisOrChangesExistingSettings() {
        Application app = RuntimeEnvironment.getApplication();
        OttStore store = new OttStore(app);
        app.getSharedPreferences("meetune",0).edit().putBoolean("untouched",true).commit();
        com.newtube.mobile.cinema.Cinema.prefs(app).edit().putInt("strength",1).commit();
        store.settings.edit().putInt("strength",3).commit();
        for (int i=0; i<500; i++) {
            Uri uri = Uri.parse("content://media/video/"+(i%12));
            store.put(new OttStore.Entry(uri,"Title "+i,i,490));
            assertEquals(i,new OttStore(app).find(uri).position);
        }
        store.put(new OttStore.Entry(Uri.parse("https://example.org/private"),"Stream",0,0));
        assertEquals(12,store.entries().size());
        assertTrue(store.entries().get(0).finished());
        store.settings.edit().clear().commit();
        assertEquals(1,com.newtube.mobile.cinema.Cinema.prefs(app).getInt("strength",-1));
        assertTrue(app.getSharedPreferences("meetune",0).getBoolean("untouched",false));
        for (OttStore.Entry e : store.entries()) store.remove(e.uri);
        assertTrue(store.entries().isEmpty());
    }

    private static TextView find(View root,String title) {
        if (root instanceof TextView && title.contentEquals(((TextView)root).getText())) return (TextView)root;
        if (root instanceof ViewGroup) for (int i=0;i<((ViewGroup)root).getChildCount();i++) {
            TextView result = find(((ViewGroup)root).getChildAt(i),title);
            if (result!=null) return result;
        }
        return null;
    }

    @Test @Config(sdk={30,34}) public void hubRendersAllThemesAndOpensHelpAndCustomization() throws Exception {
        try (var host = Robolectric.buildActivity(MyOttActivity.class).setup()) {
            MyOttActivity a = host.get();
            OttStore store = new OttStore(a);
            View root = a.findViewById(android.R.id.content);
            String dir = System.getenv("JOI_CAPTURES");
            for (int i=0; i<6; i++) {
                store.settings.edit().putInt("theme",i).putBoolean("compact",i%2==1).commit();
                if (i==1) store.put(new OttStore.Entry(Uri.parse("content://media/test"),"On the coast",92000,187000));
                a.onResume();
                int w = new int[]{405,320,360,600,840,412}[i];
                int h = i==4 ? 388 : 876;
                root.measure(View.MeasureSpec.EXACTLY|w,View.MeasureSpec.EXACTLY|h);
                root.layout(0,0,w,h);
                assertNotNull(find(root,"My OTT"));
                int[] point = new int[2];
                find(root,"My videos").getLocationInWindow(point);
                assertTrue("Library starts at "+point[1],point[1] < 560);
                assertNotNull(find(root,"Get Euthopiar"));
                assertTrue(find(root,"Customize").getWidth()>0);
                Bitmap frame = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(frame));
                assertNotEquals(frame.getPixel(w/2,140),frame.getPixel(w-1,0));
                if (dir!=null) try (FileOutputStream out = new FileOutputStream(dir+"/ott"+i+".png")) {
                    frame.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                frame.recycle();
            }
            find(root,"How to play with side lighting   ↗").performClick();
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing());
            dialog.dismiss();
            find(root,"Customize").performClick();
            dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing());
            View settings = dialog.getWindow().getDecorView();
            settings.measure(View.MeasureSpec.EXACTLY|405,View.MeasureSpec.EXACTLY|876);
            settings.layout(0,0,405,876);
            for (String name : new String[]{"Progress glow","Liquid glass","Red playback line","Search glow","Typing glow",
                    "Red watched line on thumbnails","Icons on time pills","Refresh sound","Animate timeline while dragging"}) {
                android.widget.Switch control = (android.widget.Switch)find(settings,name);
                assertNotNull(name,control);
                assertTrue(control.isChecked());
                control.performClick();
                assertFalse(control.isChecked());
                control.performClick();
            }
            assertTrue(store.settings.getBoolean("progress",false));
            assertEquals(OttPlayer.LABELS.length,OttPlayer.LANGUAGES.length);
            assertEquals("en",OttPlayer.LANGUAGES[0]);
            // Exercise the controls on both releases. Only export the full dialog on
            // API 34 as API 30's window decorations require an attached compositor.
            settings.jumpDrawablesToCurrentState();
            if (dir!=null && android.os.Build.VERSION.SDK_INT == 34) {
                View header = find(settings,"Effects and feedback");
                View parent = (View)header.getParent().getParent();
                parent.scrollTo(0,header.getTop());
                Bitmap sample = Bitmap.createBitmap(405,876,Bitmap.Config.ARGB_8888);
                settings.draw(new Canvas(sample));
                try (FileOutputStream out = new FileOutputStream(dir+"/ott-settings.png")) {
                    sample.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                sample.recycle();
            }
            dialog.dismiss();
        }
    }
}
