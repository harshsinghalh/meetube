package com.newtube.mobile.ui.meetune;

import static org.junit.Assert.*;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class, qualifiers = "w360dp-h740dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class LyricsStudioTest {
    private static View find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView)v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i = 0; i < group.getChildCount(); i++) {
                View result = find(group.getChildAt(i), text);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static void tap(Dialog sheet, String label) {
        View item = find(sheet.getWindow().getDecorView(), label);
        assertNotNull(label, item);
        if (item instanceof android.widget.CompoundButton control) {
            boolean before = control.isChecked();
            control.performClick();
            assertTrue(label, before != control.isChecked());
        } else {
            assertTrue(label, item.performClick());
        }
    }

    @Test public void cancellationLeavesTheDraftOutOfPlaybackAndDoneAppliesOnce() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity activity = controller.get();
            activity.setTheme(R.style.Theme_NewTube);
            int[] applied = {0};
            for (int pass = 0; pass < 2; pass++) {
                LyricsStudio.show(activity, () -> applied[0]++);
                Dialog sheet = ShadowDialog.getLatestDialog();
                assertTrue(sheet.isShowing());
                tap(sheet, "115%");
                tap(sheet, "Mint");
                tap(sheet, "Center lyrics");
                tap(sheet, "Highlight timed words");
                assertEquals(100, LyricsStudio.read(activity).getInt("scale"));
                tap(sheet, pass == 0 ? "Cancel" : "Done");
                assertEquals(pass, applied[0]);
            }
            Bundle saved = LyricsStudio.read(activity);
            assertEquals(115, saved.getInt("scale"));
            assertEquals(0xff98f7de, saved.getInt("ink"));
            assertTrue(saved.getBoolean("center"));
            assertFalse(MeeTune.wordLyrics(activity));
        }
    }

    @Test public void classicChangesKeepThePreviewAttachedAndRespectCancellation() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity activity = controller.get();
            activity.setTheme(R.style.Theme_NewTube);
            LyricsStudio.show(activity, () -> fail("Draft was saved"));
            Dialog sheet = ShadowDialog.getLatestDialog();
            View root = sheet.getWindow().getDecorView();
            TextView line = (TextView)find(root,"Lights on the water");
            assertNotNull(line);
            float initial = line.getTextSize();
            tap(sheet,"130%");
            tap(sheet,"Rose");
            tap(sheet,"Center lyrics");
            tap(sheet,"Reduce motion");
            assertSame(line,find(root,"Lights on the water"));
            assertTrue(line.getTextSize()>initial);
            assertEquals(0xffffb6cd,line.getCurrentTextColor());
            assertEquals(android.view.Gravity.CENTER,line.getGravity());
            tap(sheet,"Cancel");
            assertEquals(100,LyricsStudio.read(activity).getInt("scale"));
        }
    }

    @Test public void nativeChangesOnlyDriveHostsWhileLinkedAndClassicUnlinks() {
        Context c = RuntimeEnvironment.getApplication();
        var shared = c.getSharedPreferences("lighting.lyric.look", 0);
        var aether = c.getSharedPreferences("aether", 0);
        aether.edit().putInt("lyrics_style", LyricsStudio.LINE).putBoolean("romanise", true)
                .putBoolean("latin_first", true).putInt("crossfade", 8).apply();
        assertEquals(LyricsStudio.CLASSIC, LyricsStudio.read(c).getInt("style"));
        assertFalse(MeeTune.romanizedLyrics(c));
        shared.edit().putBoolean("linked", true).apply();
        assertEquals(LyricsStudio.LINE, LyricsStudio.read(c).getInt("style"));
        assertTrue(MeeTune.romanizedLyrics(c));
        assertTrue(LyricsStudio.read(c).getBoolean("latin"));
        aether.edit().putInt("lyrics_style", LyricsStudio.STARS).apply();
        Bundle draft = LyricsStudio.read(c);
        assertEquals(LyricsStudio.STARS, draft.getInt("style"));
        draft.putInt("style", LyricsStudio.CLASSIC);
        assertTrue(LyricsStudio.save(c, draft));
        assertFalse(LyricsStudio.linked(c));
        assertEquals(LyricsStudio.CLASSIC, LyricsStudio.read(c).getInt("style"));
        assertEquals(LyricsStudio.STARS, aether.getInt("lyrics_style", -1));
        assertEquals(8, aether.getInt("crossfade", -1));
    }

    @Test public void allModesPersistAndInvalidValuesFailBackToReadableDefaults() {
        Context c = RuntimeEnvironment.getApplication();
        for (int style : new int[]{2, 1, 0, -1, 8}) {
            Bundle look = LyricsStudio.read(c);
            look.putInt("style", style);
            look.putInt("scale", -1);
            look.putInt("ink", 0x11000000);
            assertTrue(LyricsStudio.save(c, look));
            Bundle saved = LyricsStudio.read(c);
            assertEquals(style == 8 ? LyricsStudio.CLASSIC : style, saved.getInt("style"));
            assertEquals(100, saved.getInt("scale"));
            assertEquals(0, saved.getInt("ink"));
        }
    }
}
