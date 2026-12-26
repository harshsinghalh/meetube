package com.euthopiar

import com.euthopiar.ui.player.PlaybackLanguageOptions
import com.euthopiar.ui.player.ServerHealthCategory
import com.euthopiar.ui.player.ServerSourceOption
import java.util.Locale

/** One immutable snapshot per item. Row taps affect the current item, pins affect future items. */
data class PlaybackPins(
    val audio: String = "en",
    val caption: String = "en",
    val server: String = ""
) {
    companion object {
        private val whitespace = Regex("""\s+""")
        private val displayName = Regex("""[\p{L}\p{M}\p{N} ._+()'&›-]{1,100}""")
        private val generic = Regex(
            """(?:auto|default|unknown|offline_cache|source\s*\d*|\d{3,4}p?|[248]k|(?:f|u)?hd)""",
            RegexOption.IGNORE_CASE
        )
        private val qualitySuffix = Regex(
            """(?:\s+|\s*[·|(-]\s*)(?:\d{3,4}p|[248]k|(?:f|u)?hd)\)?$""", RegexOption.IGNORE_CASE
        )
        private val supportedCodes by lazy { Locale.getISOLanguages().toSet() }

        /** Only explicit metadata can identify a pin. Never persist URLs, volatile IDs or list positions. */
        fun serverKey(server: ServerSourceOption): String? {
            if (server.isCloudStream || server.id == "offline_cache") return null
            fun clean(name: String): String = whitespace.replace(name.trim(), " ")
                .replace(qualitySuffix, "").trim()
            val primary = clean(server.primaryServer?.takeIf { it.isNotBlank() } ?: server.serverName)
            if (generic.matches(primary) || !displayName.matches(primary)) return null
            val sub = clean(server.subServer.orEmpty())
            val key = if (sub.isBlank() || sub.equals(primary, true) || generic.matches(sub)) {
                primary
            } else "$primary › $sub"
            return key.takeIf(::validServerKey)
        }

        fun validServerKey(key: String) = key.isNotBlank() && displayName.matches(key) && !generic.matches(key) &&
            !key.startsWith("http", true) && !key.contains("https", true)

        fun serverLabel(value: String): String = value.takeIf(::validServerKey) ?: "Automatic"

        fun language(language: String?, label: String?): String? {
            for (value in listOfNotNull(language, label)) {
                val name = value.trim().lowercase()
                val base = name.substringBefore('-').substringBefore('_').substringBefore('(')
                    .substringBefore('[').substringBefore('#').substringBefore('·').trim()
                if (base.isEmpty() || base == "und" || base == "auto" || base == "off") continue
                PlaybackLanguageOptions.pinLanguageCode(name)?.let { return it }
                PlaybackLanguageOptions.pinLanguageCode(base)?.let { return it }
                if (base in supportedCodes) return base
            }
            return null
        }
    }

    fun matches(option: ServerSourceOption): Boolean = server.isNotEmpty() &&
        option.healthCategory != ServerHealthCategory.UNWATCHABLE &&
        server.equals(serverKey(option), ignoreCase = true)

    /** Respect failover before prioritising a server. Keep the regular audio and quality score within it. */
    fun pool(servers: List<ServerSourceOption>, failed: Set<String>): List<ServerSourceOption> {
        val eligible = servers.filter { !it.isCloudStream && it.id !in failed }
        val healthy = eligible.filter { it.healthCategory != ServerHealthCategory.UNWATCHABLE }
        if (server.isNotEmpty()) healthy.filter(::matches).takeIf { it.isNotEmpty() }?.let { return it }
        return healthy.ifEmpty { eligible }
    }

    fun shouldUpgrade(
        current: ServerSourceOption, next: ServerSourceOption, frameRendered: Boolean, higherScore: Boolean
    ): Boolean {
        if (server.isEmpty()) return higherScore
        val currentPinned = matches(current)
        val nextPinned = matches(next)
        // A late response must not interrupt a working fallback after the first frame.
        if (currentPinned != nextPinned) return nextPinned && !frameRendered
        return higherScore
    }
}

internal enum class PinKind { AUDIO, CAPTION, SERVER }
