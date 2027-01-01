package inc.`fun`.joyride.skydive

import android.os.SystemClock

/** Closed sets only. No provider text, credential, device ID or screen/audio data can enter the report. */
internal enum class Stage {
    START, CONTROLS, PERMISSIONS, CONSENT, GRANTED, SERVICE, LEASE, WEBRTC, CODEC, OFFER, ICE,
    CREDENTIAL, SIGNALING, REFRESH, ANSWER, PROTOCOL, REMOTE_DESCRIPTION, CHANNEL, CREATED, CAPTURE, LIVE,
    MIC, VIDEO, ACTION
}

internal enum class Failure(val message: String) {
    CANCELLED("Sharing cancelled. No session started."),
    CONTROLS("Connect Lighting · Joyride Controls in Accessibility, then try again."),
    MICROPHONE("Allow microphone access to start voice sharing."),
    BUSY("The microphone is busy. Stop local voice input and try again."),
    NOTIFICATIONS("Allow Joyride session notifications so you can stop sharing."),
    LOCKED("Unlock the phone before starting a session."),
    SERVICE("Sharing could not start. Return to Joyride and try again."),
    ACCOUNT("Your account changed. Review it before starting again."),
    AUTH("Your sign-in needs attention. Open more options to sign in again."),
    ACCESS("The service denied access. Check the selected account or workspace."),
    PLATFORM("The service declined this Android client. You can still use Habble locally."),
    LIMIT("Skydive usage limit reached. Check your allowance before retrying."),
    THROTTLED("Too many requests. Wait before starting another session."),
    TRANSPORT("The service rejected the connection details. Review session details."),
    SCHEMA("Skydive rejected a request field. Check Session details. You can switch request mode in More options."),
    PROVIDER("The service is temporarily unavailable. Try again later."),
    DNS("Skydive could not be reached. Check the network and try again."),
    TLS("A secure connection could not be established."),
    TIMEOUT("The session timed out. Check your connection and try again."),
    ANSWER("The service returned an invalid connection response."),
    PROTOCOL("The local session handler could not start. Reopen Joyride and try again."),
    CHANNEL("The connection opened but closed before Skydive confirmed the session. No screen was shared."),
    PEER_FAILED("The WebRTC connection ended before confirmation. Check your network and try again."),
    LINK_LOST("The network connection did not recover. Reconnect, then tap Start."),
    PEER_CLOSED("Skydive ended the request before confirming a session. Try again later."),
    MISMATCH("The reply did not match this session. Sharing was stopped."),
    BAD_PACKET("The session sent an unreadable message. Sharing was stopped."),
    PACKET_SIZE("The session sent a message over the size limit. Sharing was stopped."),
    SEND("An instruction could not be sent. Check your connection and try again."),
    CAPTURE("Screen sharing failed. Start again to grant new permission."),
    CODEC("The video encoder could not start on this device."),
    INTERRUPTED("Skydive disconnected. Start again to reconnect."),
    UNKNOWN("Skydive couldn't start. You can still use Habble on this device."),
    STOPPED("")
}

/** One in-memory attempt at a time, including the interval before the service starts
 * and the interval while WebRTC releases its native objects. Synchronized since
 * callbacks arrive independently from the service, transport and JS worker. */
internal class SessionTrace(val number: Long, val revision: Long, private val clock: () -> Long) {
    // One attempt owns the instruction. Never put it in saved state, a service
    // intent, diagnostics or a queue that a subsequent login could consume.
    private var pending: String? = ""
    var basic = false
        private set
    private var problem: String? = null
    private var optionalRejected = false

    // Never replay typed tasks or treat an account, platform, timing or
    // transport error as a request for a weaker set of controls.
    @Synchronized fun canTryBasic(): Boolean =
        voice && !basic && cleaned && !cleanupError && failure == Failure.SCHEMA && optionalRejected

    // The provider may echo the entire offer. Accept only exact local names
    // supplied by the embedded protocol, never the server's raw message.
    @Synchronized fun validation(kind: String, field: String) {
        if (!active || problem != null || reached(Stage.CREATED)) return
        if (kind !in setOf("invalid_value", "invalid_parameter", "missing_required_parameter", "unknown_parameter")) return
        val safe = when (field) {
            "platform", "session", "type", "input", "computer", "timing", "keyboard", "previews",
            "reasoning_effort", "command_extensions", "drawing", "transport", "sdp", "dcid" -> field
            else -> "other"
        }
        optionalRejected = kind != "missing_required_parameter" &&
            safe in setOf("reasoning_effort", "command_extensions", "keyboard", "drawing", "previews")
        problem = "validation=$kind field=$safe"
    }
    var voice = true
        private set
    @Synchronized fun setTask(text: String, basicRequest: Boolean) {
        check(stages.size == 1 && active)
        require(text.isEmpty() || (text.isNotBlank() && text.length <= 8192))
        basic = basicRequest
        voice = text.isEmpty()
        pending = text
    }

    @Synchronized fun takeTask(): String? {
        if (!active || Stage.SERVICE !in stages) return null
        return pending.also { pending = null }
    }
    private val started = clock()
    private val stages = linkedMapOf(Stage.START to 0L)
    private var status = 0
    private var frames = 0
    private var binaryFrames = 0
    private var losses = 0
    private var restores = 0

    @Synchronized fun received(binary: Boolean) {
        if (!active) return
        if (frames < 10000) frames++
        if (binary && binaryFrames < 10000) binaryFrames++
    }
    @Synchronized fun link(restored: Boolean) {
        if (!active) return
        if (restored && restores < losses) restores++
        if (!restored && losses < 1000) losses++
    }

    private var elapsedMs = 0L
    private var failedAt: Stage? = null
    @Volatile var failure: Failure? = null
        private set
    @Volatile var cleaned = false
        private set
    @Volatile var cleanupError = false
        private set
    val active get() = failure == null
    val hasError get() = failure != null && failure != Failure.STOPPED

    @Synchronized fun mark(stage: Stage): Boolean {
        if (!active || stage in stages) return false
        if (stage == Stage.LIVE && (Stage.CREATED !in stages || Stage.ANSWER !in stages)) return false
        stages[stage] = clock() - started
        return true
    }

    @Synchronized fun reached(stage: Stage) = stage in stages

    @Synchronized fun http(value: Int) {
        if (active && value in 100..599) status = value
    }

    @Synchronized fun finish(why: Failure, at: Stage? = null): Boolean {
        if (!active) return false
        failedAt = at ?: stages.keys.last()
        elapsedMs = clock() - started
        pending = null
        failure = why
        return true
    }

    @Synchronized fun released(success: Boolean = true) {
        if (active || cleaned) return
        cleanupError = !success
        cleaned = true
    }

    @Synchronized fun snapshot(): String {
        fun seen(stage: Stage) = if (stage in stages) "yes" else "no"
        val cleanup = when {
            !cleaned -> "pending"
            cleanupError -> "unconfirmed"
            else -> "done"
        }
        return listOf(
            "attempt=$number stage=${(failedAt ?: stages.keys.last()).name.lowercase()}",
            "elapsed_ms=${if (active) clock() - started else elapsedMs} cause=${failure?.name?.lowercase() ?: "none"}",
            "http=${status.takeIf { it > 0 } ?: "none"} refreshed=${seen(Stage.REFRESH)}",
            "answer=${seen(Stage.ANSWER)} channel=${seen(Stage.CHANNEL)}",
            "session_created=${seen(Stage.CREATED)} active=${seen(Stage.LIVE)}",
            "cleanup=$cleanup",
            "messages=$frames binary=$binaryFrames",
            "request=" + (if (basic) "basic" else "full") + " input=" + (if (voice) "voice" else "text"),
            problem ?: "validation=none",
            "link_loss=$losses recovered=$restores",
            stages.entries.joinToString("\n") { "${it.key.name.lowercase()} +${it.value}ms" }
        ).joinToString("\n")
    }
}

internal class SessionAttempts(private val clock: () -> Long) {
    private var serial = 0L
    @Volatile var current: SessionTrace? = null
        private set

    @Synchronized fun clear() {
        if (current?.cleaned == true) current = null
    }

    @Synchronized fun begin(revision: Long, task: String = "", basic: Boolean = false): SessionTrace? {
        if (current?.cleaned == false) return null
        return SessionTrace(++serial, revision, clock).also { it.setTask(task, basic); current = it }
    }

    @Synchronized fun claim(id: Long, revision: Long): Boolean {
        val trace = current ?: return false
        if (trace.number != id || !trace.active || !trace.reached(Stage.GRANTED) || trace.reached(Stage.SERVICE)) return false
        if (trace.revision != revision) {
            trace.finish(Failure.ACCOUNT)
            trace.released()
            return false
        }
        return trace.mark(Stage.SERVICE)
    }

    companion object {
        val local = SessionAttempts(SystemClock::elapsedRealtime)
    }
}
