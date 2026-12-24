package com.newtube.mobile.ott;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Persist only user-selected documents. Never retain third-party stream URLs or headers. */
final class OttStore {
    final SharedPreferences settings;
    final SharedPreferences library;
    OttStore(Context c) {
        settings = c.getSharedPreferences("myott_style",0);
        library = c.getSharedPreferences("myott_library",0);
    }

    static final class Entry {
        final Uri uri;
        final String title;
        final long position, duration;
        Entry(Uri uri, String title, long position, long duration) {
            this.uri = uri;
            this.title = title;
            this.position = Math.max(0,position);
            this.duration = Math.max(0,duration);
        }
        boolean finished() { return duration > 0 && position >= duration; }
    }

    List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        try {
            JSONArray data = new JSONArray(library.getString("documents","[]"));
            for (int i=0; i<data.length(); i++) {
                JSONObject j = data.optJSONObject(i);
                if (j == null) continue;
                Uri uri = Uri.parse(j.optString("uri"));
                if ("content".equals(uri.getScheme())) entries.add(new Entry(uri,j.optString("title"),
                        j.optLong("position"),j.optLong("duration")));
            }
        } catch (org.json.JSONException ignored) {}
        return entries;
    }

    Entry find(Uri uri) {
        for (Entry e : entries()) if (e.uri.equals(uri)) return e;
        return null;
    }

    void put(Entry entry) { edit(entry.uri,entry); }
    void remove(Uri uri) { edit(uri,null); }
    private void edit(Uri uri, Entry first) {
        if (!"content".equals(uri.getScheme())) return;
        List<Entry> items = entries();
        items.removeIf(e -> e.uri.equals(uri));
        if (first != null) items.add(0, first);
        JSONArray data = new JSONArray();
        for (Entry entry : items) {
            try {
                data.put(new JSONObject().put("uri",entry.uri.toString()).put("title",entry.title)
                        .put("position",entry.position).put("duration",entry.duration));
            } catch (org.json.JSONException invalid) { return; }
        }
        library.edit().putString("documents", data.toString()).apply();
    }
}
