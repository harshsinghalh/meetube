package com.newtube.mobile.meesave;

import android.net.Uri;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.newtube.mobile.meesave.CobaltProtocol.Problem;
import static com.newtube.mobile.meesave.MeeSave.State;

/** Owned by MeeSave's single storage executor. A transition is published to listeners
 * only after its atomic snapshot commits. Progress ticks are memory-only. */
final class SaveStore {
    static final int LIMIT = 250;
    final File directory;
    final AtomicFile journal;
    private Map<String, Row> rows = new LinkedHashMap<>();
    String endpoint = "", wrapped = "";

    static final class Row {
        final String id;
        final long created;
        String endpoint = "", platform = "", source = "", options = "{}", custom = "";
        String name = "", error = "", mime = "";
        Uri uri;
        long bytes, total = -1;
        State state = State.QUEUED;
        int selection = -1;
        List<String> choices = Collections.emptyList();

        Row() {
            id = UUID.randomUUID().toString();
            created = System.currentTimeMillis();
        }

        private Row(JSONObject item) throws JSONException {
            id = UUID.fromString(item.getString("id")).toString();
            created = item.getLong("created");
            endpoint = item.getString("instance");
            platform = item.getString("platform");
            source = item.getString("source");
            options = item.getString("options");
            custom = item.getString("custom");
            name = item.getString("name");
            error = item.getString("error");
            mime = item.getString("mime");
            String raw = item.getString("uri");
            if (!raw.isEmpty()) {
                uri = Uri.parse(raw);
                if (!MediaFiles.valid(uri)) throw new JSONException("Invalid item reference");
            }
            bytes = item.getLong("bytes");
            total = item.getLong("total");
            state = State.valueOf(item.getString("state"));
            selection = item.getInt("selection");
            JSONArray data = item.getJSONArray("choices");
            List<String> names = new ArrayList<>();
            for (int i=0;i<data.length();i++) names.add(data.getString(i));
            choices = Collections.unmodifiableList(names);
            if (selection < -1 || selection >= choices.size()) throw new JSONException("Invalid selection");
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id",id).put("created",created).put("instance",endpoint)
                    .put("source",source).put("options",options).put("custom",custom)
                    .put("platform",platform).put("name",name).put("error",error)
                    .put("mime",mime).put("uri",uri == null ? "" : uri.toString())
                    .put("state",state.name()).put("bytes",bytes).put("total",total)
                    .put("selection",selection).put("choices",new JSONArray(choices));
        }

        Row copy() {
            try { return new Row(json()); }
            catch (JSONException e) { throw new IllegalStateException("Invalid queue entry"); }
        }

        boolean running() {
            return state == State.QUEUED || state == State.VALIDATING || state == State.RESOLVING
                    || state == State.DOWNLOADING || state == State.PROCESSING || state == State.VERIFYING;
        }

        boolean sameRequest(Row other) throws JSONException {
            if (!source.equals(other.source) || !endpoint.equals(other.endpoint)) return false;
            JSONObject a = new JSONObject(options), b = new JSONObject(other.options);
            if (a.length() != b.length()) return false;
            for (java.util.Iterator<String> keys=a.keys(); keys.hasNext();) {
                String key = keys.next();
                if (!a.get(key).equals(b.opt(key))) return false;
            }
            return true;
        }

        /** Only a still-retryable job needs to retain the supplied public URL. */
        void terminal(State next) {
            state = next;
            source = custom = endpoint = "";
            options = "{}";
            error = "";
            choices = Collections.emptyList();
            selection = -1;
            if (next == State.CANCELLED) {
                uri = null;
                bytes = 0;
                total = -1;
            }
        }

        Row chosen(int index, boolean first) {
            Row row = first ? copy() : new Row();
            row.endpoint = endpoint;
            row.platform = platform;
            row.options = options;
            row.source = source;
            row.custom = custom;
            row.choices = choices;
            row.selection = index;
            row.name = (custom.isEmpty() ? platform : custom) + " · " + (index+1);
            row.state = State.QUEUED;
            return row;
        }
    }

    SaveStore(File directory) {
        this.directory = directory;
        journal = new AtomicFile(new File(directory,"jobs.json"));
    }

    void load() throws IOException, JSONException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
        if (!journal.getBaseFile().exists() && !new File(directory,"jobs.json.bak").exists()) return;
        JSONObject data = new JSONObject(new String(journal.readFully(), StandardCharsets.UTF_8));
        if (data.getInt("schema") != 1) throw new Problem("Update MeeTube to open this queue.");
        String saved = data.getString("endpoint");
        if (!saved.isEmpty()) CobaltProtocol.endpoint(saved);
        Map<String,Row> restored = new LinkedHashMap<>();
        JSONArray entries = data.getJSONArray("jobs");
        if (entries.length() > LIMIT) throw new IOException();
        for (int i=0;i<entries.length();i++) {
            Row row = new Row(entries.getJSONObject(i));
            if (restored.put(row.id,row) != null) throw new IOException();
        }
        rows = restored;
        endpoint = saved;
        wrapped = data.getString("key");
    }

    List<Row> all() { return new ArrayList<>(rows.values()); }
    Row get(String id) { return rows.get(id); }

    void configure(String url, String key) throws IOException, JSONException {
        commit(rows,url,key);
        endpoint = url;
        wrapped = key;
    }

    void update(Row row) throws IOException, JSONException { change(null,Collections.singletonList(row)); }

    void change(String removeId, List<Row> replacements) throws IOException, JSONException {
        Map<String,Row> next = new LinkedHashMap<>(rows);
        if (removeId != null) next.remove(removeId);
        for (Row row : replacements) next.put(row.id,row);
        if (next.size() > LIMIT) throw new Problem("Remove older history entries before adding more.");
        commit(next,endpoint,wrapped);
        rows = next;
    }

    private void commit(Map<String,Row> next, String url, String key) throws IOException, JSONException {
        JSONArray jobs = new JSONArray();
        for (Row row : next.values()) jobs.put(row.json());
        byte[] bytes = new JSONObject().put("schema",1).put("endpoint",url).put("key",key)
                .put("jobs",jobs).toString().getBytes(StandardCharsets.UTF_8);
        FileOutputStream stream = journal.startWrite();
        try {
            stream.write(bytes);
            stream.getFD().sync();
            journal.finishWrite(stream);
        } catch (IOException | RuntimeException failure) {
            journal.failWrite(stream);
            throw failure;
        }
    }
}
