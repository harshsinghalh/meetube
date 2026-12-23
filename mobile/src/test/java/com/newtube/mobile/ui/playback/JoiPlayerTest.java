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

    private static void click(JoiDeck deck, String label) {
        for (int i=0; i<deck.getChildCount(); i++) {
            View v = deck.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && label.contentEquals(String.valueOf(v.getContentDescription()))) {
                assertTrue(v.performClick());
                return;
            }
        }
        fail("No visible control " + label);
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

    @Test public void portraitSkinUsesExistingLyricClockAndFallsBackToClassic() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube_Player);
            FrameLayout parent = new FrameLayout(a);
            a.setContentView(parent);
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
            assertEquals(View.GONE, deck.getVisibility());
            parent.findViewById(R.id.meetune_player_queue_close).performClick();
            assertEquals(View.VISIBLE,deck.getVisibility());
            a.getSharedPreferences("meetune",0).edit().putInt("joi_enable",0).commit();
            assertTrue(skin.stale(a));
            skin.release();
            MeeTunePlayerSkin original = new MeeTunePlayerSkin(parent,controls);
            assertNull(ReflectionHelpers.getField(original,"mJoi"));
            original.release();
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
}
