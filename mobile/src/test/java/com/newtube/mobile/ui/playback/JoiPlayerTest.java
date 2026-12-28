package com.newtube.mobile.ui.playback;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.meetune.Joi;
import com.newtube.mobile.ui.meetune.JoiStage;
import com.newtube.mobile.ui.meetune.MeeTune;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JoiPlayerTest {
    private boolean playing, live;
    private long position = 1500;
    private final Map<String,Integer> calls = new HashMap<>();
    private final MeeTunePlayerSkin.Controls controls = (MeeTunePlayerSkin.Controls) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class[]{MeeTunePlayerSkin.Controls.class}, (o, method, args) -> {
                String name = method.getName();
                calls.merge(name, 1, Integer::sum);
                switch (name) {
                    case "position": return position;
                    case "duration": return 180000L;
                    case "playing": return playing;
                    case "live": return live;
                    case "playPause": playing = !playing; break;
                    case "seek": position = (long)args[0]; break;
                    case "related": return java.util.Collections.emptyList();
                    case "hasComments":
                    case "liked": return false;
                }
                return null;
            });

    private static void layout(View v, int w, int h) {
        v.measure(View.MeasureSpec.EXACTLY | w, View.MeasureSpec.EXACTLY | h);
        v.layout(0, 0, w, h);
    }

    private static void click(ViewGroup deck, String label) {
        for (int i=0; i<deck.getChildCount(); i++) {
            View v = deck.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && label.contentEquals(String.valueOf(v.getContentDescription()))) {
                assertTrue(v.performClick());
                return;
            }
        }
        fail("No visible control " + label);
    }

    private static View onlyAssistant(View root) {
        var buttons = new java.util.ArrayList<View>();
        root.findViewsWithText(buttons, "Ask Hable", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        buttons.removeIf(v -> !v.isShown());
        assertEquals(1, buttons.size());
        View hit = buttons.get(0);
        assertTrue(hit.isClickable() && hit.isFocusable() && hit.isLongClickable());
        assertEquals(Math.round(root.getResources().getDisplayMetrics().density * 48), hit.getWidth());
        return hit;
    }

    @Test public void videoOptionsFitSmallScreensAfterHidingAndRestoringMusic() {
        var row = new android.widget.LinearLayout(org.robolectric.RuntimeEnvironment.getApplication());
        for (int i = 0; i < 5; i++) row.addView(new View(row.getContext()), 48, 48);
        for (int available = 220; available <= 900; available++) {
            for (int visible : new int[]{5, 4, 2, 1}) {
                for (int i = 1; i < 5; i++)
                    row.getChildAt(i).setVisibility(i < visible ? View.VISIBLE : View.GONE);
                int width = MobilePlaybackActivity.fitPlayerOptions(row, available, 48);
                assertEquals(visible * Math.min(48, available / visible), width);
                assertTrue(width <= available);
                assertTrue(row.getChildAt(0).getLayoutParams().width >= 44);
            }
        }
    }

    private static void render(View v, String name) throws Exception {
        Bitmap frame = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(frame));
        assertEquals(255, frame.getPixel(frame.getWidth()/2, frame.getHeight()-1) >>> 24);
        String target = System.getenv("JOI_CAPTURES");
        if (target != null) try (FileOutputStream f = new FileOutputStream(target+"/"+name+".png")) {
            frame.compress(Bitmap.CompressFormat.PNG, 100, f);
        }
        frame.recycle();
    }

    @Test public void failedSongOffersRecoveryInBothSkinsAndClearsOnSuccess() throws Exception {
        for (int mode : new int[]{0,1}) {
            try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
                var a = host.get();
                a.setTheme(R.style.Theme_NewTube_Player);
                a.getSharedPreferences("meetune",0).edit().putInt("joi_enable",mode).commit();
                var parent = new FrameLayout(a);
                a.setContentView(parent);
                var skin = new MeeTunePlayerSkin(parent, controls);
                skin.show();
                View root = parent.findViewById(R.id.meetune_player);
                root.animate().cancel();
                root.setAlpha(1);
                layout(parent,360,720);
                onlyAssistant(parent);
                skin.notice("No connection");
                layout(parent,360,720);
                var hits = new java.util.ArrayList<View>();
                parent.findViewsWithText(hits,"Retry song",View.FIND_VIEWS_WITH_TEXT);
                assertEquals(1, hits.size());
                var button = hits.get(0);
                assertTrue(button.isShown());
                assertTrue(button.getHeight() >= 48);
                render(parent,"recovery"+mode);
                int previous = calls.getOrDefault("playPause",0);
                assertTrue(button.performClick());
                assertEquals(previous+1, (int) calls.get("playPause"));
                skin.notice(null);
                assertFalse(button.isShown());
                skin.release();
            }
        }
    }

    @Test public void portraitSkinUsesExistingLyricClockAndFallsBackToClassic() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            a.getSharedPreferences("meetune",0).edit().putInt("joi_motion",0).commit();
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent, controls);
            skin.show();
            // Resolve the entrance transition before taking an offscreen frame on the paused looper.
            View root = ReflectionHelpers.getField(skin, "mRoot");
            root.animate().cancel();
            root.setAlpha(1f);
            JoiDeck deck = ReflectionHelpers.getField(skin, "mJoi");
            assertNotNull(deck);
            layout(parent,405,876);
            String target = System.getenv("JOI_CAPTURES");
            Bitmap art = target == null ? Bitmap.createBitmap(64,64, Bitmap.Config.ARGB_8888)
                    : BitmapFactory.decodeFile(target+"/cover.jpg");
            if (target == null) art.eraseColor(0xff2459bd);
            ReflectionHelpers.callInstanceMethod(skin,"showArt",ReflectionHelpers.ClassParameter.from(
                    android.graphics.drawable.Drawable.class, new BitmapDrawable(a.getResources(),art)));
            var video = new com.liskovsoft.smartyoutubetv2.common.app.models.data.Video();
            video.title = "Full Moon Full Life";
            video.author = "Azumi Takahashi / Lotus Juice";
            ReflectionHelpers.callInstanceMethod(skin, "showNames", ReflectionHelpers.ClassParameter.from(
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.class, video));
            ((android.widget.ImageView)parent.findViewById(R.id.meetune_player_head_art)).setImageBitmap(art);
            deck.update(false, "Headphones", "AAC", 44100);
            layout(parent,405,876);
            assertEquals(View.INVISIBLE, parent.findViewById(R.id.meetune_player_controls).getVisibility());
            JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
            assertEquals(View.VISIBLE,stage.getVisibility());
            assertEquals(View.GONE,deck.getVisibility());
            stage.update(false,false,10000,180000,"AAC");
            layout(parent,405,876);
            render(parent,"start");
            click(stage,"Play");
            assertTrue(playing);
            click(stage,"Pause");
            assertFalse(playing);
            click(stage,"Open Now Playing");
            layout(parent,405,876);
            assertEquals(View.GONE,stage.getVisibility());
            assertEquals(View.VISIBLE,deck.getVisibility());
            deck.animate().cancel();
            deck.setTranslationY(0);
            render(parent,"player");
            Lyrics lyrics = new Lyrics("Example","Artist", Arrays.asList("Daybreak", "Rest by the river",
                    "Watch the sky", "On the way home", "Past the tall pine trees"), new long[]{0,1000,2000,3000,4000},"");
            ReflectionHelpers.setField(skin,"mLyrics",lyrics);
            ReflectionHelpers.callInstanceMethod(skin,"showLyrics");
            click(deck,"Lyrics");
            layout(parent,405,876);
            View page = parent.findViewById(R.id.meetune_player_lyrics_page);
            assertEquals(View.VISIBLE, page.getVisibility());
            page.setAlpha(1);
            ViewGroup lines = parent.findViewById(R.id.meetune_player_lyrics_lines);
            assertEquals(5,lines.getChildCount());
            lines.getChildAt(3).performClick();
            assertEquals(3000L,position);
            assertTrue(playing);
            View scroll = parent.findViewById(R.id.meetune_player_lyrics_scroll);
            scroll.animate().cancel();
            scroll.setAlpha(1f);
            deck.update(false, "Headphones", "AAC", 44100);
            layout(parent,405,876);
            parent.getViewTreeObserver().dispatchOnPreDraw();
            assertTrue(lines.getHeight() > 0 && scroll.getHeight() > 0);
            render(parent, "lyrics");
            click(deck,"Lyrics");
            click(deck,"Up next");
            layout(parent,405,876);
            assertEquals(View.VISIBLE, deck.getVisibility());
            assertEquals(View.VISIBLE, parent.findViewById(R.id.meetune_player_queue_page).getVisibility());
            assertEquals(View.INVISIBLE, parent.findViewById(R.id.meetune_player_controls).getVisibility());
            render(parent,"queue");
            parent.findViewById(R.id.meetune_player_queue_close).performClick();
            assertEquals(View.VISIBLE,deck.getVisibility());
            click(deck,"Show artwork");
            assertEquals(View.VISIBLE,stage.getVisibility());
            a.getSharedPreferences("meetune",0).edit().putInt("joi_enable",0).commit();
            assertTrue(skin.stale(a));
            skin.release();
            MeeTunePlayerSkin original = new MeeTunePlayerSkin(parent,controls);
            assertNull(ReflectionHelpers.getField(original,"mJoi"));
            original.release();
        }
    }

    @Test @Config(sdk={30,34})
    public void openingSongsWithoutAnAlbumAndReturningFromLyrics() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            var prefs = a.getSharedPreferences("meetune",0);
            var video = new com.liskovsoft.smartyoutubetv2.common.app.models.data.Video();
            video.title = "Home • Search • Library";
            video.author = "Studio";
            for (int style=0;style<4;style++) {
                prefs.edit().putInt("joi_start",style/2).putInt("joi_art_style",1+style%2)
                        .putInt("joi_album",0).putInt("joi_motion",0).putInt("joi_dock",style%2)
                        .putInt("joi_ribbon",style).commit();
                MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
                skin.bind(video);
                skin.show();
                layout(parent,405,876);
                JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
                JoiDeck deck = ReflectionHelpers.getField(skin,"mJoi");
                assertEquals(style<2,stage.getVisibility()==View.VISIBLE);
                assertEquals(style>=2,deck.getVisibility()==View.VISIBLE);
                if (style<2) click(stage,"Open Now Playing");
                click(deck,"Lyrics");
                skin.bind(video); // same song, late metadata, keep reading
                assertEquals(View.VISIBLE,parent.findViewById(R.id.meetune_player_lyrics_page).getVisibility());
                long old = MeeTune.songRequest();
                try {
                    ReflectionHelpers.setStaticField(MeeTune.class, "sSongRequest", old+1);
                    skin.bind(video);
                    assertEquals(style<2,stage.getVisibility()==View.VISIBLE);
                    assertEquals(style>=2,deck.getVisibility()==View.VISIBLE);
                } finally { ReflectionHelpers.setStaticField(MeeTune.class, "sSongRequest", old); }
                if (style>=2) click(deck,"Show artwork");
                layout(parent,405,876);
                if (style==1) {
                    String path = System.getenv("JOI_CAPTURES");
                    Bitmap cover = path == null ? Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
                            : BitmapFactory.decodeFile(path+"/cover.jpg");
                    ReflectionHelpers.callInstanceMethod(skin,"showArt",ReflectionHelpers.ClassParameter.from(
                            android.graphics.drawable.Drawable.class, new BitmapDrawable(a.getResources(),cover)));
                    parent.findViewById(R.id.meetune_player).animate().cancel();
                    parent.findViewById(R.id.meetune_player).setAlpha(1);
                    layout(parent,405,876);
                    render(parent,"rounded");
                }
                for (int i=0;i<125;i++) {
                    int w=300+i, h=548+i*3;
                    stage.insets(24,i%48);
                    stage.update(i%2==1,i%3==1,i*1000,125000,"Opus");
                    layout(parent,w,h);
                    for (int j=0;j<stage.getChildCount();j++) {
                        View child = stage.getChildAt(j);
                        if (child.getVisibility()!=View.VISIBLE) continue;
                        assertTrue(child.toString(),child.getLeft()>=0 && child.getRight()<=w);
                        assertTrue(child.toString(),child.getTop()>=0 && child.getBottom()<=h);
                    }
                }
                skin.release();
            }
        }
    }

    @Test @Config(qualifiers = "w840dp-h388dp-land-mdpi")
    public void landscapeUsesJoiBesideTheArtwork() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
            skin.show();
            layout(parent,840,388);
            JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
            JoiDeck deck = ReflectionHelpers.getField(skin,"mJoi");
            assertEquals(View.GONE,stage.getVisibility());
            assertEquals(View.VISIBLE,deck.getVisibility());
            assertEquals(420,deck.getLeft());
            assertEquals(420,deck.getWidth());
            if (System.getenv("JOI_CAPTURES") != null) {
                View root = parent.findViewById(R.id.meetune_player);
                root.animate().cancel();
                root.setAlpha(1);
                deck.names("After Midnight", "MeeTune");
                render(parent, "joiLandscape");
            }
            View assistant = onlyAssistant(parent);
            assertSame(deck, assistant.getParent());
            assertTrue(assistant.getLeft() > 320 && assistant.getTop() < 48);
            for (int height = 280; height <= 420; height += 4) {
                deck.insets(24, 24);
                layout(deck, 568, height);
                for (int i = 0; i < deck.getChildCount(); i++) {
                    View other = deck.getChildAt(i);
                    if (other == assistant || other.getVisibility() != View.VISIBLE) continue;
                    assertFalse("Overlap at " + height + "dp: " + other.getContentDescription(),
                            assistant.getRight() > other.getLeft() && assistant.getLeft() < other.getRight()
                            && assistant.getBottom() > other.getTop() && assistant.getTop() < other.getBottom());
                }
            }
            deck.insets(0, 0);
            layout(parent,840,388);
            click(deck,"Play");
            click(deck,"Lyrics");
            layout(parent,840,388);
            assertSame(assistant, onlyAssistant(parent));
            assertEquals(View.VISIBLE, parent.findViewById(R.id.meetune_player_lyrics_page).getVisibility());
            click(deck,"Lyrics");
            click(deck,"Pause");
            assertFalse(playing);
            click(deck,"Minimize player");
            assertEquals(Integer.valueOf(1),calls.get("minimize"));
            skin.release();
        }
    }

    @Test @Config(qualifiers="w360dp-h780dp-port-xxhdpi")
    public void repeatedArtworkLyricsAndQueueTransitionsKeepOneTransport() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            a.getSharedPreferences("meetune",0).edit().putInt("joi_motion",0).commit();
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
            skin.show();
            JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
            JoiDeck deck = ReflectionHelpers.getField(skin,"mJoi");
            View original = parent.findViewById(R.id.meetune_player_controls);
            View page = parent.findViewById(R.id.meetune_player_lyrics_page);
            for (int i=0;i<100;i++) {
                layout(parent,1080,2340);
                assertEquals(View.VISIBLE,stage.getVisibility());
                assertEquals(View.GONE,deck.getVisibility());
                assertSame(stage, onlyAssistant(parent).getParent());
                click(stage,"Open Now Playing");
                layout(parent,1080,2340);
                assertEquals(1080,deck.getWidth());
                assertSame(deck, onlyAssistant(parent).getParent());
                assertEquals(View.GONE,stage.getVisibility());
                click(deck,i%2==0 ? "Lyrics" : "Up next");
                layout(parent,1080,2340);
                assertEquals(View.VISIBLE,deck.getVisibility());
                assertEquals(View.VISIBLE,page.getVisibility());
                assertSame(parent.findViewById(R.id.meetune_player_head), onlyAssistant(parent).getParent());
                assertEquals(View.INVISIBLE,original.getVisibility());
                click(deck,i%2==0 ? "Lyrics" : "Up next");
                click(deck,"Show artwork");
                assertEquals(View.INVISIBLE,page.getVisibility());
                assertEquals(View.INVISIBLE,original.getVisibility());
            }
            skin.release();
        }
    }

    @Test public void controlsSeekAndRepeatedResizesStayInBounds() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            JoiDeck deck = new JoiDeck(a, controls, controls::previous,controls::next,controls::like,
                    controls::comments,controls::more,controls::more);
            a.setContentView(deck);
            deck.names("A long title • 音楽 • الموسيقى", "Some artist");
            for (int n=0; n<500; n++) {
                int w = 300 + n%211, h = 548 + n%369;
                deck.insets(24, n%48);
                deck.lyrics(n%2 == 0);
                deck.update(n%7==0, "Speaker", "Opus",48000);
                layout(deck,w,h);
                for (int i=0;i<deck.getChildCount();i++) {
                    View child = deck.getChildAt(i);
                    if (child.getVisibility()!=View.VISIBLE) continue;
                    assertTrue(child.getLeft()>=0 && child.getRight()<=w);
                    assertTrue(child.getTop()>=0 && child.getBottom()<=h);
                }
            }
            click(deck,"Play");
            click(deck,"Pause");
            for (String key : new String[]{"Previous track","Next track","More options","Favourite",
                    "Add to playlist","Audio output","Minimize player"}) click(deck,key);
            for (String name : new String[]{"previous","next","more","like","comments","cast","minimize"})
                assertEquals(name,Integer.valueOf(1),calls.get(name));
            click(deck,"Shuffle");
            assertTrue(MeeTune.shuffle(a));
            click(deck,"Repeat track");
            assertEquals(MeeTune.PLAY_MODES[2], MeeTune.playMode(a));
            SeekBar bar = ReflectionHelpers.getField(deck, "bar");
            for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                MotionEvent e = MotionEvent.obtain(0,100,action,bar.getWidth()*.5f,10,0);
                bar.dispatchTouchEvent(e);
                e.recycle();
            }
            assertEquals(90000L,position,1000L);
            live = true;
            deck.update(false,"Speaker","Opus",48000);
            assertFalse(bar.isEnabled());
        }
    }

    @Test public void interruptedAnimatedTransitionsRestoreTouchTargetsAndStopWithTheScreen() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            a.getSharedPreferences("meetune",0).edit().putInt("joi_motion",1).commit();
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
            skin.show();
            JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
            JoiDeck deck = ReflectionHelpers.getField(skin,"mJoi");
            layout(parent,405,876);
            for (int i=0; i<60; i++) {
                click(stage,"Open Now Playing");
                click(deck,"Lyrics");
                click(deck,"Up next");
                click(deck,"Up next");
                click(deck,"Show artwork");
                layout(parent,405,876);
                assertEquals(View.VISIBLE,stage.getVisibility());
                assertEquals(View.GONE,deck.getVisibility());
                assertSame(stage, onlyAssistant(parent).getParent());
                assertEquals(0,deck.getTranslationY(),.001f);
                assertEquals(1,deck.getAlpha(),.001f);
            }
            skin.hide();
            skin.show();
            assertEquals(0,stage.getTranslationY(),.001f);
            assertEquals(1,stage.getAlpha(),.001f);
            assertTrue(skin.canCheck());
            skin.checkPlayback(a);
            android.app.AlertDialog confirm = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(confirm.isShowing());
            confirm.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(skin.stopCheck());
            assertFalse(skin.stopCheck());
            assertEquals(View.VISIBLE,stage.getVisibility());
            skin.release();
        }
    }

    @Test @Config(sdk={30,34}) public void videoArtworkCanReturnFromTransportWithoutMinimizing() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            a.getSharedPreferences("meetune",0).edit().putInt("joi_start",0)
                    .putInt("joi_effect",4).putInt("joi_content",0).putInt("joi_ribbon",0).commit();
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
            var video = new com.liskovsoft.smartyoutubetv2.common.app.models.data.Video();
            video.title = "Video song";
            skin.bind(video);
            skin.show();
            JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
            JoiDeck deck = ReflectionHelpers.getField(skin,"mJoi");
            ReflectionHelpers.setField(skin,"mVideoSong",true);
            ReflectionHelpers.callInstanceMethod(skin,"syncJoi");
            layout(parent,405,876);
            for (int i=0;i<40;i++) {
                assertEquals(View.VISIBLE,stage.getVisibility());
                assertEquals(View.GONE,deck.getVisibility());
                assertSame(stage, onlyAssistant(parent).getParent());
                assertTrue(stage.videoFoot()>0 && stage.videoFoot()<stage.getHeight());
                click(stage,"Open full controls");
                assertEquals(View.VISIBLE,deck.getVisibility());
                assertEquals(View.GONE,stage.getVisibility());
                click(deck,"Show artwork");
                layout(parent,i%2==0 ? 360 : 405,i%2==0 ? 720 : 876);
            }
            ReflectionHelpers.setField(skin,"mVideoSong",false);
            skin.hide();
            skin.release();
        }
    }

    @Test public void frameReportCountsDeadlinesAndMissingSamplesSeparately() {
        JoiPlaybackCheck.Sample s = new JoiPlaybackCheck.Sample();
        assertEquals("No frame data",s.line(6000));
        for (int i=0; i<720; i++) s.add(i<680 ? 4000000 : 10000000,8333333,0);
        s.add(-1,0,2);
        String line = s.line(6000);
        assertTrue(line.contains("120.0 frames/s recorded"));
        assertTrue(line.contains("40/720 late"));
        assertTrue(line.contains("10.0 ms p95"));
        assertTrue(line.contains("3 missing samples"));
    }

    @Test public void reopeningNeverReplacesLoadedArtWithTheSmallPillBitmap() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
            skin.show();
            layout(parent,405,876);
            Bitmap cover = Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888);
            Bitmap preview = Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
            ReflectionHelpers.callInstanceMethod(skin,"showArt",ReflectionHelpers.ClassParameter.from(
                    android.graphics.drawable.Drawable.class, new BitmapDrawable(a.getResources(),cover)));
            ReflectionHelpers.setField(skin,"mResolvedJoiCover",true);
            android.widget.ImageView art = ReflectionHelpers.getField(skin,"mArt");
            for (int i=0;i<30;i++) {
                skin.openFrom(new android.graphics.Rect(4,710,36,742),preview);
                assertSame(cover,((BitmapDrawable)art.getDrawable()).getBitmap());
            }
            skin.hide();
        }
    }

    @Test public void renderArtworkAnimation() throws Exception {
        String target = System.getenv("JOI_FILM");
        if (target == null) return;
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(parent,controls);
            skin.show();
            View root = ReflectionHelpers.getField(skin,"mRoot");
            root.animate().cancel();
            root.setAlpha(1f);
            layout(parent,404,876);
            JoiStage stage = ReflectionHelpers.getField(skin,"mStage");
            var video = new com.liskovsoft.smartyoutubetv2.common.app.models.data.Video();
            video.title = "After Midnight";
            video.author = "MeeTune";
            ReflectionHelpers.callInstanceMethod(skin, "showNames", ReflectionHelpers.ClassParameter.from(
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.class,video));
            ReflectionHelpers.callInstanceMethod(skin,"showArt",ReflectionHelpers.ClassParameter.from(
                    android.graphics.drawable.Drawable.class,stage.fallback(video.title)));
            Bitmap frame = Bitmap.createBitmap(404,876,Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(frame);
            for (int n=0;n<224;n++) {
                stage.update(true,false,34000+40*n,209000,"AAC");
                layout(parent,404,876);
                parent.draw(canvas);
                try (FileOutputStream out = new FileOutputStream(target+"/view"+n+".png")) {
                    frame.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40));
            }
            skin.hide();
        }
    }

    @Test public void artworkButtonsDeliverFiveHundredTransportActions() {
        try (var host=Robolectric.buildActivity(ComponentActivity.class).setup()) {
            var a=host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            a.getSharedPreferences("meetune",0).edit().putInt("joi_motion",0).commit();
            var parent=new FrameLayout(a);
            a.setContentView(parent);
            var skin=new MeeTunePlayerSkin(parent,controls);
            skin.show();
            layout(parent,405,876);
            JoiStage stage=ReflectionHelpers.getField(skin,"mStage");
            for (int i=0;i<500;i++) {
                click(stage,i%2==0 ? "Play" : "Pause");
                assertEquals(i%2==0,playing);
            }
            assertEquals(500,(int)calls.get("playPause"));
            skin.release();
        }
    }
}
