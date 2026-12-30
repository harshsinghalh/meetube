package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import androidx.recyclerview.widget.RecyclerView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.ComponentActivity;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.GlassSwitch;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MeeTunePerformanceTest {
    private static int count(View view, Class<?> type) {
        if (type.isInstance(view)) return 1;
        int n = 0;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) n += count(group.getChildAt(i), type);
        }
        return n;
    }

    private static View find(View root, String title) {
        if (root instanceof TextView label && title.contentEquals(label.getText())) return label;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View result = find(group.getChildAt(i), title);
                if (result != null) return result;
            }
        }
        return null;
    }

    @Test public void buildAndMeasurePagesOnAndroid13() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity activity = controller.get();
            activity.setTheme(R.style.Theme_NewTube);
            for (int page : new int[]{MeeTuneSettings.SETTINGS, MeeTuneSettings.JOI,
                    MeeTuneSettings.CUSTOMIZE, MeeTuneSettings.CUSTOMIZE_EFFECTS}) {
                for (int i = 0; i < 4; i++) {
                    long start = System.nanoTime();
                    View root = MeeTuneSettings.page(activity, page, id -> {});
                    long built = System.nanoTime();
                    root.measure(View.MeasureSpec.makeMeasureSpec(405, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    root.layout(0, 0, 405, root.getMeasuredHeight());
                    long laidOut = System.nanoTime();
                    assertTrue(root.getHeight() > 0);
                    int switches = count(root, GlassSwitch.class);
                    System.out.println("PAGE " + page + " pass=" + i + " create_ns=" + (built - start)
                            + " layout_ns=" + (laidOut - built) + " switches=" + switches);
                    if (page == MeeTuneSettings.JOI) {
                        int actual = 0;
                        for (Joi.Option option : Joi.Option.values()) {
                            assertNotNull(option.title, find(root, option.title));
                            if (option.labels == null) actual++;
                        }
                        assertEquals(actual, switches);
                    } else if (page == MeeTuneSettings.SETTINGS || page == MeeTuneSettings.CUSTOMIZE) {
                        assertEquals("No unused switches on links", 0, switches);
                    }
                }
            }
        }
    }

    @Test public void everySettingsPageFitsNarrowAndStandardPhones() {
        // Library import and export require MeeTuneActivity. Bind the real host
        // without starting its network-backed feed.
        MeeTuneActivity activity = Robolectric.buildActivity(MeeTuneActivity.class).get();
        activity.setTheme(R.style.Theme_NewTube);
        int[] pages = {MeeTuneSettings.SETTINGS, MeeTuneSettings.CUSTOMIZE, MeeTuneSettings.SOUND,
                MeeTuneSettings.STREAMING, MeeTuneSettings.CANVAS, MeeTuneSettings.HISTORY,
                MeeTuneSettings.LIBRARY, MeeTuneSettings.DOWNLOADS, MeeTuneSettings.CAR,
                MeeTuneSettings.ADD_ONS, MeeTuneSettings.WIDGETS, MeeTuneSettings.EQUALIZER,
                MeeTuneSettings.CUSTOMIZE_PLAYER, MeeTuneSettings.CUSTOMIZE_BRAND,
                MeeTuneSettings.CUSTOMIZE_HOME, MeeTuneSettings.CUSTOMIZE_EFFECTS,
                MeeTuneSettings.JOI, MeeTuneSettings.AETHER};
        for (int page : pages) {
            View root = MeeTuneSettings.page(activity, page, id -> {});
            for (int width : new int[]{320, 405}) {
                root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                root.layout(0, 0, width, root.getMeasuredHeight());
                assertTrue("Empty page " + page, root.getHeight() > 24);
                int labels = checkRows(root, page);
                System.out.println("LAYOUT page=" + page + " width=" + width + " rows=" + labels);
            }
        }
    }

    private static int checkRows(View view, int page) {
        if (view.getVisibility() != View.VISIBLE) return 0;
        if (view.getId() == R.id.settings_row_title && view instanceof TextView t) {
            String name = page + " / " + t.getText();
            assertTrue(name, t.length() > 0 && t.getWidth() > 0 && t.getHeight() > 0);
            View parent = t;
            while (parent.isEnabled() && !parent.isClickable() && parent.getParent() instanceof View p) parent = p;
            assertTrue(name, parent.getHeight() >= 48);
            if (page == MeeTuneSettings.SOUND && !MeeTuneBitPerfect.supported()
                    && t.getContext().getString(R.string.meetune_bit_perfect).contentEquals(t.getText())) {
                // Bit-perfect USB output needs Android 14. Keep its explanation visible on 13.
                assertFalse(name, parent.isEnabled());
                assertFalse(name, parent.isClickable());
                assertFalse(name, parent.findViewById(R.id.settings_row_switch).isEnabled());
            } else {
                assertTrue(name, parent.isEnabled() && parent.isClickable());
            }
            return 1;
        }
        int rows = 0;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) rows += checkRows(group.getChildAt(i), page);
        }
        return rows;
    }

    private static View row(View root, String title) {
        View view = find(root, title);
        assertNotNull(title, view);
        while (!view.isClickable() && view.getParent() instanceof View parent) view = parent;
        assertTrue(title, view.isClickable());
        return view;
    }

    @Test public void joiControlsKeepFocusAndSelection() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity activity = controller.get();
            activity.setTheme(R.style.Theme_NewTube);
            View page = MeeTuneSettings.page(activity, MeeTuneSettings.JOI, id -> {});
            activity.setContentView(page);
            View option = row(page, Joi.Option.MOTION.title);
            GlassSwitch toggle = option.findViewById(R.id.settings_row_switch);
            boolean initial = toggle.isChecked();
            for (int i = 0; i < 40; i++) {
                assertTrue(option.performClick());
                assertEquals(i % 2 == 0 ? !initial : initial, Joi.Option.MOTION.on(activity));
                assertEquals(toggle.isChecked(), option.createAccessibilityNodeInfo().isChecked());
            }
            View speed = row(page, Joi.Option.SPEED.title);
            assertTrue(speed.performClick());
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            assertTrue(row(dialog.getWindow().getDecorView(), "Fast").performClick());
            assertEquals(2, Joi.Option.SPEED.value(activity));
            assertSame(speed, row(page, Joi.Option.SPEED.title));
            assertSame(option, row(page, Joi.Option.MOTION.title));
            assertEquals("Fast", ((TextView) speed.findViewById(R.id.settings_row_summary)).getText().toString());
        }
    }

    @Test public void severalShelvesShareMasksAndHandleReusedCoverStorage() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity activity = controller.get();
            activity.setTheme(R.style.Theme_NewTube);
            RecyclerView first = new RecyclerView(activity);
            RecyclerView second = new RecyclerView(activity);
            CoverGlow.attach(first);
            CoverGlow.attach(first);
            CoverGlow.attach(second);
            assertEquals(1, first.getItemDecorationCount());
            CoverGlow a = (CoverGlow) first.getItemDecorationAt(0);
            CoverGlow b = (CoverGlow) second.getItemDecorationAt(0);
            Bitmap mask = a.mask(184, 180, 14);
            assertEquals(Bitmap.Config.ALPHA_8, mask.getConfig());
            for (int i = 0; i < 2000; i++) {
                assertSame(mask, b.mask(184, 180, 14));
                assertNotSame(mask, b.mask(96, 96, 12));
            }
            Bitmap storage = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
            storage.eraseColor(Color.RED);
            BitmapDrawable one = new BitmapDrawable(activity.getResources(), storage);
            one.setBounds(12, 14, 48, 50);
            int red = CoverGlow.accent(one);
            assertEquals(12, one.getBounds().left);
            assertTrue(Color.red(red) > Color.blue(red));
            BitmapDrawable another = new BitmapDrawable(activity.getResources(), storage);
            assertEquals(red, CoverGlow.accent(another));
            storage.eraseColor(Color.BLUE);
            int blue = CoverGlow.accent(another);
            assertTrue(Color.red(blue) < Color.blue(blue));
            storage.recycle();
            assertEquals(0xfff2f2f2, CoverGlow.accent(one));
        }
    }
}
