package com.euthopiar

import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class StreamEvidenceTest {
    private fun read(text: String, status: Int = 200) = MediaEvidence.read(status, text.toByteArray())

    @Test fun onlyAudioFromReferencedGroupsCounts() {
        val result = read("""
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="main",NAME="Hindi, Stereo",LANGUAGE="hin",URI="h.m3u8"
            #EXT-X-MEDIA:LANGUAGE="en-US",GROUP-ID="main",TYPE=AUDIO,URI="e.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="main",LANGUAGE="eng",URI="other.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="unused",LANGUAGE="fr",URI="unused.m3u8"
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="sub",LANGUAGE="ko"
            #EXT-X-STREAM-INF:BANDWIDTH=999999,AUDIO="main",SUBTITLES="sub"
            movie.m3u8
        """.trimIndent())
        assertEquals(Reachability.CHECKED, result.result)
        assertEquals(listOf("hi", "en"), result.languages)
        assertEquals("movie.m3u8", result.child)
        assertEquals(Reachability.CHECKED, read("#EXTM3U\n#EXTINF:5,\n1.ts\n").result)
        assertEquals(Reachability.UNCERTAIN, read("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=128").result)
    }

    @Test fun dashSeparatesAudioSubtitlesAndVideoAndBlocksEntities() {
        val result = read("""<MPD><Period>
            <AdaptationSet mimeType="audio/mp4" lang="ta"><Representation id="1"/></AdaptationSet>
            <AdaptationSet contentType="text" lang="fr"><Representation id="2"/></AdaptationSet>
            <AdaptationSet mimeType="video/mp4" lang="en"><Representation id="3"/></AdaptationSet>
            <AdaptationSet lang="te"><Representation id="4" mimeType="audio/mp4"/></AdaptationSet>
            </Period></MPD>""")
        assertEquals(listOf("ta", "te"), result.languages)
        assertEquals(Reachability.REJECTED, read("""<?xml version="1.0"?><!DOCTYPE MPD><MPD/>""").result)
    }

    @Test fun fileSignatureAndTrackHandlerAreRequired() {
        val data = ByteBuffer.allocate(92).putInt(16).putInt(0x66747970).putLong(0)
            .putInt(76).putInt(0x6d6f6f76).putInt(68).putInt(0x7472616b).putInt(60).putInt(0x6d646961)
            .putInt(32).putInt(0x6d646864)
        data.position(68)
        data.putInt(((8 shl 10) or (9 shl 5) or 14) shl 16)
        data.putInt(20).putInt(0x68646c72).putLong(0).putInt(0x736f756e)
        assertEquals(listOf("hi"), MediaEvidence.read(206, data.array()).languages)
        data.putInt(88, 0x76696465)
        assertTrue(MediaEvidence.read(206, data.array()).languages.isEmpty())
        // Short reads and hostile box sizes must remain bounded.
        data.putInt(16, Int.MAX_VALUE)
        for (size in 0..92) MediaEvidence.read(206, data.array().copyOf(size))
    }

    @Test fun matroskaAndWebmRequireExplicitAudioTrackAndPreferBcp47() {
        // EBML with an unknown-size Segment, six tracks, tags in varying order and a subtitle.
        fun element(id: Int, bytes: ByteArray): ByteArray {
            val idBytes = ByteBuffer.allocate(4).putInt(id).array().dropWhile { it.toInt() == 0 }.toByteArray()
            val size = if (bytes.size < 127) byteArrayOf((128 + bytes.size).toByte())
            else byteArrayOf((0x40 or (bytes.size shr 8)).toByte(), bytes.size.toByte())
            return idBytes + size + bytes
        }
        fun track(type: Int, language: String, bcp47: String = "") = element(0xae,
            element(0x22b59c, language.toByteArray()) + element(0x83, byteArrayOf(type.toByte())) +
                if (bcp47.isEmpty()) byteArrayOf() else element(0x22b59d, bcp47.toByteArray()))
        val tracks = track(1,"eng") + track(2,"hin") + track(17,"tam") + track(2,"eng","te-IN") +
            track(2,"ger") + track(2, "und")
        val prefix = element(0x1a45dfa3, element(0x4282, "webm".toByteArray())) +
            byteArrayOf(0x18,0x53,0x80.toByte(),0x67,0xff.toByte())
        val data = prefix + element(0x1654ae6b, tracks)
        val expected = listOf("hi", "te", "de")
        assertEquals(expected, MediaEvidence.read(206, data).languages)
        val lateTracks = prefix + element(0xec, ByteArray(5000)) + element(0x1654ae6b, tracks)
        assertEquals(expected, MediaEvidence.read(206, lateTracks).languages)
        for (end in data.indices) {
            assertTrue(MediaEvidence.read(206, data.copyOf(end)).languages.all { it in expected })
        }
        for (marker in 0..255) {
            val malformed = prefix + element(0x1654ae6b, byteArrayOf(0xae.toByte(), marker.toByte()))
            assertTrue(MediaEvidence.read(206, malformed).languages.isEmpty())
        }
    }

    @Test fun errorsAreNeverRankedAsValidated() {
        for (code in listOf(301, 302, 401, 403, 404, 410, 416, 429, 500, 503))
            assertNotEquals(Reachability.CHECKED, read("#EXTM3U\n#EXTINF:4\ns.ts", code).result)
        assertEquals(Reachability.REJECTED, read("<html>Login page</html>").result)
        assertEquals(Reachability.REJECTED, read("""{"error":"missing"}""").result)
        assertEquals(Reachability.UNCERTAIN, read("unknown bytes").result)
        assertEquals(Reachability.UNCERTAIN, read("slow", 429).result)
    }

    @Test fun localTargetsAndUserInfoAreExcluded() {
        for (ip in listOf("127.0.0.1", "192.168.1.2", "169.254.1.3", "10.0.0.1", "100.64.0.1", "::1", "fd00::1"))
            assertFalse(StreamChecks.publicAddress(InetAddress.getByName(ip)))
        assertTrue(StreamChecks.eligible("https://cdn.example.test/".toHttpUrl()))
        for (target in listOf("https://127.0.0.1/", "https://[::1]/", "https://example.local/",
            "https://localhost/", "http://cdn.example.test/", "https://service:token@example.test/", "https://example.test:1234/"))
            assertFalse(StreamChecks.eligible(target.toHttpUrl()))
    }

    @Test fun singleFlightAndBoundedConcurrency() = runBlocking {
        val cache = EvidenceCache()
        val requests = AtomicInteger()
        val active = AtomicInteger()
        val peak = AtomicInteger()
        coroutineScope {
            repeat(1200) { index ->
                launch(Dispatchers.Default) {
                    cache.inspect("source-${index % 30}", emptyMap()) {
                        requests.incrementAndGet()
                        val current = active.incrementAndGet()
                        peak.updateAndGet { maxOf(it, current) }
                        delay(10)
                        active.decrementAndGet()
                        Evidence(Reachability.CHECKED)
                    }
                }
            }
        }
        assertEquals(30, requests.get())
        assertTrue(peak.get() in 1..3)
        assertEquals(0, active.get())
    }

    @Test fun playbackEvidenceWinsOverConcurrentProbe() = runBlocking {
        val cache = EvidenceCache()
        val entered = CompletableDeferred<Unit>()
        val proceed = CompletableDeferred<Unit>()
        val active = async {
            cache.inspect("episode", emptyMap()) {
                entered.complete(Unit)
                proceed.await()
                MediaEvidence.rejected
            }
        }
        entered.await()
        val playback = Evidence(Reachability.CHECKED, listOf("en", "hi"))
        cache.put("episode", emptyMap(), playback)
        proceed.complete(Unit)
        assertEquals(playback, active.await())
        assertEquals(playback, cache.get("episode", emptyMap()))
    }

    @Test fun cancelledLoadsNeverPoisonRetry() = runBlocking {
        val cache = EvidenceCache()
        val entered = CompletableDeferred<Unit>()
        val first = launch { cache.inspect("episode", emptyMap()) { entered.complete(Unit); awaitCancellation() } }
        entered.await()
        first.cancelAndJoin()
        assertNull(cache.get("episode", emptyMap()))
        val next = cache.inspect("episode", emptyMap()) { Evidence(Reachability.CHECKED) }
        assertEquals(Reachability.CHECKED, next.result)
    }

    @Test fun boundedCacheScopesByHeadersAndExpiresFailuresFirst() {
        var clock = 0L
        val cache = EvidenceCache { clock }
        val headers = mapOf("Authorization" to "fixture")
        cache.put("demo", headers, Evidence(Reachability.CHECKED))
        assertNull(cache.get("demo", emptyMap()))
        cache.put("demo", emptyMap(), MediaEvidence.rejected)
        clock += 8100L
        assertNull(cache.get("demo", emptyMap()))
        assertNotNull(cache.get("demo", headers))
        clock += 45000L
        assertNull(cache.get("demo", headers))
        repeat(200) { cache.put("item-$it", emptyMap(), MediaEvidence.unknown) }
        assertNull(cache.get("item-0", emptyMap()))
        assertNotNull(cache.get("item-199", emptyMap()))
    }

    @Test fun measureInMemoryHitsOnly() {
        val cache = EvidenceCache()
        val headers = mapOf("Accept" to "application/vnd.apple.mpegurl")
        cache.put("test", headers, Evidence(Reachability.CHECKED))
        repeat(5000) { cache.get("test", headers) }
        val start = System.nanoTime()
        var hits = 0
        repeat(100000) { if (cache.get("test", headers) != null) hits++ }
        val nanosPerHit = (System.nanoTime() - start) / 100000.0
        assertEquals(100000, hits)
        println("100000 JVM memory-cache lookups, mean $nanosPerHit ns/hit. Excludes provider, network and UI.")
    }
}
