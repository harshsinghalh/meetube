package inc.fun.joyride.skydive;

import inc.fun.joyride.ChatCredentials;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.LongSupplier;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;


/** A single fresh, typed session. Neither the peer nor a tool can supply a URL,
 * headers, model, credentials or a session to resume. */
final class SkydiveSignaling implements AutoCloseable {
    static final class InvalidAnswer extends IOException {}
    record Answer(String id, String sdp, String type) {}
    // Report this Android host accurately. Never retry with another platform.
    interface Login { ChatCredentials current(int remainingMs) throws Exception; }

    static void authorize(HttpsURLConnection request, ChatCredentials credentials) throws IOException {
        if (credentials.getToken().isBlank()) throw new IOException("Sign-in required");
        request.setRequestProperty("Authorization", "Bearer " + credentials.getToken());
        if (credentials.getAccountId() != null)
            request.setRequestProperty("ChatGPT-Account-Id", credentials.getAccountId());
    }
    static final class Status extends IOException {
        final int code;
        final String category;
        // Only normalized protocol constants leave the bounded error reader.
        String validation = "";
        String field = "";
        Status(int code, InputStream detail) {
            this.code = code;
            this.category = category(code, detail);
        }

        boolean accessDenied() {
            return code == 403 || ("entitlement".equals(category));
        }

        boolean usageLimited() {
            return "usage_limit".equals(category);
        }

        private static String known(Object value) {
            if (!(value instanceof String id)) return "unknown";
            return switch (id) {
                case "usage_limit_reached" -> "usage_limit";
                case "rate_limit_exceeded" -> "throttle";
                case "unsupported_platform", "platform_not_supported" -> "platform";
                case "permission_denied", "access_denied", "forbidden", "not_entitled",
                        "skydive_not_enabled", "skydive_access_required" -> "entitlement";
                case "invalid_token", "unauthorized", "invalid_access_token", "authentication_error" -> "authentication";
                case "invalid_sdp" -> "transport";
                default -> "unknown";
            };
        }

        // Never interpret keywords in free text or echoed JSON as a policy
        // decision. Keep these identifiers aligned with session.mjs.
        private String category(int code, InputStream detail) {
            if (code == 401) return "authentication";
            if (code == 403) return "forbidden";
            if (code != 400 && code != 429 && code != 422) return "unknown";
            if (detail == null) return "unknown";
            try (detail) {
                byte[] bytes = detail.readNBytes(8193);
                if (bytes.length > 8192) return "unknown";
                String body = new String(bytes, StandardCharsets.UTF_8).trim();
                if (!body.startsWith("{")) {
                    // Only exact provider codes. Never match arbitrary sentences.
                    return code == 400 && "entitlement".equals(known(body)) ? "entitlement" : "unknown";
                }
                if (!shallow(body)) return "unknown";
                JSONTokener reader = new JSONTokener(body);
                JSONObject object = new JSONObject(reader);
                if (reader.nextClean() != 0) return "unknown";
                JSONObject error = object.has("error") ? object.optJSONObject("error") : object;
                if (error == null) return "unknown";
                String name = known(error.opt("code"));
                if ("unknown".equals(name)) name = known(error.opt("type"));
                if (code == 429 && !"usage_limit".equals(name)) return "throttle";
                if (!"unknown".equals(name)) return name;
                if (error.opt("code") instanceof String reason && switch (reason) {
                    case "missing_required_parameter", "unknown_parameter", "invalid_value", "invalid_parameter" -> true;
                    default -> false;
                }) {
                    String param = error.opt("param") instanceof String path ? path : "";
                    String key = param.startsWith("session.") ? param.substring(8) : param;
                    if (key.startsWith("computer.")) key = key.substring(9);
                    if (key.indexOf('.') >= 0) key = key.substring(0, key.indexOf('.'));
                    validation = reason;
                    field = switch (key) {
                        case "session", "type", "input", "computer", "platform", "timing", "keyboard",
                             "previews", "reasoning_effort", "command_extensions", "drawing",
                             "transport", "sdp", "dcid" -> key;
                        default -> "other";
                    };
                    if ("invalid_value".equals(reason) && "platform".equals(field)) return "platform";
                    if ("transport".equals(param) || "transport.sdp".equals(param) ||
                        "transport.type".equals(param) || "transport.dcid".equals(param)) return "transport";
                    return "schema";
                }
            } catch (JSONException | IOException ignored) {
                // Only a well-formed, bounded error can supply a category.
            }
            return "unknown";
        }
    }

    // Bound nesting before passing untrusted JSON to the recursive Android reader.
    private static boolean shallow(String value) {
        int depth = 0;
        boolean string = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (string && c == 92) { i++; continue; }
            if (c == '"') string = !string;
            else if (!string && (c == '{' || c == '[')) {
                if (++depth > 32) return false;
            } else if (!string && (c == '}' || c == ']')) {
                if (--depth < 0) return false;
            } else if (!string && (c == 39 || c == '/' || c == '#')) return false;
        }
        return depth == 0 && !string;
    }

    private final Login login;
    private final LongSupplier clock;
    private final int budget;
    private final java.util.concurrent.Executor cleanup;
    private volatile boolean closed;
    private volatile int httpStatus;
    int httpStatus() { return httpStatus; }
    private volatile HttpsURLConnection pending;

    SkydiveSignaling(Login login, LongSupplier clock, int budget, java.util.concurrent.Executor cleanup) {
        this.cleanup = cleanup;
        this.login = login;
        this.clock = clock;
        this.budget = budget;
    }

    static JSONObject offer(String sdp) throws Exception {
        return offer(sdp, false);
    }

    static JSONObject offer(String sdp, boolean ink) throws Exception {
        return offer(sdp, ink, false);
    }

    static JSONObject offer(String sdp, boolean ink, boolean basic) throws Exception {
        // The foreground overlay renders annotations in both input modes.
        var drawing = new JSONArray();
        if (ink) {
            drawing.put("ink");
            drawing.put("annotations.clear");
        }
        JSONObject computer = new JSONObject().put("platform", "android")
            .put("reasoning_effort", "low").put("command_extensions", new JSONArray().put("hangup"))
            .put("timing", new JSONObject().put("sleep_mode", "relative")
                .put("client_monotonic", true).put("client_action_freshness", true))
            .put("keyboard", new JSONObject().put("keys", new JSONArray())
                .put("symbolic_hotkeys", new JSONArray()))
            .put("drawing", new JSONObject().put("supported", drawing))
            .put("previews", new JSONArray());
        // Optional capability negotiation differs across service versions.
        // Basic mode is a user choice, never an automatic retry. Always retain
        // the Android platform, transport binding and input freshness policy.
        if (basic) {
            for (String key : new String[] {"reasoning_effort", "command_extensions", "keyboard", "drawing", "previews"})
                computer.remove(key);
        }
        return new JSONObject()
            .put("session", new JSONObject().put("type", "skydive").put("computer", computer).put("input", new JSONArray()))
            .put("transport", new JSONObject().put("type", "webrtc").put("dcid", 0).put("sdp", sdp));
    }

    static Answer parse(JSONObject body) throws Exception {
        JSONObject session = body.getJSONObject("session"), transport = body.getJSONObject("transport");
        if (!"webrtc".equals(transport.opt("type")) || (transport.has("dcid") && !Integer.valueOf(0).equals(transport.opt("dcid")))
                || !(session.opt("id") instanceof String id) || id.isBlank() || id.length() > 256
                || !(transport.opt("sdp") instanceof String sdp) || !sdp.startsWith("v=0"))
            throw new IOException("Invalid Skydive answer");
        // The service's session identifier is needed only by the peer.
        return new Answer(id, sdp, "skydive");
    }

    private int remaining(long deadline) throws IOException {
        long ms = deadline - clock.getAsLong();
        if (closed || ms <= 0) throw new IOException("Skydive ended");
        return (int) ms;
    }

    public Answer answer(String sdp, boolean ink, boolean basic) throws Exception {
        long deadline = clock.getAsLong() + budget;
        byte[] body = offer(sdp, ink, basic).toString().getBytes(StandardCharsets.UTF_8);
        ChatCredentials credential = login.current(remaining(deadline));
        HttpsURLConnection request = (HttpsURLConnection) new URL("https://chatgpt.com/realtime/sd").openConnection();
        pending = request;
        try {
            request.setInstanceFollowRedirects(false);
            request.setUseCaches(false);
            request.setConnectTimeout(remaining(deadline));
            request.setReadTimeout(remaining(deadline));
            request.setRequestMethod("POST");
            request.setDoOutput(true);
            request.setFixedLengthStreamingMode(body.length);
            request.setRequestProperty("User-Agent", "Joyride-Android/1");
            request.setRequestProperty("Content-Type", "application/json");
            authorize(request, credential);
            remaining(deadline);
            try (var out = request.getOutputStream()) {
                remaining(deadline);
                out.write(body);
            }
            request.setReadTimeout(remaining(deadline));
            int status = request.getResponseCode();
            httpStatus = status;
            if (status / 100 != 2) throw new Status(status, status == 400 || status == 422 || status == 429 ? request.getErrorStream() : null);
            try (var in = request.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                while (true) {
                    request.setReadTimeout(remaining(deadline));
                    int n = in.read(chunk);
                    if (n < 0) break;
                    if (bytes.size() + n > 131072) throw new InvalidAnswer();
                    bytes.write(chunk, 0, n);
                }
                String response = bytes.toString("UTF-8");
                if (!shallow(response)) throw new InvalidAnswer();
                try {
                    JSONTokener reader = new JSONTokener(response);
                    Answer answer = parse(new JSONObject(reader));
                    if (reader.nextClean() != 0) throw new InvalidAnswer();
                    return answer;
                } catch (Exception invalid) {
                    throw new InvalidAnswer();
                }
            }
        } finally {
            pending = null;
            request.disconnect();
        }
    }

    @Override public void close() {
        closed = true;
        HttpsURLConnection request = pending;
        if (request != null) {
            // Revocation is synchronous. Disconnect can block, including
            // when the caller is the assistant-off observer on the UI thread.
            try { cleanup.execute(request::disconnect); }
            catch (java.util.concurrent.RejectedExecutionException busy) {
                // The exchange is bounded and always disconnects in finally.
            }
        }
    }
}
