package com.newtube.mobile.ui.meetune;

import android.app.Application;
import android.content.Context;
import android.view.View;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class, qualifiers = "w405dp-h876dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class MeeTuneBrowsePerformanceTest {
    @Test public void metadataIndexSurvivesRepeatedReadsAndTracksRestoreAndEdits() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        JSONArray songs = new JSONArray();
        for (int i = 0; i < 5000; i++) songs.put(new JSONObject().put("v", "track-" + i));
        JSONObject playlist = new JSONObject().put("id", "a").put("name", "Old").put("songs", songs);
        String raw = new JSONObject().put("playlists", new JSONArray().put(playlist))
                .put("saved", new JSONArray().put(new JSONObject().put("b", "MPRE1").put("pinned", true))).toString();
        MeeTune.prefs(c).edit().putString(MeeTuneLibrary.KEY, raw).apply();
        String id = MeeTuneLibrary.PLAYLIST + "a";
        MeeTuneLibrary.Index index = MeeTuneLibrary.index(c);
        long start = System.nanoTime();
        for (int i = 0; i < 10000; i++) {
            assertTrue(MeeTuneLibrary.isSaved(c, "MPRE1"));
            assertFalse(MeeTuneLibrary.isSaved(c, "missing"));
            assertTrue(MeeTuneLibrary.exists(c, id));
            assertTrue(MeeTuneLibrary.isPinned(c, "MPRE1"));
            assertEquals("Old", MeeTuneLibrary.playlistTitle(c, id, null));
        }
        System.out.println("50,000 hot library queries over 5,000 songs, host elapsed ns " + (System.nanoTime() - start));
        assertSame(index, MeeTuneLibrary.index(c));
        MeeTuneLibrary.rename(c, id, "New");
        assertNotSame(index, MeeTuneLibrary.index(c));
        assertEquals("New", MeeTuneLibrary.playlistTitle(c, id, null));
        MeeTuneLibrary.setPinned(c, id, true);
        assertTrue(MeeTuneLibrary.isPinned(c, id));
        MeeTuneLibrary.setSaved(c, "MPRE1", null, false);
        assertFalse(MeeTuneLibrary.isSaved(c, "MPRE1"));
        assertFalse(MeeTuneLibrary.isPinned(c, "MPRE1"));
        // A restore bypasses the edit methods.
        MeeTune.prefs(c).edit().putString(MeeTuneLibrary.KEY, raw).apply();
        assertEquals("Old", MeeTuneLibrary.playlistTitle(c, id, null));
        assertTrue(MeeTuneLibrary.isSaved(c, "MPRE1"));
        assertFalse(MeeTuneLibrary.isPinned(c, id));
        MeeTune.prefs(c).edit().remove(MeeTuneLibrary.KEY).apply();
        assertFalse(MeeTuneLibrary.exists(c, id));
        assertFalse(MeeTuneLibrary.isSaved(c, "MPRE1"));
    }

    private static MeeTuneAdapter.Row shelf(int style, int size) {
        MeeTuneAdapter.Row row = new MeeTuneAdapter.Row(MeeTuneAdapter.CAROUSEL);
        row.style = style;
        row.shelf = new MusicApi.Shelf();
        for (int i = 0; i < size; i++) {
            MusicApi.Item item = new MusicApi.Item();
            item.kind = MusicApi.CARD;
            item.title = "Card " + i;
            row.shelf.items.add(item);
        }
        return row;
    }

    @Test public void aHugeLibraryBindsBoundedWindowsIncludingTheLastCard() {
        try (var activity = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = activity.get();
            a.setTheme(R.style.Theme_NewTube);
            RecyclerView outer = new RecyclerView(a);
            a.setContentView(outer);
            MeeTuneAdapter adapter = new MeeTuneAdapter(null);
            MeeTuneAdapter.Row row = shelf(MeeTuneAdapter.GRID, 6001);
            adapter.setRows(Collections.singletonList(row));
            assertEquals(1001, adapter.getItemCount());
            for (int i = 0; i < adapter.getItemCount(); i++) {
                assertSame(row.shelf, adapter.rowAt(i).shelf);
                assertEquals(i * 6, adapter.rowAt(i).gridStart);
            }
            RecyclerView.ViewHolder holder = adapter.onCreateViewHolder(outer, MeeTuneAdapter.CAROUSEL);
            RecyclerView nested = (RecyclerView) holder.itemView;
            adapter.onBindViewHolder(holder, 0);
            assertEquals(6, nested.getAdapter().getItemCount());
            adapter.onBindViewHolder(holder, 1000);
            assertEquals(1, nested.getAdapter().getItemCount());
            nested.measure(View.MeasureSpec.EXACTLY | 405, View.MeasureSpec.UNSPECIFIED);
            nested.layout(0, 0, 405, nested.getMeasuredHeight());
            assertEquals(1, nested.getChildCount());
            TextView title = nested.getChildAt(0).findViewById(R.id.meetune_title);
            assertEquals("Card 6000", title.getText().toString());
            assertEquals(6001, row.shelf.items.size());
        }
    }

    @Test public void shelfRecyclingKeepsOnlyTheCurrentPager() {
        try (var activity = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = activity.get();
            a.setTheme(R.style.Theme_NewTube);
            RecyclerView outer = new RecyclerView(a);
            MeeTuneAdapter adapter = new MeeTuneAdapter(null);
            adapter.setRows(java.util.Arrays.asList(shelf(MeeTuneAdapter.COLUMNS, 12), shelf(MeeTuneAdapter.TILE, 7)));
            RecyclerView.ViewHolder holder = adapter.onCreateViewHolder(outer, MeeTuneAdapter.CAROUSEL);
            RecyclerView nested = (RecyclerView) holder.itemView;
            adapter.onBindViewHolder(holder, 0);
            RecyclerView.OnFlingListener pager = nested.getOnFlingListener();
            assertTrue(pager instanceof PagerSnapHelper);
            for (int i = 0; i < 120; i++) {
                adapter.onBindViewHolder(holder, 0);
                assertSame(pager, nested.getOnFlingListener());
                assertEquals(3, nested.getAdapter().getItemCount());
            }
            adapter.onBindViewHolder(holder, 1);
            assertNull(nested.getOnFlingListener());
            assertEquals(7, nested.getAdapter().getItemCount());
        }
    }

    @Test public void downloadTicksUpdateOnlyTheMatchingDisplayedItems() {
        MeeTuneAdapter adapter = new MeeTuneAdapter(null);
        List<MeeTuneAdapter.Row> rows = new ArrayList<>();
        for (int i = 0; i < 4000; i++) {
            MeeTuneAdapter.Row row = new MeeTuneAdapter.Row(MeeTuneAdapter.SONG);
            row.item = new MusicApi.Item();
            rows.add(row);
        }
        adapter.setRows(rows);
        List<Integer> changed = new ArrayList<>();
        adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override public void onChanged() { fail("Whole list was rebound"); }
            @Override public void onItemRangeChanged(int start, int count, Object payload) {
                assertEquals(1, count);
                assertSame(MeeTuneAdapter.PROGRESS, payload);
                changed.add(start);
            }
        });
        adapter.refreshDownloads(Collections.emptySet());
        adapter.refreshDownloads(Collections.singleton(new MusicApi.Item()));
        assertTrue(changed.isEmpty());
        adapter.refreshDownloads(Collections.singleton(rows.get(3851).item));
        assertEquals(Collections.singletonList(3851), changed);
    }

    private static MusicApi.Shelf songShelf(String id) {
        MusicApi.Shelf shelf = new MusicApi.Shelf();
        MusicApi.Item song = new MusicApi.Item();
        song.videoId = id;
        song.title = id;
        song.kind = MusicApi.SONG;
        shelf.items.add(song);
        return shelf;
    }

    @Test public void firstUsableHomePrecedesSupplementalWorkAndSurvivesItsFailure() {
        for (int i = 0; i < 250; i++) {
            List<String> events = new ArrayList<>();
            boolean fail = i % 2 == 0;
            MusicApi.Shelf primary = songShelf("initial");
            MusicApi.Shelf other = songShelf("optional");
            MeeTune.deliverHome(Collections.singletonList(primary), () -> {
                assertEquals(Collections.singletonList("first"), events);
                events.add("load extra");
                if (fail) throw new java.io.IOException("offline");
                return Collections.singletonList(other);
            }, first -> {
                assertSame(primary, first.get(0).shelf);
                events.add("first");
            }, appended -> {
                if (fail) assertTrue(appended.isEmpty());
                else assertSame(other, appended.get(0).shelf);
                events.add("continue");
            });
            assertEquals(java.util.Arrays.asList("first", "load extra", "continue"), events);
        }
    }

    @Test public void optionalShelfCanFillAnEmptyHomeExactlyOnce() {
        List<MeeTuneAdapter.Row> shown = new ArrayList<>();
        MusicApi.Shelf other = songShelf("optional");
        MeeTune.deliverHome(Collections.emptyList(), () -> Collections.singletonList(other),
                shown::addAll, rows -> assertTrue(rows.isEmpty()));
        assertEquals(1, shown.size());
        assertSame(other, shown.get(0).shelf);
    }

    @Test public void exploreArtworkHandlesRecyclingMultipleCardsAndRetries() {
        try (var controller = Robolectric.buildActivity(ComponentActivity.class).setup()) {
            ComponentActivity a = controller.get();
            android.widget.LinearLayout root = new android.widget.LinearLayout(a);
            a.setContentView(root);
            View one = new View(a), two = new View(a);
            root.addView(one);
            root.addView(two);
            List<Runnable> queue = new ArrayList<>();
            List<View> painted = new ArrayList<>();
            MeeTuneStackArt art = new MeeTuneStackArt(queue::add, (app, id, params) -> {
                if ("bad".equals(id)) throw new java.io.IOException("offline");
                return Collections.singletonList(id);
            }, (target, urls) -> painted.add(target));
            MusicApi.Item item = new MusicApi.Item();
            item.browseId = "one";
            for (int i = 0; i < 500; i++) art.bind(one, item, "a");
            art.bind(two, item, "a");
            assertEquals(1, queue.size());
            item.browseId = "two";
            art.bind(one, item, "a");
            queue.remove(0).run();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(Collections.singletonList(two), painted);
            queue.remove(0).run();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(java.util.Arrays.asList(two, one), painted);
            art.bind(one, item, "a");
            assertTrue(queue.isEmpty());
            View prefetched = new View(a);
            painted.clear();
            art.bind(prefetched, item, "a");
            art.bind(prefetched, item, "a");
            assertTrue(painted.isEmpty());
            root.addView(prefetched);
            assertEquals(Collections.singletonList(prefetched), painted);
            assertTrue(queue.isEmpty());
            art.bind(one, item, "b");
            assertEquals(1, queue.size());
            queue.remove(0).run();
            item.browseId = "bad";
            for (int i = 0; i < 2; i++) {
                art.bind(one, item, "a");
                assertEquals(1, queue.size());
                queue.remove(0).run();
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            }
        }
    }
}
