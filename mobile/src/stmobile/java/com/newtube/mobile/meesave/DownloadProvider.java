package com.newtube.mobile.meesave;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;

import okhttp3.HttpUrl;

/** One cancellable provider session per job. The existing YouTube provider
 * keeps its own authenticated queue and is never an implicit fallback. */
interface DownloadProvider {
    CobaltProtocol.Health capabilities() throws IOException, JSONException;
    CobaltProtocol.Plan resolve(JSONObject request) throws IOException, JSONException;
    void fetch(HttpUrl url, File destination, Progress progress) throws IOException;
    void cancel();
    interface Progress {
        void check() throws IOException;
        void bytes(long bytes, long total) throws IOException;
    }
}
