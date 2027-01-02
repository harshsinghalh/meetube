package com.newtube.mobile.ui.playback;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.FrameLayout;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.aurora.ArtworkAndroidTest;
import com.newtube.mobile.ui.aurora.AuroraArtwork;
import com.newtube.mobile.ui.meetune.JoiStage;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;

import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.util.Collections;
import static org.junit.Assert.*;

/** Exercises actual player views against local illustrations and a simulated transport, offline. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AuroraPlaybackTest {
    private boolean playing = true;
    private final MeeTunePlayerSkin.Controls controls = (MeeTunePlayerSkin.Controls) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class[]{MeeTunePlayerSkin.Controls.class}, (o, method, args) -> {
                switch (method.getName()) {
                    case "position": return 1530L;
                    case "duration": return 180000L;
                    case "playing": return playing;
                    case "playPause": playing = !playing; break;
                    case "related": return Collections.emptyList();
                    case "live":
                    case "hasComments":
                    case "liked": return false;
                }
                return null;
            });

    private static void layout(View v) {
        v.measure(View.MeasureSpec.EXACTLY | 405, View.MeasureSpec.EXACTLY | 876);
        v.layout(0, 0, 405, 876);
    }

    private static void capture(View view, String name) throws Exception {
        String destination = System.getenv("JOI_CAPTURES");
        if (destination == null) return;
        Bitmap frame = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(frame));
        try (FileOutputStream f = new FileOutputStream(destination + "/aurora-now-playing-" + name + ".png")) {
            assertTrue(frame.compress(Bitmap.CompressFormat.PNG, 100, f));
        }
        frame.recycle();
    }

    @Test public void galleryUsesPlayerControlsAndStopsDuringHide() throws Exception {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            var activity = host.get();
            activity.setTheme(R.style.Theme_NewTube_Player);
            var settings = activity.getSharedPreferences("aurora_art",0);
            settings.edit().putBoolean("enabled",true).putInt("density",100).commit();
            activity.getSharedPreferences("meetune",0).edit().putInt("joi_motion",0).commit();
            FrameLayout frame = new FrameLayout(activity);
            activity.setContentView(frame);
            MeeTunePlayerSkin skin = new MeeTunePlayerSkin(frame, controls);
            skin.show();
            View root = ReflectionHelpers.getField(skin,"mRoot");
            root.animate().cancel();
            root.setAlpha(1);
            AuroraArtwork artwork = ReflectionHelpers.getField(skin, "mAurora");
            JoiStage stage = ReflectionHelpers.getField(skin, "mStage");
            layout(frame);
            View deckMixer = ReflectionHelpers.getField(ReflectionHelpers.getField(skin, "mJoi"), "stem");
            View galleryMixer = ReflectionHelpers.getField(stage,"stem");
            for (boolean visible : new boolean[]{false,true}) {
                activity.getSharedPreferences("meetune",0).edit().putBoolean("player_button_stemfusion",visible).commit();
                skin.commentsChanged();
                int expected = visible ? View.VISIBLE : View.GONE;
                assertEquals(expected,deckMixer.getVisibility());
                assertEquals(expected,galleryMixer.getVisibility());
                assertEquals(expected,root.findViewById(R.id.meetune_player_stemfusion_cell).getVisibility());
            }
            for (boolean ocean : new boolean[]{false,true}) {
                settings.edit().putInt("scene",ocean ? 3 : 2).commit();
                Video track = new Video();
                track.title = ocean ? "Blue Hour" : "Copper Light";
                track.author = "Aurora";
                artwork.track(track.title);
                ReflectionHelpers.callInstanceMethod(skin,"showNames", ReflectionHelpers.ClassParameter.from(Video.class,track));
                Drawable cover = new BitmapDrawable(activity.getResources(), ArtworkAndroidTest.illustration(ocean));
                ReflectionHelpers.callInstanceMethod(skin,"showArt", ReflectionHelpers.ClassParameter.from(Drawable.class,cover));
                skin.update();
                layout(frame);
                assertTrue(artwork.enabled());
                assertNotNull(ReflectionHelpers.getField(artwork,"scene"));
                JoiDeck deck = ReflectionHelpers.getField(skin, "mJoi");
                assertEquals(View.VISIBLE, deck.getVisibility());
                capture(frame, ocean ? "ocean" : "autumn");
                ReflectionHelpers.callInstanceMethod(skin, "expandJoi", ReflectionHelpers.ClassParameter.from(boolean.class,false));
                layout(frame);
                assertEquals(View.VISIBLE, stage.getVisibility());
                capture(frame, ocean ? "ocean-gallery" : "autumn-gallery");
                for (int i=0; i<stage.getChildCount(); i++) {
                    View button = stage.getChildAt(i);
                    if ("Pause".contentEquals(String.valueOf(button.getContentDescription()))) {
                        assertTrue(button.performClick());
                        break;
                    }
                }
                assertFalse(playing);
                skin.update();
                assertEquals(Boolean.FALSE, ReflectionHelpers.getField(artwork, "scheduled"));
                controls.playPause();
                ReflectionHelpers.callInstanceMethod(skin, "expandJoi", ReflectionHelpers.ClassParameter.from(boolean.class,true));
                skin.update();
            }
            for (int i = 0; i < 32; i++) {
                skin.hide();
                assertEquals(Boolean.FALSE, ReflectionHelpers.getField(artwork, "scheduled"));
                skin.show();
                skin.update();
            }
            skin.release();
            assertEquals(Boolean.FALSE, ReflectionHelpers.getField(artwork, "attached"));
            assertNull(ReflectionHelpers.getField(artwork, "renderer"));
        }
    }
}
