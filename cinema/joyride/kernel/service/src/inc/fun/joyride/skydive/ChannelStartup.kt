package inc.`fun`.joyride.skydive

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** WebRTC owns its receive buffer only for the callback. Copy bounded, strict UTF-8
 * before it returns. Either WebRTC framing can carry JSON. The same protocol
 * parser and matching session ID check are mandatory for both. */
internal object ChannelPacket {
    const val MAX_BYTES = 65536
    fun text(bytes: ByteBuffer): String? {
        if (bytes.remaining() !in 2..MAX_BYTES) return null
        val value = try {
            Charsets.UTF_8.newDecoder().decode(bytes.asReadOnlyBuffer()).toString()
        } catch (_: CharacterCodingException) { return null }
        val json = value.trim(' ', '\n', '\r', '\t')
        return json.takeIf { it.startsWith('{') && it.endsWith('}') && '\u0000' !in it }
    }
}

/** Main-thread handshake only. No sign-in retry, second offer, persistent
 * projection grant, or permission to start capture from a link callback alone.
 * The existing handshake deadline remains in force while the link recovers. */
internal class ChannelStartup(
    private val later: (Long, Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val start: () -> Unit,
    private val fail: (Failure) -> Unit
) {
    private var linkDown = false
    private var matched = false
    private var applying = false
    private var ended = false
    private var pending: Runnable? = null

    private fun disarm() {
        pending?.let(cancel)
        pending = null
    }

    private fun beginIfReady() {
        if (matched && !linkDown && !ended && !applying) {
            applying = true
            start()
        }
    }

    fun accepted() {
        matched = true
        beginIfReady()
    }

    fun disconnected() {
        if (ended || linkDown) return
        if (applying) return terminal(Failure.INTERRUPTED)
        linkDown = true
        arm(2000) { terminal(Failure.LINK_LOST) }
    }

    fun connected() {
        if (ended || !linkDown) return
        disarm()
        linkDown = false
        beginIfReady()
    }

    private fun arm(delay: Long, action: () -> Unit) {
        val alarm = object : Runnable {
            override fun run() {
                if (pending !== this) return
                pending = null
                action()
            }
        }
        pending = alarm
        later(delay, alarm)
    }

    fun terminal(reason: Failure) {
        if (ended) return
        stop()
        // A structured error may already be queued on the JS worker. Give
        // it precedence without ever allowing a late activation. Once capture
        // could be active, stop immediately.
        if (applying) fail(Failure.INTERRUPTED)
        else if (reason == Failure.CHANNEL || reason == Failure.PEER_FAILED)
            arm(200) { fail(reason) }
        else fail(reason)
    }

    fun stop() {
        ended = true
        disarm()
    }
}
