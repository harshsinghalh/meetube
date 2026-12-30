package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;

import com.liskovsoft.smartyoutubetv2.tv.R;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

/** Explore's decorative cards must not queue ahead of a search, song or Library request. */
final class MeeTuneStackArt {
    private static final Executor COVERS = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor executor;
    private final Loading loader;
    private final BiConsumer<View, List<String>> paint;
    // Main-thread state scoped to this adapter. No global loading flags left by an old activity.
    private final LruCache<String, List<String>> cache = new LruCache<>(64);
    private final Map<String, List<WeakReference<View>>> waiting = new HashMap<>();

    interface Loading {
        List<String> load(Context app, String browseId, String params) throws Exception;
    }

    MeeTuneStackArt(BiConsumer<View, List<String>> paint) {
        this(COVERS, MeeTuneStackArt::covers, paint);
    }

    MeeTuneStackArt(Executor executor, Loading loader, BiConsumer<View, List<String>> paint) {
        this.executor = executor;
        this.loader = loader;
        this.paint = paint;
    }

    void bind(View card, MusicApi.Item item, String account) {
        String key = account + "|" + item.browseId + "|" + item.params;
        Object previous = card.getTag(R.id.meetune_mood_card);
        if (previous instanceof View.OnAttachStateChangeListener) {
            card.removeOnAttachStateChangeListener((View.OnAttachStateChangeListener) previous);
        }
        card.setTag(R.id.meetune_mood_card, key);
        List<String> known = cache.get(key);
        if (known != null) {
            deliver(card, key, known);
            return;
        }
        if (item.browseId == null) return;
        List<WeakReference<View>> listeners = waiting.get(key);
        if (listeners != null) {
            for (WeakReference<View> listener : listeners) if (listener.get() == card) return;
            listeners.add(new WeakReference<>(card));
            return;
        }
        listeners = new ArrayList<>();
        listeners.add(new WeakReference<>(card));
        waiting.put(key, listeners);
        Context app = card.getContext().getApplicationContext();
        String id = item.browseId, params = item.params;
        executor.execute(() -> {
            List<String> found = null;
            try {
                found = loader.load(app, id, params);
            } catch (Exception unavailable) {
                // Keep the generated cover and allow a retry on the next bind.
            }
            List<String> result = found;
            main.post(() -> {
                List<WeakReference<View>> pending = waiting.remove(key);
                if (result == null) return;
                cache.put(key, result);
                for (WeakReference<View> ref : pending) {
                    View target = ref.get();
                    if (target != null && key.equals(target.getTag(R.id.meetune_mood_card))) {
                        deliver(target, key, result);
                    }
                }
            });
        });
    }

    private void deliver(View card, String key, List<String> urls) {
        if (urls.isEmpty()) return;
        if (card.isAttachedToWindow()) {
            paint.accept(card, urls);
            return;
        }
        // RecyclerView may prefetch a card and attach it later without a second bind.
        View.OnAttachStateChangeListener pending = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                if (v.getTag(R.id.meetune_mood_card) != this) return;
                v.setTag(R.id.meetune_mood_card, key);
                paint.accept(v, urls);
            }
            @Override public void onViewDetachedFromWindow(View v) {}
        };
        card.setTag(R.id.meetune_mood_card, pending);
        card.addOnAttachStateChangeListener(pending);
    }

    private static List<String> covers(Context app, String id, String params) throws Exception {
        List<String> found = new ArrayList<>(3);
        for (MusicApi.Shelf shelf : MusicApi.browse(app, id, params)) {
            if (shelf.header) continue;
            for (MusicApi.Item song : shelf.items) {
                if (song.art != null && !found.contains(song.art)) found.add(song.art);
                if (found.size() == 3) return found;
            }
        }
        return found;
    }
}
