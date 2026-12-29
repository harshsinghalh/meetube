package com.newtube.mobile.ott;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import android.widget.TextView;
import com.newtube.mobile.Profiles;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, qualifiers="w380dp-h840dp-port-mdpi",
        shadows={LightingUpdateUiTest.Feed.class, LightingUpdateUiTest.Origins.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class LightingUpdateUiTest {
    @Implements(value=LightingRelease.class, isInAndroidSdk=false)
    public static class Feed {
        @Implementation protected static LightingRelease check(Context context) throws Exception {
            boolean preview=context.getSharedPreferences("lighting_updates",0).getBoolean("previews",true);
            return LightingRelease.newer(new JSONArray().put(new JSONObject()
                    .put("tag_name","lighting-1.0.23-1").put("draft",false).put("prerelease",true)),10022,preview);
        }
    }
    @Implements(value=Euthopiar.class, isInAndroidSdk=false)
    public static class Origins {
        @Implementation protected static void fetch(String url,OutputStream target,long max) throws Exception {
            String tag=url.contains("yashoncode")?"v3.9.5":url.contains("AETHER")?"v3.2.0":"v1.9.9";
            target.write(new JSONObject().put("tag_name",tag).toString().getBytes("UTF-8"));
        }
    }
    private View find(View view,String text) {
        if(view instanceof TextView t && text.contentEquals(t.getText())) return t;
        if(view instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) {
            View child=find(g.getChildAt(i),text);
            if(child!=null) return child;
        }
        return null;
    }
    private View await(View root,String text) throws Exception {
        for(int i=0;i<400;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS);
            View v=find(root,text);
            if(v!=null && v.isEnabled())return v;
            Thread.sleep(10);
        }
        throw new AssertionError("Missing or disabled: "+text);
    }
    @Test public void channelSwitchDropsPendingPreviewAndDailyConsentPersists() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app.getPackageManager()).getInternalMutablePackageInfo(app.getPackageName()).versionName="1.0.22 Lighting";
        try(var controller=Robolectric.buildActivity(UpdateActivity.class).setup()){
            View root=controller.get().findViewById(android.R.id.content);
            View download=await(root,"Download 1.0.23");
            assertTrue(download.getWidth()>0);
            assertNotNull(find(root,"MeeTube 3.9.5 · Epic"));
            Switch daily=(Switch)find(root,"Check daily when I open Lighting");
            assertFalse(daily.isChecked());
            Switch channel=(Switch)find(root,"Include preview builds");
            assertTrue(channel.isChecked());
            String path=System.getenv("JOI_CAPTURES");
            if(path!=null){
                Bitmap image=Bitmap.createBitmap(root.getWidth(),root.getHeight(), Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(image));
                try(FileOutputStream out=new FileOutputStream(new File(path,"lighting-update-test.png"))){
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
                }
                image.recycle();
            }
            daily.performClick();
            channel.performClick();
            assertFalse(download.isEnabled());
            await(root,"Check again");
            assertNull(find(root,"Download 1.0.23"));
            controller.recreate();
            root=controller.get().findViewById(android.R.id.content);
            await(root,"No newer build on this channel.");
            assertTrue(((Switch)find(root,"Check daily when I open Lighting")).isChecked());
            assertFalse(((Switch)find(root,"Include preview builds")).isChecked());
            assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        }
    }
    @Test public void kidsCannotOpenSharedLibraryThroughHostShortcuts(){
        Application app=RuntimeEnvironment.getApplication();
        ReflectionHelpers.setStaticField(Profiles.class,"sType",Profiles.KIDS);
        try {
            assertFalse(MyOttActivity.shortcut(app));
            MyOttActivity.open(app);
            MyOttActivity.studio(app);
            MyOttActivity.tools(app);
            assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        } finally {
            ReflectionHelpers.setStaticField(Profiles.class,"sType",Profiles.NORMAL);
        }
    }
}
