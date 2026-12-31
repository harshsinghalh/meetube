package com.newtube.mobile.meesave;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import okhttp3.HttpUrl;

/** Wire types pinned to upstream processing/schema.js and processing/request.js.
 * Only Problem messages may be shown. Transport exceptions may contain signed URLs. */
final class CobaltProtocol {
    static final int MAX_BODY = 1024;
    static final int MAX_CHOICES = 50;

    static final class Problem extends IOException {
        Problem(String message) { super(message); }
    }

    private static final String ADDRESS = "Enter a public HTTPS address without a password.";
    private static final String INSTANCE = "Use the root URL of an approved HTTPS instance.";
    private static final String FORMAT = "The instance returned an unexpected response.";

    static HttpUrl https(String value) throws Problem {
        if (value == null || value.length() > 8192 || value.indexOf('\\') >= 0
                || value.matches(".*[\\p{Cc}\\p{Cf}].*")) throw new Problem(ADDRESS);
        try {
            URI parsed = new URI(value);
            String host = parsed.getHost();
            if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getRawUserInfo() != null
                    || host == null || !host.matches("(?i)[a-z0-9.-]+\\.[a-z]{2,63}")
                    || host.contains("..") || host.startsWith(".")
                    || parsed.getRawAuthority().endsWith(":")) throw new Problem(ADDRESS);
            HttpUrl url = HttpUrl.get(value);
            if (!host.equalsIgnoreCase(url.host()) || url.host().endsWith(".local")
                    || url.host().endsWith(".localhost") || url.host().endsWith(".internal")
                    || url.host().endsWith(".home.arpa")) throw new Problem(ADDRESS);
            return url;
        } catch (IllegalArgumentException | java.net.URISyntaxException ignored) {
            throw new Problem(ADDRESS);
        }
    }

    static HttpUrl endpoint(String value) throws Problem {
        HttpUrl url = https(value);
        String host = url.host();
        if (!url.encodedPath().equals("/") || url.query() != null || url.fragment() != null
                || host.equals("cobalt.tools") || host.endsWith(".cobalt.tools")) throw new Problem(INSTANCE);
        return url;
    }

    /** Never store trackers, account credentials, private share keys or arbitrary query strings. */
    static HttpUrl source(String value) throws Problem {
        HttpUrl url = https(value == null ? null : value.trim());
        String service = CobaltServices.lookup(url.host());
        if (service == null || url.port() != 443) throw new Problem("This link is outside the Cobalt registry.");
        String path = url.encodedPath().toLowerCase(Locale.ROOT);
        if (path.equals("/") || path.matches(".*%(?:0[0-9a-f]|1[0-9a-f]|7f|5c|2f|25).*"))
            throw new Problem("Use the public link to an individual item.");
        StringBuilder decoded = new StringBuilder();
        for (String part : url.pathSegments()) decoded.append('/').append(part);
        path = decoded.toString().toLowerCase(Locale.ROOT);
        if (path.contains("?") || path.contains("#") || path.matches(".*[\\p{Cc}\\p{Cf}].*")
                || path.contains("/private/") || path.contains("/i/bookmarks")
                || ("soundcloud".equals(service) && path.contains("/s-"))
                || ("vimeo".equals(service) && path.matches("/[0-9]+/[^/]+/?"))
                || ("vk".equals(service) && path.matches("/(?:clip|video)-?\\d+_\\d+_.+")))
            throw new Problem("Private links cannot be saved.");
        HttpUrl.Builder clean = url.newBuilder().fragment(null).query(null);
        for (String key : url.queryParameterNames()) {
            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.matches(".*(?:auth|signature|password|private|key|secret|token|cookie|session|signed|expires).*"))
                throw new Problem("Remove private credentials from this link.");
            if ("post_id".equals(key) && "twitter".equals(service)) {
                String id = url.queryParameter(key);
                if (id == null || !id.matches("[0-9]{1,24}") || url.queryParameterValues(key).size() != 1)
                    throw new Problem("Use the public link to an individual item.");
                clean.addQueryParameter(key,id);
            }
            if (("v".equals(key) && ("youtube".equals(service) || "facebook".equals(service)))
                    || ("p".equals(key) && "bilibili".equals(service))) {
                String v = url.queryParameter(key);
                if (v == null || !v.matches("[a-zA-Z0-9_-]{1,100}") || url.queryParameterValues(key).size() != 1)
                    throw new Problem("Use the public link to an individual item.");
                clean.addQueryParameter(key, v);
            }
        }
        return clean.build();
    }

    /** Only same-origin Cobalt capability URLs may be fetched. Reject remote redirects
     * even if an instance ignores alwaysProxy. Never send credentials to the tunnel. */
    static HttpUrl tunnel(HttpUrl api, String raw) throws Problem {
        HttpUrl url = https(raw);
        if (!url.host().equals(api.host()) || url.port() != api.port()
                || !url.encodedPath().equals("/tunnel") || url.fragment() != null
                || url.query() == null || url.query().isEmpty())
            throw new Problem("The instance must proxy media through its own HTTPS tunnel.");
        return url;
    }

    /** Used by the actual OkHttp connection lookup, not a preflight resolving a second time. */
    static boolean publicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isMulticastAddress()) return false;
        byte[] a = address.getAddress();
        int x = a[0] & 255, y = a[1] & 255, z = a[2] & 255;
        if (a.length == 4) {
            return x > 0 && x < 224 && x != 10 && x != 127 && !(x == 100 && y >= 64 && y <= 127)
                    && !(x == 169 && y == 254) && !(x == 172 && y >= 16 && y < 32)
                    && !(x == 192 && (y == 168 || (y == 0 && (z == 0 || z == 2)) || y == 88 && z == 99))
                    && !(x == 198 && (y == 18 || y == 19 || y == 51 && z == 100))
                    && !(x == 203 && y == 0 && z == 113);
        }
        // Only global unicast. Exclude transition, protocol-assignment and documentation ranges.
        return a.length == 16 && (x & 0xe0) == 0x20 && !(x == 0x20 && y == 0x02)
                && !(x == 0x20 && y == 0x01 && (z < 2 || z == 0xd && (a[3] & 255) == 0xb8))
                && !(x == 0x3f && y == 0xff && (z & 0xf0) == 0);
    }

    static JSONObject request(HttpUrl source, JSONObject options) throws Problem {
        JSONObject request = new JSONObject();
        try {
            request.put("url", source.toString()).put("alwaysProxy", true).put("localProcessing", "disabled");
            for (Iterator<String> it = options.keys(); it.hasNext();) {
                String key = it.next();
                Object raw = options.get(key);
                boolean valid = switch (key) {
                    case "audioBitrate" -> oneOf(raw, "320","256","128","96","64","8");
                    case "audioFormat" -> oneOf(raw, "best","mp3","ogg","wav","opus");
                    case "downloadMode" -> oneOf(raw, "auto","audio","mute");
                    case "filenameStyle" -> oneOf(raw, "classic","pretty","basic","nerdy");
                    case "youtubeVideoCodec" -> oneOf(raw, "h264","av1","vp9");
                    case "youtubeVideoContainer" -> oneOf(raw, "auto","mp4","webm","mkv");
                    case "videoQuality" -> oneOf(raw,"max","4320","2160","1440","1080","720","480","360","240","144");
                    case "localProcessing" -> oneOf(raw, "disabled","preferred");
                    case "subtitleLang", "youtubeDubLang" -> raw instanceof String s && s.matches("[a-zA-Z0-9-]{2,8}");
                    case "disableMetadata","allowH265","convertGif","tiktokFullAudio","youtubeHLS","youtubeBetterAudio" ->
                            raw instanceof Boolean;
                    case "alwaysProxy" -> Boolean.TRUE.equals(raw);
                    default -> false;
                };
                if (!valid) throw new Problem("Unsupported extraction option.");
                request.put(key,raw);
            }
            if (request.toString().getBytes(StandardCharsets.UTF_8).length > MAX_BODY)
                throw new Problem("Shorten this link or choose fewer options.");
            return request;
        } catch (JSONException e) {
            throw new Problem("Invalid extraction options.");
        }
    }

    static boolean oneOf(Object value, String... allowed) {
        return value instanceof String && Arrays.asList(allowed).contains(value);
    }

    static final class Health {
        final String version;
        final Set<String> services = new HashSet<>();
        Health(JSONObject root) throws JSONException, Problem {
            JSONObject cobalt = root.getJSONObject("cobalt");
            version = cobalt.getString("version");
            if (!version.matches("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?(?:[-+][a-zA-Z0-9.-]{1,32})?"))
                throw new Problem(FORMAT);
            JSONArray list = cobalt.getJSONArray("services");
            for (int i=0;i<list.length();i++) services.add(list.getString(i));
        }
    }

    static final class Item {
        final String type, filename;
        final HttpUrl url;
        Item(String type, String filename, HttpUrl url) {
            this.type = type;
            this.filename = filename;
            this.url = url;
        }
    }

    static final class Plan {
        final List<Item> media = new ArrayList<>();
        boolean picker;
        String processing;
        List<String> labels() {
            List<String> labels = new ArrayList<>();
            for (Item item : media) labels.add(item.type);
            return Collections.unmodifiableList(labels);
        }
    }

    static Plan response(HttpUrl api, JSONObject json) throws Problem, JSONException {
        Plan plan = new Plan();
        switch (json.getString("status")) {
            case "error" -> throw error(0, json.optJSONObject("error"));
            case "redirect", "tunnel" -> plan.media.add(
                    new Item("media", json.optString("filename",""), tunnel(api, json.getString("url"))));
            case "picker" -> {
                plan.picker = true;
                JSONArray items = json.getJSONArray("picker");
                if (items.length() == 0 || items.length() > MAX_CHOICES) throw new Problem(FORMAT);
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.getJSONObject(i);
                    String type = item.getString("type");
                    if (!oneOf(type,"photo","video","gif")) throw new Problem(FORMAT);
                    plan.media.add(new Item(type,"",tunnel(api,item.getString("url"))));
                }
                if (json.has("audio") && !json.isNull("audio"))
                    plan.media.add(new Item("audio",json.optString("audioFilename",""),tunnel(api,json.getString("audio"))));
            }
            case "local-processing" -> {
                String type = json.getString("type");
                JSONObject output = json.getJSONObject("output");
                JSONArray parts = json.getJSONArray("tunnel");
                if (oneOf(type,"merge","remux","mute") && !json.optBoolean("isHLS")
                        && "video/mp4".equals(output.optString("type")) && !output.optBoolean("subtitles")
                        && !output.has("metadata") && parts.length() == ("merge".equals(type) ? 2 : 1)) {
                    plan.processing = type;
                    for (int i=0;i<parts.length();i++) plan.media.add(
                            new Item("media",output.getString("filename"),tunnel(api,parts.getString(i))));
                } else plan.processing = "server";
            }
            default -> throw new Problem(FORMAT);
        }
        return plan;
    }

    static Problem error(int http, JSONObject detail) {
        String code = detail == null ? "" : detail.optString("code","");
        if (http == 401 || http == 403 || code.contains(".auth."))
            return new Problem("Access denied. Check the instance API key and permissions.");
        if (http == 429 || code.contains("rate")) return new Problem("Rate limited. Wait before trying again.");
        if (code.contains(".link.")) return new Problem("The instance could not recognize this link.");
        if (code.contains(".duration")) return new Problem("This item exceeds the instance duration limit.");
        if (http >= 500) return new Problem("Instance unavailable. Try again later.");
        return new Problem("The instance could not provide this media.");
    }

    private CobaltProtocol() {}
}
