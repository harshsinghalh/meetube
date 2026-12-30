package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.activity.ComponentActivity;
import androidx.core.graphics.ColorUtils;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.GlassSource;
import com.newtube.mobile.ui.playback.MeeTunePlayerSkin;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.Random;
import java.lang.reflect.Proxy;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JoiAlbumTest {
    private static void layout(View root, int w, int h) {
        root.measure(View.MeasureSpec.EXACTLY|w,View.MeasureSpec.EXACTLY|h);
        root.layout(0,0,w,h);
    }

    private int height = 876;
    private int links, plays;
    private Joi.Palette colours;
    private final JoiAlbum.Actions actions = new JoiAlbum.Actions() {
        public int height() { return height; }
        public int bottom() { return 138; }
        public void theme(JoiAlbum a, Joi.Palette p) { colours = p; }
        public void tracks() { links++; }
        public void library() { links++; }
        public void artwork() { links++; }
        public void more(View view) { links++; }
    };

    private JoiAlbum make(ComponentActivity c) {
        MusicApi.Item head = new MusicApi.Item();
        head.title = "Full Moon Full Life";
        head.artist = "ATLUS Sound Team, ATLUS GAME MUSIC";
        head.meta = "Album • Soundtrack • 2024";
        head.phoneSave = true;
        MusicApi.Item first = new MusicApi.Item(), second = new MusicApi.Item();
        first.videoId = "testA";
        second.videoId = "testB";
        MeeTuneAdapter.Row row = new MeeTuneAdapter.Row(MeeTuneAdapter.HEADER);
        row.item = head;
        row.siblings = Arrays.asList(first,second);
        MeeTuneAdapter.Host host = (MeeTuneAdapter.Host) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{MeeTuneAdapter.Host.class}, (o, m, args) -> {
                    if (m.getName().equals("playAll")) {
                        assertTrue(((java.util.List<?>)args[0]).containsAll(row.siblings));
                        plays++;
                    }
                    return null;
                });
        return new JoiAlbum(c,host,row,"MPREtest",actions);
    }

    @Test public void albumArtworkAndDock() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            FrameLayout root = new FrameLayout(a);
            a.setContentView(root);
            String target = System.getenv("JOI_CAPTURES");
            Bitmap art = target == null ? Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888)
                    : BitmapFactory.decodeFile(target + "/cover.jpg");
            if (target == null) art.eraseColor(0xff1a63cd);
            Joi.Option.MOTION.set(a,0); // Inspect the fully open strip.
            for (int n=0;n<4;n++) {
                Joi.Option.COVER.set(a,n%2);
                Joi.Option.RIBBON.set(a,n);
                GlassSource source = new GlassSource(a);
                root.addView(source);
                JoiAlbum album = make(a);
                album.onEdit(() -> { throw new AssertionError("Unexpected edit"); });
                source.addView(album);
                JoiArtwork cover = ReflectionHelpers.getField(album,"art");
                ((ImageView)cover.getChildAt(0)).setImageBitmap(art);
                ((JoiArtwork.Detail)ReflectionHelpers.getField(album,"strip")).bitmap(art);
                ReflectionHelpers.callInstanceMethod(album,"colour",ReflectionHelpers.ClassParameter.from(
                        int.class,MeeTunePlayerSkin.accent(((ImageView)cover.getChildAt(0)).getDrawable())));
                JoiDock dock = new JoiDock(a,source,()->links++,v->links++,()->links++,()->links++,()->links++,()->links++);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1,48,Gravity.BOTTOM);
                lp.setMargins(20,0,20,90);
                root.addView(dock,lp);
                dock.colour(colours);
                layout(root,405,876);
                assertEquals(876,album.getHeight());
                if (n%2==0) assertEquals(405,cover.getWidth());
                else assertEquals(cover.getWidth(),cover.getHeight());
                Bitmap frame = Bitmap.createBitmap(405,876,Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(frame));
                assertEquals(colours.base,frame.getPixel(10,870));
                if (target != null) try (FileOutputStream out = new FileOutputStream(target+"/album"+n+".png")) {
                    frame.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                frame.recycle();
                for (String key : new String[]{"play","shuffle","star"}) ((View)ReflectionHelpers.getField(album,key)).performClick();
                assertEquals(n%2==0,MeeTuneLibrary.isPinned(a,"MPREtest"));
                cover.performLongClick();
                for (String key : new String[]{"home","library","search","menu","left"})
                    ((View)ReflectionHelpers.getField(dock,key)).performClick();
                for (int i=0;i<70;i++) {
                    height = 610+i*5;
                    int w = 300+i*3;
                    layout(root,w,height);
                    for (String key : new String[]{"play","save","shuffle","source","star"}) {
                        View child = ReflectionHelpers.getField(album,key);
                        assertTrue(key,child.getLeft()>=0 && child.getRight()<=w);
                    }
                }
                height = 876;
                root.removeAllViews();
            }
            assertEquals(8,plays);
            assertEquals(24,links);
        }
    }

    @Test public void movingArtworkReusesFilterAndLeavesUnrelatedSurfacesAlone() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            Joi.Option.MOTION.set(a, 0);
            JoiAlbum album = make(a);
            JoiArtwork artwork = ReflectionHelpers.getField(album,"art");
            ImageView image = (ImageView)artwork.getChildAt(0);
            image.setImageBitmap(Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888));
            JoiStyle draft = new JoiStyle();
            draft.put("filter", 1);
            draft.put("zoom", 10);
            album.design(draft);
            layout(album,405,876);
            var mono = image.getColorFilter();
            assertNotNull(mono);
            var initial = new android.graphics.Matrix(image.getImageMatrix());
            Joi.Palette palette = colours;
            View play = ReflectionHelpers.getField(album,"play");
            var surface = play.getBackground();
            for (int i=0; i<240; i++) {
                draft.put("zoom", 20+i%40);
                album.adjust(draft,"zoom");
                assertSame(mono,image.getColorFilter());
                assertSame(palette,colours);
                assertSame(surface,play.getBackground());
            }
            assertFalse(initial.equals(image.getImageMatrix()));
            draft.put("filter", 0);
            album.adjust(draft,"filter");
            assertNull(image.getColorFilter());
            draft.put("c0",0xffee88ab);
            album.adjust(draft,"c0");
            assertEquals(0xffee88ab,((android.widget.TextView)ReflectionHelpers.getField(album,"title")).getCurrentTextColor());
            assertSame(surface,play.getBackground());
            // Switching drafts (undo/compare) must rebind even for an unrelated slider.
            JoiStyle saved = new JoiStyle();
            saved.put("c4",0xff303030);
            album.adjust(saved,"zoom");
            assertEquals(0xff303030,colours.base);
        }
    }

    @Test public void palettesAndSettingsSurviveRepeatedChanges() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            MeeTune.prefs(a).edit().putString("joi_cover:sample","content://example").putInt("play_mode",42).commit();
            Random random = new Random(221);
            for (int i=0;i<10000;i++) {
                int sample = 0xff000000 | random.nextInt(1<<24);
                Joi.Palette p = new Joi.Palette(a,sample);
                assertTrue(ColorUtils.calculateContrast(p.ink,p.base) >= 4.5);
                assertTrue(ColorUtils.calculateContrast(p.detail,p.base) >= 4.5);
            }
            View menu = MeeTuneSettings.page(a,MeeTuneSettings.JOI,which -> fail());
            layout(menu,405,3600);
            String before = MeeTune.playerLook(a);
            for (Joi.Option o : Joi.Option.values()) {
                int was = o.value(a);
                o.set(a,(was+1) % (o.labels==null?2:o.labels.length));
                assertNotEquals(was,o.value(a));
            }
            assertFalse(Joi.enabled(a,Joi.Option.PLAYER));
            assertNotEquals(before,MeeTune.playerLook(a));
            Joi.reset(a);
            assertEquals(before,MeeTune.playerLook(a));
            assertEquals(42,MeeTune.playMode(a));
            assertEquals("content://example",MeeTune.prefs(a).getString("joi_cover:sample",null));
        }
    }

    @Test @Config(sdk = {30, 34})
    public void actualMeeTuneMiniPlayerDocksAndRestores() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            a.setContentView(R.layout.activity_meetune);
            FrameLayout root = a.findViewById(R.id.meetune_root);
            View nav = a.findViewById(R.id.meetune_nav_glass);
            View pill = a.findViewById(R.id.meetune_mini);
            View next = a.findViewById(R.id.meetune_mini_next);
            MeeTuneMiniPill mini = new MeeTuneMiniPill(a, nav, a.findViewById(R.id.meetune_nav),
                    a.findViewById(R.id.meetune_list), () -> {});
            JoiAlbum album = make(a);
            JoiDock dock = new JoiDock(a,a.findViewById(R.id.meetune_blur),()->{},v->{},()->{},()->{},()->{},()->{});
            root.addView(dock, new FrameLayout.LayoutParams(-1,48,Gravity.BOTTOM));
            layout(root,405,876);
            for (int i=0;i<30;i++) {
                int w = 320+i*4, h = 620+i*9;
                pill.setVisibility(i%2==0 ? View.VISIBLE : View.GONE);
                layout(root,w,h);
                mini.album(album,dock);
                mini.tint(colours);
                layout(root,w,h);
                assertEquals(View.INVISIBLE,nav.getVisibility());
                assertEquals("Next track", next.getContentDescription());
                assertEquals(h - mini.albumBottom(),dock.getTop());
                if (pill.getVisibility()==View.VISIBLE) assertTrue(dock.getBottom() <= pill.getTop());
                mini.album(null,null);
                layout(root,w,h);
                assertEquals(View.VISIBLE,nav.getVisibility());
                assertEquals(a.getString(R.string.meetune_like), next.getContentDescription());
                if (pill.getVisibility()==View.VISIBLE) assertTrue(pill.getBottom() <= nav.getTop());
            }
        }
    }

    @Test public void allFivePresetsRestoreArtworkWithoutChangingAccessibilityOrSource() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            Joi.Option.MOTION.set(a,0);
            Joi.Option.CONTRAST.set(a,1);
            MeeTune.prefs(a).edit().putString("joi_strip:album","content://example/second").apply();
            for (int i=0;i<5;i++) {
                Joi.player(a,2);
                Joi.Option.ENABLE.set(a,0);
                Joi.preset(a,i);
                assertTrue(Joi.enabled(a,Joi.Option.PLAYER));
                assertTrue(Joi.enabled(a,Joi.Option.DOCK));
                assertEquals(0,Joi.Option.START.value(a));
                assertEquals(i>=3,Joi.card(a));
                assertEquals(new int[]{0,1,2,0,2}[i],Joi.Option.RIBBON.value(a));
                assertFalse(Joi.Option.MOTION.on(a));
                assertTrue(Joi.Option.CONTRAST.on(a));
            }
            Joi.player(a,1);
            assertEquals(1,Joi.Option.START.value(a));
            Joi.player(a,2);
            assertFalse(Joi.enabled(a,Joi.Option.PLAYER));
            Joi.player(a,0);
            assertTrue(Joi.enabled(a,Joi.Option.PLAYER));
            Joi.reset(a);
            assertEquals("content://example/second",MeeTune.prefs(a).getString("joi_strip:album",null));
        }
    }

    @Test public void browseDockFollowsActiveTabAndRoutesEveryAction() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            FrameLayout root = new FrameLayout(a);
            a.setContentView(root);
            GlassSource source = new GlassSource(a);
            root.addView(source);
            int[] taps = new int[5];
            JoiDock dock = new JoiDock(a,source,()->taps[1]++,v->taps[4]++,()->taps[0]++,
                    ()->taps[2]++,()->taps[3]++,()->taps[1]++);
            root.addView(dock,new FrameLayout.LayoutParams(-1,48));
            String[] keys = {"home","left","library","search","menu"};
            for (int i=0;i<48;i++) {
                dock.browse(i%4);
                dock.colour(new Joi.Palette(a,0xff10407f));
                layout(root,258+i*3,560);
                for (int j=0;j<keys.length;j++) {
                    View control = ReflectionHelpers.getField(dock,keys[j]);
                    assertEquals(i%4==j,control.isSelected());
                    assertTrue(control.getWidth()>=40);
                    control.performClick();
                }
            }
            for (int count:taps) assertEquals(48,count);
        }
    }

    @Test public void albumOverridesStayWithinTheirQueueAndRespectSwitches() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            MusicApi.Item item = new MusicApi.Item();
            item.videoId = "song";
            item.artworkPage = "MPREtest";
            String chosen = "content://my.provider/clip";
            java.util.Map<String,MusicApi.Item> known = ReflectionHelpers.getStaticField(MeeTune.class,"ITEMS");
            known.put(item.videoId,item);
            try {
                MeeTune.prefs(a).edit().putString("joi_cover:MPREtest",chosen)
                        .putBoolean("joi_video:MPREtest",true).commit();
                assertEquals(chosen,Joi.cover(a,"song"));
                assertEquals(chosen,Joi.loop(a,"song").uri);
                assertNull(Joi.cover(a,"other"));
                Joi.Option.VIDEO.set(a,0);
                assertNull(Joi.loop(a,"song"));
                assertEquals(chosen,Joi.cover(a,"song"));
                Joi.Option.SHARED.set(a,0);
                assertNull(Joi.cover(a,"song"));
                Joi.reset(a);
                assertEquals(chosen,Joi.cover(a,"song"));
                Joi.Option.ENABLE.set(a,0);
                assertNull(Joi.cover(a,"song"));
                assertNull(Joi.loop(a,"song"));
            } finally {
                known.remove(item.videoId);
            }
        }
    }

    @Test @SuppressWarnings({"unchecked", "rawtypes"})
    public void phonePlaylistGetsOneHeaderAndRestoresOriginalRows() throws Exception {
        // Attach the activity without launching Home or starting its network requests.
        MeeTuneActivity a = Robolectric.buildActivity(MeeTuneActivity.class).get();
        String id = MeeTuneLibrary.create(a, "Night drive");
        MusicApi.Item song = new MusicApi.Item();
        song.title = "Chime";
        song.artist = "Studio";
        song.videoId = "local:47";
        song.art = "content://sample/image";
        MeeTuneLibrary.add(a, id, java.util.Collections.singletonList(song));
        org.json.JSONObject snapshot = new org.json.JSONObject(MeeTune.prefs(a).getString(MeeTuneLibrary.KEY,"{}"));
        assertTrue(MeeTuneLibrary.containsTrack(snapshot,"local:47"));
        assertFalse(MeeTuneLibrary.containsTrack(snapshot,"local:48"));
        java.util.List<MeeTuneAdapter.Row> rows = MeeTuneAdapter.rows(MeeTuneLibrary.songs(a,id),true,false);
        assertEquals(1,rows.size());
        MeeTuneAdapter.Row track = rows.get(0);
        Class pageType = Class.forName(MeeTuneActivity.class.getName() + "$Page");
        Object page = ReflectionHelpers.callConstructor(pageType,ReflectionHelpers.ClassParameter.from(int.class,0));
        ReflectionHelpers.setField(page,"browseId",id);
        ReflectionHelpers.setField(page,"rows",rows);
        for (int n=0; n<100; n++) {
            boolean on = n%4 < 2;
            Joi.Option.ALBUM.set(a, on ? 1 : 0);
            ReflectionHelpers.callInstanceMethod(a,"syncLocalHeader",
                    ReflectionHelpers.ClassParameter.from(pageType,page));
            assertEquals(on ? 2 : 1,rows.size());
            assertSame(track,rows.get(rows.size()-1));
            if (on) {
                assertEquals(MeeTuneAdapter.HEADER, rows.get(0).type);
                assertEquals("Night drive", rows.get(0).item.title);
                assertEquals(song.art, rows.get(0).item.art);
                assertSame(track.item, rows.get(0).siblings.get(0));
            }
        }
    }

    @Test @Config(sdk={30,34}) public void holdHomeOffersAllThreeRoutesAndCancelsOnDetach() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            int[] visits = new int[3];
            View anchor = new View(a);
            parent.addView(anchor,new FrameLayout.LayoutParams(60,48,Gravity.BOTTOM|Gravity.END));
            layout(parent,360,720);
            JoiSwitcher chooser = new JoiSwitcher(anchor,()->visits[0]++,()->visits[1]++,()->visits[2]++);
            for (int i=0; i<12; i++) {
                assertTrue(anchor.performLongClick());
                android.widget.PopupWindow popup = ReflectionHelpers.getField(chooser,"popup");
                assertTrue(popup.isShowing());
                android.widget.TextView[] buttons = ReflectionHelpers.getField(chooser,"items");
                assertEquals(3,buttons.length);
                assertEquals(new String[]{"Home","Library","Search"}[i%3],buttons[i%3].getText());
                buttons[i%3].performClick();
                assertFalse(popup.isShowing());
            }
            assertTrue(anchor.performLongClick());
            parent.removeView(anchor);
            assertNull(ReflectionHelpers.getField(chooser,"popup"));
            assertArrayEquals(new int[]{4,4,4},visits);
        }
    }

    @Test public void allStripEffectsRenderAndHonorSoundToggle() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            Bitmap cover = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
            cover.eraseColor(0xff3b7dbf);
            Bitmap frame = Bitmap.createBitmap(220,95,Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(frame);
            for (int effect=0; effect<Joi.Option.EFFECT.labels.length; effect++) for (int style=0; style<3; style++) {
                Joi.Option.EFFECT.set(a,effect);
                Joi.Option.RIBBON.set(a,style);
                Joi.Option.SFX.set(a,style%2);
                JoiArtwork.Detail strip = new JoiArtwork.Detail(a);
                strip.bitmap(cover);
                assertEquals(style%2==1,strip.isSoundEffectsEnabled());
                layout(strip,220,95);
                for (int i=0; i<60; i++) {
                    org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(39));
                    strip.draw(canvas);
                }
                assertTrue(android.graphics.Color.alpha(frame.getPixel(110,50))>0);
            }
            frame.recycle();
            cover.recycle();
        }
    }

    @Test public void perAlbumClipOverridesDefaultAndNeverLeaksIntoOtherTracks() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            MeeTune.prefs(a).edit().putString("joi_strip:@default","content://media/loop")
                    .putBoolean("joi_strip_video:@default",true).putString("joi_strip:record","content://media/still").commit();
            JoiArtwork.Detail strip = new JoiArtwork.Detail(a);
            JoiStripLoop clip = ReflectionHelpers.getField(strip,"clip");
            for (int i=0; i<60; i++) {
                strip.custom("other");
                assertEquals("content://media/loop",(String)ReflectionHelpers.getField(clip,"source"));
                strip.custom("record");
                assertNull(ReflectionHelpers.getField(clip,"source"));
            }
            Joi.Option.STRIP_LOOP.set(a,0);
            strip.custom(null);
            assertNull(ReflectionHelpers.getField(clip,"source"));
            assertEquals("content://media/loop",(String)ReflectionHelpers.getField(strip,"customUri"));
            assertNull(ReflectionHelpers.getField(clip,"player"));
        }
    }

    private static void touch(View v, int action, float x, float y) {
        android.view.MotionEvent event = android.view.MotionEvent.obtain(0,10,action,x,y,0);
        v.dispatchTouchEvent(event);
        event.recycle();
    }

    @Test @Config(sdk={30,34}) public void slidingAcrossTabsCommitsOnceAndCanCancel() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            JoiRail rail = new JoiRail(a);
            FrameLayout root = new FrameLayout(a);
            a.setContentView(root);
            root.addView(rail,new FrameLayout.LayoutParams(180,48));
            int[] visits = new int[3];
            for (int i=0; i<3; i++) {
                int n = i;
                rail.addView(new JoiButton(a,JoiButton.Icon.HOME,21,()->visits[n]++),
                        new android.widget.LinearLayout.LayoutParams(60,48));
            }
            layout(root,360,720);
            for (int i=0; i<300; i++) {
                int pos = i%3;
                touch(rail,0,30+(pos+1)%3*60,24);
                touch(rail,2,30+pos*60,24);
                touch(rail,1,30+pos*60,24);
                touch(rail,0,30,24);
                touch(rail,2,150,24);
                touch(rail,3,150,24);
                touch(rail,0,30,24);
                touch(rail,2,150,24);
                touch(rail,1,220,24);
            }
            assertArrayEquals(new int[]{100,100,100},visits);
        }
    }

    @Test public void cutInHasDistinctShotsAndRespectsReducedMotion() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            assertEquals(4,Joi.Option.EFFECT.value(a));
            for (int motion=0;motion<=1;motion++) {
                Joi.Option.MOTION.set(a,motion);
                JoiArtwork.Detail strip = new JoiArtwork.Detail(a);
                layout(strip,276,96);
                Bitmap image = Bitmap.createBitmap(276,96,Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(image);
                java.util.Set<Integer> states = new java.util.HashSet<>();
                for (int i=0; i<80; i++) {
                    image.eraseColor(0);
                    strip.draw(canvas);
                    int hash = 0;
                    for (int x=20;x<256;x+=5) hash = hash*31+image.getPixel(x,50);
                    states.add(hash);
                    org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(89));
                }
                if (motion==0) assertEquals(1,states.size());
                else assertTrue("Expected varied animation, saw "+states.size(),states.size()>50);
            }
        }
    }
}
