package com.euthopiar

import java.util.Locale
import java.nio.ByteBuffer
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

internal enum class Reachability { CHECKED, REJECTED, UNCERTAIN }

internal data class Evidence(
    val result: Reachability,
    val languages: List<String> = emptyList(),
    val seekable: Boolean? = null,
    val elapsedMs: Long = 0,
    val child: String? = null,
)

internal object MediaEvidence {
    val unknown = Evidence(Reachability.UNCERTAIN)
    val rejected = Evidence(Reachability.REJECTED)

    // ISO 639-1/2 language codes including bibliographic aliases. Avoid loading ICU
    // dictionaries from a video-frame callback and persist no translated display names.
    private val languages by lazy {
        val pairs = listOf(
            "aaaar ababk afafr akaka amamh arara anarg asasm avava aeave ayaym azaze babak bmbam bebel bnben",
            "bhbih bibis bobod botib bsbos brbre bgbul cacat csces cscze chcha ceche cuchu cvchv kwcor cocos",
            "crcre cycym cywel dadan dedeu deger dvdiv dzdzo elell elgre eneng eoepo etest eueus eubaq eeewe",
            "fofao fafas faper fjfij fifin frfra frfre fyfry ffful gdgla gagle glglg gvglv gngrn guguj hthat",
            "hahau heheb hzher hihin hohmo hrhrv huhun hyhye hyarm igibo ioido iiiii iuiku ieile iaina idind",
            "ikipk isisl isice itita jvjav jajpn klkal knkan kskas kakat kageo krkau kkkaz kmkhm kikik rwkin",
            "kykir kvkom kgkon kokor kjkua kukur lolao lalat lvlav lilim lnlin ltlit lbltz lulub lglug mhmah",
            "mlmal mrmar mkmkd mkmac mgmlg mtmlt mnmon mimri mimao msmsa msmay mymya mybur nanau nvnav nrnbl",
            "ndnde ngndo nenep nlnld nldut nnnno nbnob nonor nynya ococi ojoji orori omorm ososs papan pipli",
            "plpol ptpor pspus quque rmroh roron rorum rnrun rurus sgsag sasan sisin skslk skslo slslv sesme",
            "smsmo snsna sdsnd sosom stsot esspa sqsqi sqalb scsrd srsrp ssssw susun swswa svswe tytah tatam",
            "tttat tetel tgtgk tltgl ththa titir toton tntsn tstso tktuk trtur twtwi uguig ukukr ururd uzuzb",
            "veven vivie vovol wawln wowol xhxho yiyid yoyor zazha zhzho zhchi zuzul",
        )
        buildMap {
            for (row in pairs) for (pair in row.split(' ')) {
                val code = pair.take(2)
                put(code, code)
                put(pair.drop(2), code)
            }
        }
    }

    fun language(value: String?): String? =
        value?.substringBefore('-')?.substringBefore('_')?.lowercase(Locale.ROOT)?.let(languages::get)

    private val attr = Regex("""(?:^|,)\s*([A-Z0-9-]+)\s*=\s*(?:"([^"]*)"|([^,]+))""")

    private fun playlist(text: String): Evidence {
        val audio = mutableListOf<Pair<String, String>>()
        val referencedAudio = mutableSetOf<String>()
        var awaitingStream = false
        var child: String? = null
        var media = false
        var selected = false
        for (line in text.lineSequence().map(String::trim)) {
            if (line.length > 8192 || line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA:") || line.startsWith("#EXT-X-STREAM-INF:") -> {
                    val attributes = attr.findAll(line.substringAfter(':')).associate {
                        it.groupValues[1] to it.groupValues[2].ifEmpty { it.groupValues[3].trim() }
                    }
                    if (line.startsWith("#EXT-X-STREAM-INF:")) {
                        attributes["AUDIO"]?.let { referencedAudio.add(it) }
                        awaitingStream = true
                    } else if (attributes["TYPE"] == "AUDIO") {
                        val group = attributes["GROUP-ID"] ?: continue
                        val lang = language(attributes["LANGUAGE"]) ?: continue
                        audio.add(group to lang)
                    }
                }
                line.startsWith("#EXTINF:") -> media = true
                !line.startsWith("#") && (media || awaitingStream) -> {
                    if (!selected) {
                        if (awaitingStream) child = line
                        selected = true
                    }
                    awaitingStream = false
                    media = false
                }
            }
        }
        if (!selected) return unknown
        val tracks = audio.filter { it.first in referencedAudio }.map { it.second }.distinct()
        return Evidence(Reachability.CHECKED, tracks, true, child = child)
    }

    private fun dash(text: String): Evidence {
        // Never resolve remote entities, manifests are untrusted network data.
        if (text.contains("<!", ignoreCase = true) && (text.contains("<!DOCTYPE", true) ||
            text.contains("<!ENTITY", true))) return rejected
        return try {
            var valid = false
            var representation = false
            var audio = false
            var groupLanguage: String? = null
            val tracks = mutableSetOf<String>()
            val reader = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().xmlReader
            reader.setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entity") }
            reader.contentHandler = object : DefaultHandler() {
                override fun startElement(uri: String, local: String, qName: String, attrs: Attributes) {
                    val isAudio = attrs.getValue("contentType") == "audio" ||
                        attrs.getValue("mimeType")?.startsWith("audio/") == true
                    when (local) {
                        "MPD" -> valid = true
                        "AdaptationSet" -> {
                            audio = isAudio
                            groupLanguage = language(attrs.getValue("lang"))
                        }
                        "Representation" -> {
                            representation = true
                            if (isAudio || audio) {
                                (language(attrs.getValue("lang")) ?: groupLanguage)?.let { tracks.add(it) }
                            }
                        }
                    }
                }
                override fun endElement(uri: String, local: String, qName: String) {
                    if (local == "AdaptationSet") {
                        audio = false
                        groupLanguage = null
                    }
                }
            }
            reader.parse(InputSource(StringReader(text)))
            if (valid && representation) Evidence(Reachability.CHECKED, tracks.toList(), true) else unknown
        } catch (_: Exception) {
            unknown
        }
    }

    // Only trust mdhd language when its own media box contains an audio track.
    private fun mp4Audio(bytes: ByteArray): List<String> {
        val result = mutableSetOf<String>()
        val data = ByteBuffer.wrap(bytes)
        fun boxes(start: Int, end: Int, depth: Int) {
            var pos = start
            var audio = false
            var code: String? = null
            while (pos <= end - 8) {
                val size = data.getInt(pos)
                if (size < 8) break
                val type = data.getInt(pos + 4)
                val next = pos + size.coerceAtMost(end - pos)
                if ((depth == 0 && type == 0x6d6f6f76) || (depth == 1 && type == 0x7472616b) ||
                    (depth == 2 && type == 0x6d646961)) boxes(pos + 8, next, depth + 1)
                if (depth == 3 && type == 0x68646c72 && next - pos >= 20) {
                    audio = data.getInt(pos + 16) == 0x736f756e
                }
                if (depth == 3 && type == 0x6d646864 && next - pos > 8) {
                    val offset = pos + if (bytes[pos + 8].toInt() == 1) 40 else 28
                    if (offset <= next - 2) {
                        val bits = data.getShort(offset).toInt()
                        code = language(listOf(10, 5, 0).map { (96 + ((bits shr it) and 31)).toChar() }.joinToString(""))
                    }
                }
                pos = next
            }
            if (audio) code?.let { result.add(it) }
        }
        boxes(0, bytes.size, 0)
        return result.toList()
    }

    // Traverse only Segment > Tracks > TrackEntry. Ignore Language in tags or subtitle tracks.
    // VINT sizes may be unknown or larger than the 64 KiB range. No untrusted size is allocated.
    private fun matroskaAudio(data: ByteArray): List<String> {
        val tracks = mutableSetOf<String>()
        fun vintSize(pos: Int): Int = Integer.numberOfLeadingZeros(data[pos].toInt() and 255) - 23
        fun value(pos: Int, length: Int, size: Boolean): Long {
            val mask = if (size) 255 shr length else 255
            var result = (data[pos].toInt() and mask).toLong()
            for (i in 1 until length) result = (result shl 8) or (data[pos + i].toLong() and 255)
            return result
        }
        fun walk(from: Int, limit: Int, level: Int) {
            var pos = from
            var audio = false
            var legacy: String? = null
            var bcp47: String? = null
            while (pos < limit) {
                val idBytes = vintSize(pos)
                if (idBytes > 4 || pos + idBytes >= limit) break
                val id = value(pos, idBytes, false).toInt()
                pos += idBytes
                val sizeBytes = vintSize(pos)
                if (sizeBytes > 8 || pos + sizeBytes > limit) break
                val length = value(pos, sizeBytes, true)
                pos += sizeBytes
                // All-ones size VINT denotes an unknown-sized container, even for a
                // single-byte marker (0xff). A TrackEntry still needs an explicit bound.
                val unknownSize = length == (1L shl (7 * sizeBytes)) - 1L
                val truncated = unknownSize || length > limit - pos
                val end = if (truncated) limit else pos + length.toInt()
                when {
                    level == 0 && id == 0x18538067 -> walk(pos, end, 1)
                    level == 1 && id == 0x1654ae6b -> walk(pos, end, 2)
                    level == 2 && id == 0xae && !truncated -> walk(pos, end, 3)
                    level == 3 && id == 0x83 && !truncated && length in 1L..8L ->
                        audio = value(pos, length.toInt(), false) == 2L
                    level == 3 && (id == 0x22b59c || id == 0x22b59d) && !truncated && length in 2L..48L -> {
                        val lang = language(String(data, pos, length.toInt(), Charsets.US_ASCII).trimEnd('\u0000'))
                        if (id == 0x22b59d) bcp47 = lang else legacy = lang
                    }
                }
                pos = end
            }
            if (audio) (bcp47 ?: legacy)?.let { tracks.add(it) }
        }
        walk(0, data.size, 0)
        return tracks.toList()
    }

    fun read(code: Int, bytes: ByteArray): Evidence {
        if (code !in setOf(200, 206)) return if (code in listOf(404, 410, 451)) rejected else unknown
        if (bytes.isEmpty()) return rejected
        if (bytes.size >= 16) {
            val data = ByteBuffer.wrap(bytes)
            if (data.getInt(4) == 0x66747970 && data.getInt(0) >= 12) {
                return Evidence(Reachability.CHECKED, mp4Audio(bytes), code == 206)
            }
            if (data.getInt(0) == 0x1a45dfa3) {
                return Evidence(Reachability.CHECKED, matroskaAudio(bytes), code == 206)
            }
            if (bytes.size > 376 && listOf(0, 188, 376).all { bytes[it].toInt() == 0x47 }) {
                return Evidence(Reachability.CHECKED, seekable = code == 206)
            }
        }
        val text = String(bytes, Charsets.UTF_8).trimStart { it.isWhitespace() || it == '\uFEFF' }
        return when {
            text.startsWith("#EXTM3U") -> playlist(text)
            text.startsWith("<MPD") || text.startsWith("<?xml") -> dash(text)
            text.startsWith("<") || text.startsWith("{") || text.startsWith("[") -> rejected
            else -> unknown
        }
    }
}
