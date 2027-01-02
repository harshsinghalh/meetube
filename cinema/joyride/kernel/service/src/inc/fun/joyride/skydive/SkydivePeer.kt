package inc.`fun`.joyride.skydive

import android.content.*
import android.media.projection.MediaProjection
import android.os.*
import inc.`fun`.joyride.ChatLogin
import kotlinx.coroutines.*
import org.webrtc.audio.JavaAudioDeviceModule
import org.json.JSONObject
import org.webrtc.*
import org.webrtc.PeerConnection.*
import org.webrtc.RtpTransceiver.RtpTransceiverDirection.*
import java.nio.ByteBuffer
import java.util.concurrent.Executors

internal open class PeerEvents : Observer {
    val gathered = CompletableDeferred<Unit>()
    override fun onIceGatheringChange(state: IceGatheringState) {
        if (state == IceGatheringState.COMPLETE) gathered.complete(Unit)
    }
    override fun onIceConnectionChange(state: IceConnectionState) {}
    override fun onIceConnectionReceivingChange(value: Boolean) {}
    override fun onIceCandidate(candidate: IceCandidate) {}
    override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
    override fun onSignalingChange(state: SignalingState) {}
    override fun onAddStream(stream: MediaStream) {}
    override fun onRemoveStream(stream: MediaStream) {}
    override fun onDataChannel(channel: DataChannel) {}
    override fun onRenegotiationNeeded() {}
}

internal class Description : SdpObserver {
    private val result = CompletableDeferred<SessionDescription?>()
    override fun onCreateSuccess(value: SessionDescription) { result.complete(value) }
    override fun onSetSuccess() { result.complete(null) }
    override fun onCreateFailure(message: String) { result.completeExceptionally(IllegalStateException()) }
    override fun onSetFailure(message: String) = onCreateFailure(message)
    suspend fun await() = withTimeout(10_000) { result.await() }
}

internal class SkydivePeer(private val owner: SkydiveForeground, private val task: String,
    private val permission: Intent, size: Pair<Int, Int>, private val trace: SessionTrace) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "Skydive-WebRTC") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(worker + SupervisorJob())
    private val login = ChatLogin(owner)
    private val voice = task.isEmpty()
    private val ink = !trace.basic
    private var egl: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var video: VideoSource? = null
    private var track: VideoTrack? = null
    private var audio: AudioSource? = null
    private var mic: AudioTrack? = null
    private var texture: SurfaceTextureHelper? = null
    private var capture: ScreenCapturerAndroid? = null
    private val epochs = CaptureEpochs()
    private val formats = ResizeFence(size)
    @Volatile private var gate: IdleCaptureGate? = null
    @Volatile private var channel: DataChannel? = null
    @Volatile private var exchange: SkydiveSignaling? = null
    @Volatile private var closed = false
    @Volatile private var live = false
    private val startup = ChannelStartup(
        { ms, task -> main.postDelayed(task, ms) }, { main.removeCallbacks(it) },
        ::activate, { reason -> finish(reason, Stage.CHANNEL) }
    )
    private val calls = SkydiveCalls(owner, trace, ::send, {
        if (!closed && trace.mark(Stage.CREATED)) startup.accepted()
    }, { outcome ->
        when (outcome) {
            SkydiveCalls.Outcome.PEER_CLOSED -> finish(Failure.PEER_CLOSED, Stage.CHANNEL)
            SkydiveCalls.Outcome.MISMATCH -> finish(Failure.MISMATCH, Stage.CHANNEL)
            SkydiveCalls.Outcome.FINISHED -> finish(null)
            SkydiveCalls.Outcome.FAILED -> finish(if (live) Failure.INTERRUPTED else Failure.UNKNOWN)
            SkydiveCalls.Outcome.ACCESS_DENIED -> finish(Failure.ACCESS)
            SkydiveCalls.Outcome.LIMITED -> finish(Failure.LIMIT)
            SkydiveCalls.Outcome.PLATFORM -> finish(Failure.PLATFORM)
            SkydiveCalls.Outcome.AUTH -> finish(Failure.AUTH)
            SkydiveCalls.Outcome.THROTTLE -> finish(Failure.THROTTLED)
            SkydiveCalls.Outcome.TRANSPORT -> finish(Failure.TRANSPORT)
            SkydiveCalls.Outcome.SCHEMA -> finish(Failure.SCHEMA)
        }
    }, owner::dispatch)
    private fun finish(cause: Failure?, at: Stage? = null) {
        main.post {
            if (!closed) {
                if (cause == null) owner.end() else owner.fail(cause, at)
            }
        }
    }
    private fun send(text: String) {
        if (closed) return
        scope.launch {
            if (!closed && channel?.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray()), false)) != true)
                finish(if (live) Failure.INTERRUPTED else Failure.SEND, Stage.CHANNEL)
        }
    }

    fun interrupt() = calls.post("interrupt")

    fun setRecording(enabled: Boolean, applied: () -> Unit) {
        scope.launch {
            if (closed || !voice || (enabled && owner.muted != false)) return@launch
            try {
                if (enabled) pc!!.setAudioRecording(true)
                check(mic!!.setEnabled(enabled))
                if (!enabled) pc!!.setAudioRecording(false)
                if (enabled) trace.mark(Stage.MIC)
                main.post { if (!closed) applied() }
            } catch (_: Exception) { finish(Failure.MICROPHONE, Stage.MIC) }
        }
    }

    private val events = object : PeerEvents() {
        override fun onConnectionChange(state: PeerConnectionState) {
            main.post {
                if (closed) return@post
                when (state) {
                    PeerConnectionState.CONNECTED -> { trace.link(true); startup.connected() }
                    PeerConnectionState.DISCONNECTED -> { trace.link(false); startup.disconnected() }
                    PeerConnectionState.FAILED, PeerConnectionState.CLOSED -> startup.terminal(Failure.PEER_FAILED)
                    else -> Unit
                }
            }
        }
    }
    private val listener = object : DataChannel.Observer {
        override fun onBufferedAmountChange(previous: Long) {}
        override fun onStateChange() {
            if (closed) return
            scope.launch {
                if (closed) return@launch
                when (channel?.state()) {
                    DataChannel.State.OPEN -> trace.mark(Stage.CHANNEL)
                    DataChannel.State.CLOSED -> main.post {
                        if (!closed) startup.terminal(Failure.CHANNEL)
                    }
                    else -> Unit
                }
            }
        }
        override fun onMessage(buffer: DataChannel.Buffer) {
            if (closed) return
            trace.mark(Stage.CHANNEL)
            trace.received(buffer.binary)
            val data = ChannelPacket.text(buffer.data)
            if (data == null) {
                val reason = if (buffer.data.remaining() > ChannelPacket.MAX_BYTES) Failure.PACKET_SIZE else Failure.BAD_PACKET
                main.post { if (!closed) startup.terminal(reason) }
                return
            }
            calls.post("event", data)
        }
    }

    private fun currentGeneration() =
        if (live && !closed && formats.current != null) owner.generation else -1L

    fun start() {
        scope.launch {
            var stage = Stage.WEBRTC
            fun step(value: Stage) { stage = value; trace.mark(value) }
            step(Stage.WEBRTC)
            try {
                initialize(owner)
                val context = EglBase.create().also { egl = it }.eglBaseContext
                val encoder = SkydiveVideo(context, ::currentGeneration, { epoch, stamp, w, h ->
                    if (live && !closed) main.post {
                        if (!live || closed || formats.current == null) return@post
                        if (owner.frame(epoch, stamp, w, h)) calls.post("frame", JSONObject()
                            .put("input_window", epoch).put("frame_id", stamp).put("input_video_capture_ntp_ms", stamp)
                            .put("width", w).put("height", h))
                    }
                }, { finish(Failure.CODEC, Stage.VIDEO) }, epochs)
                step(Stage.CODEC)
                check(encoder.supportedCodecs.isNotEmpty())
                val builder = PeerConnectionFactory.builder().setVideoEncoderFactory(encoder)
                    .setVideoDecoderFactory(HardwareVideoDecoderFactory(context))
                val device = if (voice) JavaAudioDeviceModule.builder(owner.applicationContext).createAudioDeviceModule() else null
                val f = try {
                    if (device != null) builder.setAudioDeviceModule(device)
                    builder.createPeerConnectionFactory()
                } finally {
                    device?.release()
                }
                factory = f
                val peer = checkNotNull(f.createPeerConnection(RTCConfiguration(emptyList()).apply {
                    sdpSemantics = SdpSemantics.UNIFIED_PLAN
                    bundlePolicy = BundlePolicy.MAXBUNDLE
                    tcpCandidatePolicy = TcpCandidatePolicy.DISABLED
                }, events))
                pc = peer
                peer.setAudioPlayout(false)
                peer.setAudioRecording(false)
                if (voice) {
                    val source = f.createAudioSource(MediaConstraints()).also { audio = it }
                    mic = f.createAudioTrack("mic", source).apply { check(setEnabled(false)) }
                    peer.addTransceiver(mic, RtpTransceiver.RtpTransceiverInit(SEND_RECV))
                } else peer.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                    RtpTransceiver.RtpTransceiverInit(SEND_ONLY))
                val source = f.createVideoSource(true).also { video = it }
                val size = formats.applied.size
                source.adaptOutputFormat(size.first, size.second, SkydiveVideo.MAX_FPS)
                track = f.createVideoTrack("screen", source)
                val sender = peer.addTransceiver(track, RtpTransceiver.RtpTransceiverInit(SEND_ONLY)).sender
                SkydiveVideo.configure(sender)
                channel = peer.createDataChannel("", DataChannel.Init().apply { negotiated = true; id = 0 })
                channel!!.registerObserver(listener)
                step(Stage.OFFER)
                val offer = Description().also { peer.createOffer(it, MediaConstraints()) }.await()!!
                Description().also { peer.setLocalDescription(it, offer) }.await()
                step(Stage.ICE)
                withTimeout(5000) { events.gathered.await() }
                val sdp = peer.localDescription.description
                check(sdp.contains("H264/"))
                if (closed) return@launch
                val answer = withContext(Dispatchers.IO) {
                    var refresh = false
                    var expected = trace.revision
                    val signal = SkydiveSignaling({
                        check(!closed && login.revision == expected)
                        step(if (refresh) Stage.REFRESH else Stage.CREDENTIAL)
                        val access = login.access(refresh)
                        check(!closed)
                        expected = login.revision
                        step(Stage.SIGNALING)
                        access
                    }, SystemClock::elapsedRealtime, owner.handshake, Dispatchers.IO.asExecutor()).also { exchange = it }
                    if (closed) error("Stopped")
                    try {
                        try { signal.answer(sdp, ink, trace.basic) }
                        catch (e: SkydiveSignaling.Status) {
                            if (e.code != 401 || closed || login.revision != expected) throw e
                            trace.http(e.code)
                            refresh = true
                            signal.answer(sdp, ink, trace.basic)
                        }
                    } finally {
                        trace.http(signal.httpStatus())
                        signal.close()
                    }
                }
                if (closed) return@launch
                step(Stage.ANSWER)
                if (!calls.prepare(JSONObject().put("id", answer.id()).put("task", task).put("ink", ink))) {
                    if (!closed) finish(Failure.PROTOCOL, Stage.PROTOCOL)
                    return@launch
                }
                step(Stage.PROTOCOL)
                Description().also { peer.setRemoteDescription(it,
                    SessionDescription(SessionDescription.Type.ANSWER, answer.sdp())) }.await()
                step(Stage.REMOTE_DESCRIPTION)
            } catch (e: SkydiveSignaling.Status) {
                if (e.validation.isNotEmpty()) trace.validation(e.validation, e.field)
                val cause = when {
                    e.usageLimited() -> Failure.LIMIT
                    e.accessDenied() -> Failure.ACCESS
                    e.code == 429 || e.category == "throttle" -> Failure.THROTTLED
                    e.category == "platform" -> Failure.PLATFORM
                    e.category == "transport" -> Failure.TRANSPORT
                    e.category == "schema" -> Failure.SCHEMA
                    e.category == "authentication" -> Failure.AUTH
                    e.code in 500..599 -> Failure.PROVIDER
                    else -> Failure.UNKNOWN
                }
                finish(cause, Stage.SIGNALING)
            } catch (e: Exception) {
                if (closed) return@launch
                val cause = when {
                    e is java.net.UnknownHostException -> Failure.DNS
                    e is javax.net.ssl.SSLException -> Failure.TLS
                    e is java.net.SocketTimeoutException || e is TimeoutCancellationException -> Failure.TIMEOUT
                    e is SkydiveSignaling.InvalidAnswer || stage == Stage.PROTOCOL -> Failure.ANSWER
                    stage == Stage.ANSWER -> Failure.PROTOCOL
                    e is ChatLogin.ExchangeFailed && e.status >= 500 -> Failure.PROVIDER
                    stage == Stage.CREDENTIAL || stage == Stage.REFRESH -> Failure.AUTH
                    stage == Stage.CODEC -> Failure.CODEC
                    stage == Stage.OFFER || stage == Stage.ICE -> Failure.TRANSPORT
                    else -> Failure.UNKNOWN
                }
                finish(cause, stage)
            }
        }
    }

    fun resize(next: Pair<Int, Int>) {
        if (closed) return
        val spec = formats.request(next)
        scope.launch {
            if (closed) return@launch
            try {
                val update = Runnable {
                    gate?.invalidate()
                    formats.apply(spec) {
                        video?.adaptOutputFormat(next.first, next.second, SkydiveVideo.MAX_FPS)
                        capture?.changeCaptureFormat(next.first, next.second, SkydiveVideo.MAX_FPS)
                    }
                }
                // Before activation there is no texture. Once live, publish completion
                // on the helper itself, before its next frame can run.
                val helper = texture
                if (helper == null) update.run()
                else ThreadUtils.invokeAtFrontUninterruptibly(helper.handler, update)
            } catch (_: Exception) {
                // A later queued resize must not resume sharing before main handles failure.
                live = false
                finish(Failure.CAPTURE)
            }
        }
    }

    private fun activate() {
        if (closed || !trace.active || !trace.reached(Stage.CREATED) || !trace.mark(Stage.CAPTURE)) return
        // SkydiveCalls activates on main. Queue any resize before starting capture.
        if (!owner.prepareCapture()) return
        owner.observe()
        scope.launch {
            try {
                if (closed) return@launch
                val capturer = ScreenCapturerAndroid(permission, object : MediaProjection.Callback() {
                    override fun onStop() {
                        live = false
                        gate?.invalidate()
                        finish(null)
                    }
                    override fun onCapturedContentResize(width: Int, height: Int) {
                        main.post { if (!closed) owner.observe() }
                    }
                })
                val helper = SurfaceTextureHelper.create("Skydive-screen", egl!!.eglBaseContext)
                texture = helper
                val source = video!!
                val captureGate = IdleCaptureGate(
                    helper = helper,
                    sink = source.capturerObserver,
                    epochs = epochs,
                    generation = { owner.generation },
                    isActive = { live && !closed },
                    formats = formats
                )
                gate = captureGate
                source.setVideoProcessor(captureGate.processor)
                capturer.initialize(helper, owner, captureGate)
                capture = capturer
                val size = formats.applied.size
                live = true
                capturer.startCapture(size.first, size.second, SkydiveVideo.MAX_FPS)
                main.post { if (live && !closed) owner.connected(voice) }
            } catch (_: Exception) { finish(Failure.CAPTURE) }
        }
    }

    fun close(released: (Boolean) -> Unit) {
        if (closed) return
        closed = true
        startup.stop()
        live = false
        exchange?.close()
        calls.close()
        scope.cancel()
        CoroutineScope(worker).launch {
            var ok = true
            fun cleanup(block: () -> Unit) {
                try { block() } catch (_: Exception) { ok = false }
            }
            try {
                cleanup { mic?.setEnabled(false) }
                cleanup { pc?.setAudioRecording(false) }
                cleanup { capture?.stopCapture() }
                gate = null
                cleanup { capture?.dispose() }
                cleanup { video?.setVideoProcessor(null) }
                cleanup { epochs.clear() }
                cleanup { channel?.unregisterObserver() }
                cleanup { channel?.dispose() }
                channel = null
                cleanup { pc?.dispose() }
                cleanup { track?.dispose() }
                cleanup { mic?.dispose() }
                cleanup { audio?.dispose() }
                cleanup { video?.dispose() }
                cleanup { texture?.dispose() }
                cleanup { factory?.dispose() }
                cleanup { egl?.release() }
            } finally {
                main.post { released(ok) }
                worker.close()
            }
        }
    }

    companion object {
        private var initialized = false
        @Synchronized private fun initialize(context: Context) {
            if (initialized) return
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false).createInitializationOptions())
            initialized = true
        }
    }
}
