package com.newtube.mobile.ott;

import android.content.Intent;
import android.net.Uri;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** ExternalPlaybackHelper's System App Chooser contract. Untrusted extras never become local paths. */
final class StreamRequest {
    final Uri uri;
    final String title, mime;
    final Map<String,String> headers = new HashMap<>();

    private StreamRequest(Uri uri, String title, String mime) {
        this.uri = uri;
        this.title = title;
        this.mime = mime;
    }

    static StreamRequest read(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return null;
        try {
            Uri uri = intent.getData();
            if (uri == null || uri.toString().length() > 16384 || uri.getUserInfo() != null
                    || uri.getHost() == null || uri.getHost().isEmpty() || !("https".equals(uri.getScheme())
                    || "http".equals(uri.getScheme()))) return null;
            String type = intent.getType();
            String mime = null;
            if ("application/x-mpegURL".equalsIgnoreCase(type)
                    || "application/vnd.apple.mpegurl".equalsIgnoreCase(type)) mime = "application/x-mpegURL";
            else if ("application/dash+xml".equalsIgnoreCase(type)) mime = "application/dash+xml";
            else if (type == null || !type.startsWith("video/")) return null;
            String name = intent.getStringExtra("title");
            if (name == null || name.trim().isEmpty()) name = "Play video";
            StreamRequest request = new StreamRequest(uri,name.substring(0,Math.min(120,name.length())),mime);
            String[] pairs = intent.getStringArrayExtra("headers");
            if (pairs != null && pairs.length <= 128) {
                for (int i=0; i+1<pairs.length; i+=2) request.add(pairs[i],pairs[i+1]);
            }
            request.add("referer",intent.getStringExtra("referer"));
            request.add("user-agent",intent.getStringExtra("user_agent"));
            return request;
        } catch (RuntimeException malformed) { return null; }
    }

    private void add(String key, String value) {
        if (key == null || value == null || value.length() > 2048 || !value.matches("[ -~]+")) return;
        String name = key.toLowerCase(Locale.ROOT);
        if ("user-agent".equals(name) || "referer".equals(name) || "origin".equals(name))
            headers.put(name,value);
    }
}
