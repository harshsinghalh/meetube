package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.newtube.mobile.ui.common.GlassChipTrack;
import java.util.Arrays;
import java.util.List;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import java.io.FileOutputStream;
import java.io.IOException;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.GlassSource;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JoiHomeTest {
    private static void layout(View view, int w, int h) {
        view.measure(View.MeasureSpec.EXACTLY | w, h == 0 ? 0 : View.MeasureSpec.EXACTLY | h);
        view.layout(0, 0, w, view.getMeasuredHeight());
    }

    @Test public void tipStaysInlineAndDismissesIndependentlyOfSwitchingApps() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            a.setContentView(R.layout.activity_meetune);
            FrameLayout root = a.findViewById(R.id.meetune_root);
            View hint = root.findViewById(R.id.meetune_meetube_hint);
            int[] events = new int[2];
            View slot = MeeTuneHome.hint(a, hint, () -> events[0]++, () -> events[1]++);
            assertSame(slot, hint.getParent());
            assertEquals(0, events[1]);
            root.addView(slot);
            View close = slot.findViewById(R.id.meetune_meetube_hint_close);
            for (int w : new int[]{280, 320, 411}) {
                layout(slot, w, 0);
                assertTrue(close.getWidth() >= 48 && close.getHeight() >= 48);
                assertTrue(close.getRight() <= ((View) close.getParent()).getWidth());
                assertTrue(slot.getHeight() >= 48);
            }
            root.removeView(slot);
            root.addView(slot);
            assertEquals(1, events[1]);
            hint.performClick();
            close.performClick();
            assertEquals(1, events[0]);
            assertEquals(View.GONE, slot.getVisibility());
        }
    }

    @Test public void artworkFallsAwayBeforeMetadataForOneAndTwoLineTitles() {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            View card = LayoutInflater.from(a).inflate(R.layout.meetune_card_big, new FrameLayout(a), false);
            MeeTuneHome.protectCaption(card);
            TextView title = card.findViewById(R.id.meetune_title);
            ((TextView) card.findViewById(R.id.meetune_subtitle)).setText("Live session");
            View shade = card.findViewById(R.id.meetune_scrim);
            for (String heading : new String[]{"Evening", "Evening\nStudio session"}) {
                title.setText(heading);
                layout(card, 236, 320);
                Bitmap mask = Bitmap.createBitmap(shade.getWidth(), shade.getHeight(), Bitmap.Config.ARGB_8888);
                shade.draw(new Canvas(mask));
                int y = ((View) title.getParent()).getTop() - shade.getTop();
                assertEquals(0, Color.alpha(mask.getPixel(10, 1)));
                int edge = Color.alpha(mask.getPixel(10, y - 34));
                assertTrue(edge > 40 && edge < 220);
                assertTrue(Color.alpha(mask.getPixel(10, y + 16)) >= 245);
                assertTrue(Color.alpha(mask.getPixel(10, mask.getHeight()-1)) >= 245);
                mask.recycle();
            }
        }
    }

    private static void touch(View view, int action, int x, int y) {
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, 0);
        try { view.dispatchTouchEvent(event); } finally { event.recycle(); }
    }

    @Test public void fullHeightTapsAndCancelledSwipeNeverLoseSelection() throws IOException {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            FrameLayout root = new FrameLayout(a);
            a.setContentView(root);
            GlassSource source = new GlassSource(a);
            root.addView(source);
            int[] taps = new int[3];
            JoiDock dock = new JoiDock(a, source, () -> {}, v -> {}, () -> taps[0]++,
                    () -> taps[1]++, () -> taps[2]++, () -> {});
            root.addView(dock, new FrameLayout.LayoutParams(-1, 48));
            dock.browse(MeeTuneActivity.HOME);
            dock.colour(new Joi.Palette(a, 0xff10407f));
            layout(root, 258, 560);
            JoiRail rail = ReflectionHelpers.getField(dock, "inside");
            int libraryTab = ReflectionHelpers.getStaticField(MeeTuneActivity.class, "LIBRARY");
            int[] tabs = {MeeTuneActivity.HOME, libraryTab, MeeTuneActivity.SEARCH};
            for (int i = 0; i < 36; i++) {
                int k = i % tabs.length;
                View tab = rail.getChildAt(k);
                assertTrue(tab.getWidth() >= 48 && tab.getHeight() >= 48);
                int x = (tab.getLeft() + tab.getRight()) / 2;
                int y = (i & 1) == 0 ? 1 : 47;
                touch(rail, MotionEvent.ACTION_DOWN, x, y);
                touch(rail, MotionEvent.ACTION_UP, x, y);
                shadowOf(Looper.getMainLooper()).idle();
                dock.select(tabs[k], true); // no palette change
                for (int j = 0; j < 3; j++) assertEquals(k == j, rail.getChildAt(j).isSelected());
            }
            assertArrayEquals(new int[]{12, 12, 12}, taps);
            touch(rail, MotionEvent.ACTION_DOWN, 25, 22);
            touch(rail, MotionEvent.ACTION_MOVE, 65, 22);
            touch(rail, MotionEvent.ACTION_CANCEL, 80, 22);
            shadowOf(Looper.getMainLooper()).idle();
            assertArrayEquals(new int[]{12, 12, 12}, taps);
            assertTrue(rail.getChildAt(2).isSelected());

            // Capture the actual native control at rest, independent of animation timing.
            String target = System.getenv("JOI_CAPTURES");
            if (target != null) {
                Joi.Option.MOTION.set(a, 0);
                int[] destinations = {MeeTuneActivity.HOME, MeeTuneActivity.EXPLORE,
                        libraryTab, MeeTuneActivity.SEARCH};
                layout(root, 350, 560);
                Bitmap states = Bitmap.createBitmap(382, 272, Bitmap.Config.ARGB_8888);
                states.eraseColor(Color.BLACK);
                Canvas canvas = new Canvas(states);
                for (int i = 0; i < destinations.length; i++) {
                    dock.select(destinations[i], true);
                    canvas.save();
                    canvas.translate(16, 16 + i * 64);
                    dock.draw(canvas);
                    canvas.restore();
                }
                try (FileOutputStream out = new FileOutputStream(target + "/meetune-dock.png")) {
                    states.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                states.recycle();
            }
        }
    }

    // A bright, deliberately lettered cover makes leaks behind the metadata visible.
    // This is a local fixture only. No account, network, device photos or artwork files.
    private static Bitmap testCover(int seed) {
        Bitmap image = Bitmap.createBitmap(472, 640, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(image);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int[] sky = seed % 2 == 0 ? new int[]{0xff30204d, 0xffd7617e, 0xffffc885}
                : new int[]{0xff071b3b, 0xff2075ac, 0xff62efd6};
        paint.setShader(new LinearGradient(0, 0, 200, 450, sky, null, Shader.TileMode.CLAMP));
        c.drawPaint(paint);
        paint.setShader(null);
        paint.setColor(0xffffedc4);
        c.drawCircle(302 - seed * 29, 247, 88, paint);
        for (int layer = 0; layer < 6; layer++) {
            paint.setColor(0x55091035);
            android.graphics.Path hills = new android.graphics.Path();
            hills.moveTo(0, 640);
            for (int x = 0; x <= 472; x += 2) {
                float y = (float) (290 + layer * 33 + Math.sin(x * .013 + layer * .7 + seed) * 41
                        + Math.sin(x * .029 + layer + seed) * 12);
                hills.lineTo(x, y);
            }
            hills.lineTo(472, 640);
            hills.close();
            c.drawPath(hills, paint);
        }
        paint.setColor(Color.WHITE);
        paint.setTextSize(72);
        paint.setFakeBoldText(true);
        c.drawText("ARTWORK", 20, 586, paint);
        return image;
    }

    private static void applyCovers(View child, int[] index) {
        if (child instanceof ImageView && child.getId() == R.id.meetune_art) {
            ((ImageView) child).setImageBitmap(testCover(index[0]++));
        } else if (child instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) child;
            for (int i = 0; i < group.getChildCount(); i++) applyCovers(group.getChildAt(i), index);
        }
    }

    @Config(qualifiers = "w405dp-h876dp-port-night-mdpi")
    @Test public void nativeHomeWithInlineTipAndLetteredCovers() throws IOException {
        try (var host = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = host.get();
            a.setTheme(R.style.Theme_NewTube);
            a.setContentView(R.layout.activity_meetune);
            FrameLayout root = a.findViewById(R.id.meetune_root);
            com.newtube.mobile.ui.signin.WebSignInSheet.loadAvatar(a, a.findViewById(R.id.meetune_account_avatar), null);
            root.findViewById(R.id.meetune_title).setVisibility(View.GONE);
            root.findViewById(R.id.meetune_nav_glass).setVisibility(View.INVISIBLE);
            Joi.Option.MOTION.set(a, 0);
            GlassSource content = root.findViewById(R.id.meetune_blur);
            FrameLayout filters = root.findViewById(R.id.meetune_top_chips);
            filters.setVisibility(View.VISIBLE);
            filters.setPadding(14, 4, 14, 8);
            GlassChipTrack track = new GlassChipTrack(a);
            track.setGlassSource(content);
            track.setChips(Arrays.asList("All", "Podcasts", "Work out", "Focus", "Relax"));
            filters.addView(track, new FrameLayout.LayoutParams(-1, 44));
            track.setSelected(0);
            View hint = root.findViewById(R.id.meetune_meetube_hint);
            View slot = MeeTuneHome.hint(a, hint, () -> {}, () -> {});
            View spacer = new View(a);
            spacer.setLayoutParams(new FrameLayout.LayoutParams(-1, 56));
            MusicApi.Shelf featured = new MusicApi.Shelf();
            featured.title = "Evening mixes";
            MusicApi.Shelf songs = new MusicApi.Shelf();
            songs.title = "Quick picks";
            for (String title : new String[]{"Sunset on the\nPacific Coast", "Ocean air", "First light"}) {
                MusicApi.Item card = new MusicApi.Item();
                card.title = title;
                card.subtitle = "Electronic • 24 tracks";
                card.kind = MusicApi.CARD;
                featured.items.add(card);
            }
            for (String title : new String[]{"Golden hour", "Quiet water", "After midnight", "Reflections"}) {
                MusicApi.Item song = new MusicApi.Item();
                song.title = title;
                song.kind = MusicApi.SONG;
                song.subtitle = "Studio sessions";
                songs.items.add(song);
            }
            List<MeeTuneAdapter.Row> rows = MeeTuneAdapter.rows(Arrays.asList(featured, songs), false, true);
            rows.add(0, MeeTuneAdapter.viewRow(spacer));
            rows.add(1, MeeTuneAdapter.viewRow(slot));
            RecyclerView list = root.findViewById(R.id.meetune_list);
            list.setLayoutManager(new LinearLayoutManager(a));
            MeeTuneAdapter adapter = new MeeTuneAdapter(null);
            list.setAdapter(adapter);
            adapter.setRows(rows);
            JoiDock dock = new JoiDock(a, content, () -> {}, v -> {}, () -> {}, () -> {}, () -> {}, () -> {});
            dock.browse(MeeTuneActivity.HOME);
            dock.colour(new Joi.Palette(a, 0xff111931, false));
            FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(-1, 48, Gravity.BOTTOM);
            dockParams.setMargins(20, 0, 20, 16);
            root.addView(dock, dockParams);
            RecyclerView.ItemDecoration fade = MeeTuneHome.dockFade(a, () -> dock);
            list.addItemDecoration(fade);
            layout(root, 405, 876);
            shadowOf(Looper.getMainLooper()).idleFor(400, java.util.concurrent.TimeUnit.MILLISECONDS);
            layout(root, 405, 876);
            android.view.ViewGroup chips = (android.view.ViewGroup) track.getChildAt(0);
            assertEquals(5, chips.getChildCount());
            for (int i=0; i<chips.getChildCount(); i++) {
                TextView text = (TextView)chips.getChildAt(i);
                assertTrue("visible filter label", text.isShown() && text.getMeasuredHeight() > 0
                        && text.getText().length() > 0 && android.graphics.Color.alpha(text.getCurrentTextColor()) == 255);
            }
            int[] count = {0};
            applyCovers(list, count);
            assertTrue(count[0] >= 2);
            int[] location = new int[2];
            filters.getLocationInWindow(location);
            int bottom = location[1] + filters.getHeight();
            slot.getLocationInWindow(location);
            assertTrue("inline hint must clear filters", location[1] >= bottom);
            Bitmap overlay = Bitmap.createBitmap(405, 876, Bitmap.Config.ARGB_8888);
            Canvas surface = new Canvas(overlay);
            fade.onDrawOver(surface, list, new RecyclerView.State());
            assertEquals(0, android.graphics.Color.alpha(overlay.getPixel(154, 700)));
            assertTrue(android.graphics.Color.alpha(overlay.getPixel(154, 840)) > 230);
            dock.setVisibility(View.INVISIBLE);
            overlay.eraseColor(0);
            fade.onDrawOver(surface, list, new RecyclerView.State());
            assertEquals(0, overlay.getPixel(154, 840));
            dock.setVisibility(View.VISIBLE);
            overlay.recycle();
            String path = System.getenv("JOI_CAPTURES");
            if (path != null) {
                Bitmap frame = Bitmap.createBitmap(405, 876, Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(frame));
                try (FileOutputStream out = new FileOutputStream(path + "/meetune-home.png")) {
                    frame.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                frame.recycle();
            }
        }
    }
}
