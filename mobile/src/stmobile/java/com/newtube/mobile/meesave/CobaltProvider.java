package com.newtube.mobile.meesave;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static com.newtube.mobile.meesave.CobaltProtocol.*;

/** Isolated from YouTube's cookies, proxy configuration, interceptors and credentials. */
final class CobaltProvider implements DownloadProvider {
    static final long MAX_BYTES = 4L * 1024 * 1024 * 1024;
    static final long RESERVE = 64L * 1024 * 1024;
    private static final int MAX_JSON = 256 * 1024;
    private static final MediaType JSON = MediaType.get("application/json");
    private static final class Client {
        static final OkHttpClient HTTPS = new OkHttpClient.Builder()
                .dns(host -> publicOnly(Dns.SYSTEM.lookup(host)))
                .proxy(Proxy.NO_PROXY)
                .retryOnConnectionFailure(false)
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(40, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build();
    }

    static List<InetAddress> publicOnly(List<InetAddress> addresses) throws UnknownHostException {
        for (InetAddress address : addresses)
            if (!publicAddress(address)) throw new UnknownHostException("Private network");
        if (addresses.isEmpty()) throw new UnknownHostException("No addresses");
        return addresses;
    }

    static final class Expired extends IOException {}
    private final HttpUrl api;
    private final String authorization;
    private final Call.Factory client;
    private volatile boolean stopped;
    private volatile Call active;

    CobaltProvider(HttpUrl api, String authorization) {
        this(api, authorization, Client.HTTPS);
    }

    CobaltProvider(HttpUrl api, String authorization, Call.Factory client) {
        this.api = api;
        this.authorization = authorization;
        this.client = client;
    }

    @Override public void cancel() {
        stopped = true;
        Call call = active;
        if (call != null) call.cancel();
    }

    private Response open(Request request, long seconds) throws IOException {
        Call call = client.newCall(request);
        active = call;
        if (stopped) {
            call.cancel();
            throw new InterruptedIOException();
        }
        call.timeout().timeout(seconds, TimeUnit.SECONDS);
        return call.execute();
    }

    @Override public Health capabilities() throws IOException, JSONException {
        return new Health(json(null));
    }

    @Override public Plan resolve(JSONObject payload) throws IOException, JSONException {
        return response(api, json(payload));
    }

    private JSONObject json(JSONObject payload) throws IOException, JSONException {
        Request.Builder request = new Request.Builder().url(api).header("Accept","application/json");
        if (payload != null) {
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BODY) throw new Problem("Shorten this link or choose fewer options.");
            request.post(RequestBody.create(bytes, JSON));
            if (!authorization.isEmpty()) request.header("Authorization", authorization);
        }
        try (Response reply = open(request.build(), payload == null ? 15 : 45)) {
            if (reply.code() != 200 && reply.code() != 400) throw error(reply.code(), null);
            ResponseBody body = reply.body();
            if (body == null || body.contentType() == null || !"json".equals(body.contentType().subtype())
                    || body.contentLength() > MAX_JSON) throw new Problem("Invalid instance response.");
            try (InputStream stream = body.byteStream()) {
                JSONObject result = readJson(stream);
                if (reply.code() == 400) throw error(400, result.optJSONObject("error"));
                return result;
            }
        } finally { active = null; }
    }

    static JSONObject readJson(InputStream stream) throws IOException, JSONException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = stream.read(buffer)) != -1;) {
            if (data.size()+n > MAX_JSON) throw new Problem("The instance response is too large.");
            data.write(buffer,0,n);
        }
        String text = data.toString("UTF-8");
        // Android's JSONTokener also accepts comments and single quotes. Constrain
        // nesting with a strict streaming reader before handing it to the tree API.
        try (android.util.JsonReader reader = new android.util.JsonReader(new java.io.StringReader(text))) {
            int depth = 0;
            while (true) {
                switch (reader.peek()) {
                    case BEGIN_OBJECT -> { reader.beginObject(); depth++; }
                    case BEGIN_ARRAY -> { reader.beginArray(); depth++; }
                    case END_OBJECT -> { reader.endObject(); depth--; }
                    case END_ARRAY -> { reader.endArray(); depth--; }
                    case NAME -> reader.nextName();
                    case END_DOCUMENT -> { return new JSONObject(text); }
                    default -> reader.skipValue();
                }
                if (depth > 12) throw new Problem("Invalid instance response.");
            }
        }
    }

    @Override public void fetch(HttpUrl url, File dest, Progress progress) throws IOException {
        tunnel(api,url.toString());
        File marker = new File(dest.getPath()+".etag");
        String etag = resumeTag(dest,marker,url);
        long offset = etag == null ? 0 : dest.length();
        Request.Builder request = new Request.Builder().url(url).header("Accept-Encoding","identity");
        if (etag != null) request.header("Range","bytes="+offset+"-").header("If-Range",etag);
        try (Response reply = open(request.build(), 45*60)) {
            int code = reply.code();
            if (code == 401 || code == 403 || code == 404 || code == 410) throw new Expired();
            if (code == 416 && etag != null) {
                discard(marker);
                throw new Problem("The partial file expired. Retry to restart.");
            }
            if (code != 200 && code != 206) throw error(code,null);
            ResponseBody body = reply.body();
            if (body == null || !"identity".equalsIgnoreCase(reply.header("Content-Encoding","identity")))
                throw new Problem("Unsupported media transport.");
            MediaType mime = body.contentType();
            if (mime != null && !oneOf(mime.type(), "audio","image","video")
                    && !oneOf(mime.subtype(),"octet-stream","ogg","mp4","x-matroska"))
                throw new Problem("The instance did not return media.");
            long size = body.contentLength();
            String current = reply.header("ETag");
            if (code == 206) {
                if (!canAppend(offset, size, etag, current, reply.header("Content-Range"))) {
                    discard(marker);
                    throw new Problem("The partial file changed. Retry to restart.");
                }
            } else {
                if (reply.header("Content-Range") != null) throw new Problem("Invalid transfer length.");
                offset = 0;
                discard(marker);
            }
            long total = size < 0 ? -1 : size + offset;
            if (size > MAX_BYTES || total > MAX_BYTES || size == 0) throw new Problem("Invalid file size (4 GB limit).");
            space(dest, Math.max(0,size));
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(dest,offset > 0)) {
                if (offset == 0 && strong(current) && "bytes".equalsIgnoreCase(reply.header("Accept-Ranges")))
                    writeTag(marker,url,current);
                byte[] data = new byte[64*1024];
                long count = offset;
                long nextFreeCheck = count + 4*1024*1024;
                for (int n; (n = in.read(data)) != -1;) {
                    progress.check();
                    count += n;
                    if (count > MAX_BYTES || (total >= 0 && count > total))
                        throw new Problem("Transfer exceeded its limit.");
                    if (count >= nextFreeCheck) {
                        space(dest,0);
                        nextFreeCheck = count + 4*1024*1024;
                    }
                    out.write(data,0,n);
                    progress.bytes(count,total);
                }
                if (count == 0 || (total >= 0 && count != total)) throw new Problem("Transfer interrupted.");
                out.getFD().sync();
            }
            discard(marker);
        } finally { active = null; }
    }

    static void space(File destination, long required) throws Problem {
        File parent = destination.getParentFile();
        if (parent == null || parent.getUsableSpace() < required+RESERVE)
            throw new Problem("Not enough free storage. Free space and retry.");
    }

    static boolean strong(String tag) {
        return tag != null && tag.matches("\"[!#-~]{1,128}\"");
    }

    static boolean canAppend(long offset, long size, String prior, String current, String contentRange) {
        if (offset <= 0 || size <= 0 || size > MAX_BYTES || offset > MAX_BYTES - size
                || !strong(prior) || !prior.equals(current)) return false;
        long end = size + offset;
        return ("bytes "+offset+"-"+(end-1)+"/"+end).equals(contentRange);
    }

    private static byte[] urlDigest(HttpUrl url) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(url.toString().getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static String resumeTag(File dest, File marker, HttpUrl url) {
        if (!dest.isFile() || !marker.isFile() || dest.length() <= 0 || dest.length() >= MAX_BYTES) return null;
        try (DataInputStream in = new DataInputStream(new FileInputStream(marker))) {
            byte[] digest = new byte[32];
            in.readFully(digest);
            String tag = in.readUTF();
            if (strong(tag) && MessageDigest.isEqual(digest,urlDigest(url))) return tag;
        } catch (IOException ignored) {
            // Incomplete sidecar. Never append on uncertainty.
        }
        return null;
    }

    private static void writeTag(File marker, HttpUrl url, String tag) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(marker))) {
            out.write(urlDigest(url));
            out.writeUTF(tag);
        }
    }

    private static void discard(File file) throws IOException {
        if (file.exists() && !file.delete()) throw new IOException("Failed to clear transfer metadata");
    }
}
