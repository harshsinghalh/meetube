package com.newtube.mobile.meesave;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.EditText;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, qualifiers="w405dp-h876dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class MeeSaveUiTest {
    private static final String LINK="https://youtu.be/0123456789_";

    @Test public void strictImport() {
        assertEquals(LINK,MeeSaveEntry.extract("Clip\n"+LINK));
        assertNull(MeeSaveEntry.extract(LINK+" "+LINK));
        assertNull(MeeSaveEntry.extract("content://media/1"));
        assertNull(MeeSaveEntry.extract("https://example.org@youtu.be/0123456789_"));
        assertNull(MeeSaveEntry.youtubeId("https://www.youtube.com.example.com/watch?v=0123456789_"));
        assertNull(MeeSaveEntry.youtubeId("https://youtu.be/0123456789_/private"));
        assertEquals("0123456789_",MeeSaveEntry.youtubeId(LINK));
        assertEquals("0123456789_",MeeSaveEntry.youtubeId("https://music.youtube.com/watch?v=0123456789_"));
        assertEquals("0123456789_",MeeSaveEntry.youtubeId("https://www.youtube.com/shorts/0123456789_"));
    }

    @Test public void exportedReceiverNeverForwardsGrants() {
        var app=RuntimeEnvironment.getApplication();
        Intent in = new Intent(app,MeeSaveShareActivity.class).setAction(Intent.ACTION_SEND)
                .setType("text/plain").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(Intent.EXTRA_TEXT, LINK).putExtra("token", "dummy");
        try (var activity=Robolectric.buildActivity(MeeSaveShareActivity.class,in).create()) {
            Intent out=shadowOf(activity.get()).getNextStartedActivity();
            assertEquals(MeeSaveActivity.class.getName(), out.getComponent().getClassName());
            assertNull(out.getClipData());
            assertFalse(out.hasExtra("token"));
            assertEquals(0, out.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
            assertEquals(LINK,out.getStringExtra(MeeSaveEntry.LINK));
        }
    }

    private static TextView text(View v,String wanted) {
        if (v instanceof TextView t && (wanted.equals(t.getText().toString()) || wanted.equals(t.getHint()))) return t;
        if (v instanceof ViewGroup g) for (int i=0;i<g.getChildCount();i++) {
            TextView found=text(g.getChildAt(i),wanted);
            if (found != null) return found;
        }
        return null;
    }
    private static void capture(View page,String id,int width) throws Exception {
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(650));
        page.measure(View.MeasureSpec.EXACTLY | width,View.MeasureSpec.EXACTLY | 876);
        page.layout(0,0,width,876);
        int[] bounds = new int[2], origin = new int[2];
        page.getLocationInWindow(origin);
        for (String label : new String[]{"‹","Style","Save","Queue","Library"}) {
            TextView control = text(page, label);
            control.getLocationInWindow(bounds);
            assertTrue(label + " clipped on left", bounds[0] >= origin[0]);
            assertTrue(label + " clipped on right", bounds[0] + control.getWidth() <= origin[0] + width);
        }
        Bitmap bitmap=Bitmap.createBitmap(width,876,Bitmap.Config.ARGB_8888);
        page.draw(new Canvas(bitmap));
        String dir=System.getenv("JOI_CAPTURES");
        if (dir!=null) try(var file=new java.io.FileOutputStream(dir+"/meesave-"+id+".png")){
            bitmap.compress(Bitmap.CompressFormat.PNG,100,file);
        }
        bitmap.recycle();
    }

    @Test public void composeAndNavigateWithoutNetwork() throws Exception {
        var app=RuntimeEnvironment.getApplication();
        for(int style : new int[]{1,2,3}) {
            app.getSharedPreferences("meesave_display",0).edit().putInt("appearance", style).apply();
            try(var activity=Robolectric.buildActivity(MeeSaveActivity.class).setup()){
                MeeSaveActivity owner=activity.get();
                View page=owner.findViewById(android.R.id.content);
                assertEquals("",owner.engine.endpoint());
                EditText input=(EditText)text(page,"Public media link");
                assertFalse(input.isSaveEnabled());
                input.setText(LINK);
                assertTrue(text(page,"Save with MeeTube").isEnabled());
                capture(page, "native-"+style,style==2?320:405);
                text(page,"Cobalt").performClick();
                assertFalse(text(page,"Save with Cobalt").isEnabled());
                capture(page,"cobalt-"+style,405);
                text(page,"More options").performClick();
                assertEquals(View.VISIBLE,text(page,"Fewer options").getVisibility());
                text(page,"Queue").performClick();
                assertTrue(text(page,"Queue").isSelected());
                text(page,"Library").performClick();
                assertTrue(text(page,"Library").isSelected());
                text(page,"Save").performClick();
                assertEquals(LINK,input.getText().toString());
            }
        }
    }

    @Test public void onlyActiveProfileAppearsInQueueAndLibrary() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        var registry = com.newtube.mobile.downloads.DownloadRegistry.instance(app);
        var mine = new com.newtube.mobile.downloads.DownloadItem("self","0123456789_", "Copper Light", null,
                null, 0, null, null, null, 2);
        var other = new com.newtube.mobile.downloads.DownloadItem("sibling","9876543210_", "Another profile", null,
                null, 0, null, null, null, 1);
        other.profile = "p97~";
        mine.state = other.state = com.newtube.mobile.downloads.DownloadItem.STATE_FAILED;
        registry.add(mine);
        registry.add(other);
        try (var activity=Robolectric.buildActivity(MeeSaveActivity.class).setup()) {
            View page = activity.get().findViewById(android.R.id.content);
            text(page,"Queue").performClick();
            capture(page, "queue-failure", 405);
            assertNotNull(text(page, "Copper Light"));
            assertNull(text(page,"Another profile"));
            mine.state = other.state = com.newtube.mobile.downloads.DownloadItem.STATE_DONE;
            text(page,"Library").performClick();
            capture(page, "library", 405);
            assertNotNull(text(page, "Copper Light"));
            assertNull(text(page,"Another profile"));
        } finally {
            registry.remove(mine);
            registry.remove(other);
        }
    }

    @Test public void syntheticIdsHaveNoRemoteFallback() {
        assertTrue(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.localOnlyId("meesave:example"));
        assertTrue(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.localOnlyId("local:981"));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.localOnlyId("0123456789_"));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.localOnlyId(null));
    }
}
