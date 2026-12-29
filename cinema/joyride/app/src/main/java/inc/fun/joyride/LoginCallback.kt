package inc.`fun`.joyride

import java.net.URLDecoder

/** Parse only the browser request line from the loopback listener. Ignore unrelated
 * requests without ending sign-in. The result is a code, "" for an explicit error
 * matching this flow, or null to keep waiting. Never log the request or response. */
internal object LoginCallback {
    private const val PREFIX = "GET /auth/callback?"

    fun parse(line: String, expectedState: String): String? {
        if (expectedState.isEmpty() || line.length >= 16384 || !line.startsWith(PREFIX)) return null
        val request = line.removeSuffix("\r")
        val end = request.indexOf(' ', PREFIX.length)
        if (end == -1 || (request.substring(end) != " HTTP/1.1" && request.substring(end) != " HTTP/1.0")) return null
        val query = request.substring(PREFIX.length, end)
        if (query.any { it !in '!'..'~' || it == '#' }) return null
        val fields = query.split('&', limit = 33)
        if (fields.size > 32) return null
        val params = mutableMapOf<String, String>()
        try {
            for (field in fields) {
                val eq = field.indexOf('=')
                if (eq <= 0) return null
                val key = URLDecoder.decode(field.substring(0, eq), "UTF-8")
                val value = URLDecoder.decode(field.substring(eq + 1), "UTF-8")
                // Decode before checking duplicates. Extra fields such as scope
                // are allowed, but may never override a field already received.
                if (params.put(key, value) != null) return null
            }
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (params["state"] != expectedState) return null
        if (params.containsKey("iss") && params["iss"] != "https://auth.openai.com") return null
        val code = params["code"]
        if (params.containsKey("error")) return if (code == null && !params["error"].isNullOrBlank()) "" else null
        return code?.takeIf { it.isNotEmpty() && it.all { c -> c in '!'..'~' } }
    }
}
