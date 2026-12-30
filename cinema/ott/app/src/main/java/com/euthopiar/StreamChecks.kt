package com.euthopiar

import com.euthopiar.core.network.PlayerPlaybackNetworking
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer

// Only in memory. Signed URLs, cookies and authorization must never reach logs or disk.
internal class EvidenceCache(private val now: () -> Long = { System.nanoTime() / 1_000_000L }) {
    private class Key(val url: String, val headers: Map<String, String>) {
        override fun hashCode() = 31 * url.hashCode() + headers.hashCode()
        override fun equals(other: Any?) = other is Key && url == other.url && headers == other.headers
    }

    private val records = LinkedHashMap<Key, Pair<Long, Evidence>>(128, 0.75f, true)
    private val locks = Array(64) { Mutex() }
    private val slots = Semaphore(3)

    @Synchronized
    fun get(url: String, headers: Map<String, String>): Evidence? {
        val key = Key(url, headers)
        val entry = records[key] ?: return null
        if (entry.first > now()) return entry.second
        records.remove(key)
        return null
    }

    @Synchronized
    fun put(url: String, headers: Map<String, String>, result: Evidence) {
        val lifetime = when (result.result) {
            Reachability.CHECKED -> 45_000L
            Reachability.REJECTED -> 8_000L
            Reachability.UNCERTAIN -> 3_000L
        }
        records[Key(url, headers.toMap())] = (now() + lifetime) to result
        if (records.size > 128) records.remove(records.keys.first())
    }

    @Synchronized
    private fun publish(url: String, headers: Map<String, String>, value: Evidence): Evidence =
        get(url, headers) ?: value.also { put(url, headers, it) }

    suspend fun inspect(url: String, headers: Map<String, String>, request: suspend () -> Evidence): Evidence {
        get(url, headers)?.let { return it }
        val lock = locks[Key(url, headers).hashCode() and 63]
        return lock.withLock {
            get(url, headers) ?: slots.withPermit {
                val value = request()
                // Actual playback beats a simultaneous network probe.
                publish(url, headers, value)
            }
        }
    }
}

internal object StreamChecks {
    val cache = EvidenceCache()
    private const val MAX_READ = 65536L

    fun publicAddress(ip: InetAddress): Boolean {
        if (ip.isAnyLocalAddress || ip.isMulticastAddress || ip.isLoopbackAddress ||
            ip.isLinkLocalAddress || ip.isSiteLocalAddress) return false
        val bytes = ip.address
        val first = bytes[0].toInt() and 255
        val second = bytes[1].toInt() and 255
        return if (bytes.size == 16) first in 0x20..0x3F
        else first in 1..223 && !(first == 100 && second in 64..127) &&
            !(first == 198 && second in 18..19)
    }

    // Independent platform TLS trust, no cookies or cross-origin forwarding, no local network.
    private val client by lazy {
        OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val addresses = Dns.SYSTEM.lookup(hostname)
                    if (addresses.isEmpty() || !addresses.all(::publicAddress)) throw UnknownHostException()
                    return addresses
                }
            })
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(3, TimeUnit.SECONDS)
            .connectTimeout(2, TimeUnit.SECONDS)
            .build()
    }

    private val protectedDomains = listOf("torbox.app", "real-debrid.com", "alldebrid.com",
        "alldebrid.fr", "premiumize.me", "debrid-link.com")

    fun eligible(url: HttpUrl) = url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
        url.port == 443 && url.host.contains('.') && url.host.last().isLetter() &&
        !url.host.contains(':') &&
        protectedDomains.none { url.host == it || url.host.endsWith(".$it") } &&
        !url.host.endsWith(".local") && !url.host.endsWith(".internal") &&
        !url.host.endsWith(".localhost")

    suspend fun inspect(raw: String, headers: Map<String, String>): Evidence {
        if (raw.length > 16_384 || headers.size > 48 || headers.any { it.value.length > 8192 }) {
            return MediaEvidence.unknown
        }
        return cache.inspect(raw, headers) {
            val started = System.nanoTime()
            val value = try {
                withTimeoutOrNull(4200L) { verify(raw, headers) } ?: MediaEvidence.unknown
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                MediaEvidence.unknown
            }
            value.copy(elapsedMs = (System.nanoTime() - started) / 1_000_000L)
        }
    }

    private suspend fun verify(raw: String, headers: Map<String, String>): Evidence {
        val (url, fields) = PlayerPlaybackNetworking.extractUrlAndInlineHeaders(raw, headers)
        val root = url.toHttpUrlOrNull() ?: return MediaEvidence.unknown
        if (!eligible(root)) return MediaEvidence.unknown
        suspend fun fetch(target: HttpUrl): Evidence {
            val builder = Request.Builder().url(target)
                .header("User-Agent", PlayerPlaybackNetworking.DEFAULT_USER_AGENT)
            for ((key, value) in fields) {
                if (key.lowercase() !in setOf("user-agent", "accept", "accept-language", "origin", "referer",
                        "cookie", "authorization", "x-requested-with")) continue
                if (key.equals("authorization", true) && PlayerPlaybackNetworking.shouldStripAuthorization(target.toString())) continue
                builder.header(key, value)
            }
            return read(builder.header("Range", "bytes=0-65535").header("Accept-Encoding", "identity").build())
        }
        val first = fetch(root)
        val variant = first.child ?: return first
        val child = root.resolve(variant) ?: return MediaEvidence.unknown
        if (child.host != root.host || child.port != root.port || child.scheme != root.scheme || !eligible(child)) {
            return MediaEvidence.unknown
        }
        val next = fetch(child)
        // A failed variant is insufficient evidence that all alternatives are down.
        return if (next.result == Reachability.CHECKED && next.child == null) first.copy(child = null)
        else MediaEvidence.unknown
    }

    private suspend fun read(request: Request): Evidence = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { cont.resume(MediaEvidence.unknown) }
            override fun onResponse(call: Call, response: Response) {
                val evidence = try {
                    response.use { res ->
                        val buffer = Buffer()
                        if (res.isSuccessful) {
                            val source = res.body.source()
                            while (cont.isActive && buffer.size < MAX_READ) {
                                if (source.read(buffer, MAX_READ - buffer.size) <= 0L) break
                            }
                        }
                        MediaEvidence.read(res.code, buffer.readByteArray())
                    }
                } catch (_: Exception) {
                    MediaEvidence.unknown
                }
                cont.resume(evidence)
            }
        })
    }

}
