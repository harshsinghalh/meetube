package inc.`fun`.joyride.skydive

import org.webrtc.*
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference

/** STIME v3 user_data_unregistered SEI, inserted before the first coded slice.
 * The peer echoes this NTP millisecond to identify the picture it acted on. */
internal object SkydiveFrames {
    private val header = "0528768bb58b6d65473fa68d5354494d4503".chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    // Start code, NAL header, escaped 42-byte payload and trailing bits.
    const val HEADROOM = 72

    fun timedSample(input: ByteBuffer, ms: Long, elapsedUs: Long,
                    out: ByteBuffer = ByteBuffer.allocateDirect(input.remaining() + HEADROOM)): ByteBuffer {
        val sample = input.slice()
        val cut = (0 until sample.limit() - 3).firstOrNull { i ->
            sample.get(i).toInt() == 0 && sample.get(i+1).toInt() == 0 && sample.get(i+2).toInt() == 1 &&
                (sample.get(i+3).toInt() and 31) in 1..5
        } ?: error("Missing H.264 slice")
        val at = if (cut > 0 && sample.get(cut-1).toInt() == 0) cut-1 else cut
        val fraction = (((ms % 1000) shl 32) + 999) / 1000
        val payload = ByteBuffer.allocate(42).put(header).putInt((ms / 1000).toInt())
            .putInt(fraction.toInt()).putLong(elapsedUs).putLong(Long.MIN_VALUE).array()
        out.clear()
        out.put(sample.duplicate().apply { limit(at) }).putInt(1).put(6)
        var zeros = 0
        for (b in payload) {
            if (zeros == 2 && (b.toInt() and 255) <= 3) { out.put(3); zeros = 0 }
            out.put(b)
            zeros = if (b.toInt() == 0) zeros + 1 else 0
        }
        out.put(0x80.toByte()).put(sample.apply { position(at) })
        // JNI sees the entire buffer capacity, so never expose a larger frame's tail.
        out.flip()
        return out.slice()
    }
}

// The picture ID and the H.264 timing payload share an NTP millisecond.
// Codec callbacks can arrive in the same millisecond even at 30 fps.
internal class PictureClock(
    private val now: () -> Long = System::nanoTime,
    private val waitNanos: (Long) -> Unit = { java.util.concurrent.locks.LockSupport.parkNanos(it) },
    private val origin: Long = System.currentTimeMillis() + 2_208_988_800_000L
) {
    private val start = now()
    private var earliest = 0L

    // Wait for real time to catch up, including after an early wake.
    fun next(): Pair<Long, Long> {
        var elapsed = now() - start
        while (elapsed < earliest) {
            check(!Thread.currentThread().isInterrupted)
            waitNanos(earliest - elapsed)
            elapsed = now() - start
        }
        val millis = elapsed / 1_000_000
        earliest = (millis + 1) * 1_000_000
        return (origin + millis) to (elapsed / 1000)
    }
}

internal data class ResizeSpec(val epoch: Long, val size: Pair<Int, Int>)

/** Main publishes requests. Once capture starts, only the texture looper applies them.
 * An older completion can update the applied format but never open a newer fence. */
internal class ResizeFence(initial: Pair<Int, Int>) {
    @Volatile private var requested = ResizeSpec(0, initial)
    @Volatile var applied = requested
        private set
    val current: ResizeSpec? get() = applied.takeIf { it == requested }

    fun request(size: Pair<Int, Int>): ResizeSpec =
        ResizeSpec(requested.epoch + 1, size).also { requested = it }

    fun apply(spec: ResizeSpec, changeFormat: () -> Unit) {
        if (spec.size != applied.size) changeFormat()
        // Even equal-size changes retire the previous observation.
        applied = spec
    }
}

internal data class AdmittedFrame(val generation: Long, val timestampNs: Long, val repeated: Boolean)

/** Only repeat a known raw timestamp in its admitted input window and format.
 * Runs on the texture looper. Producer timestamps identify changes, not windows. */
internal class FrameKeepalive(
    val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val nowNs: () -> Long = System::nanoTime
) {
    companion object {
        const val DEFAULT_INTERVAL_MS = 1_000L
        const val BUSY_RETRY_MS = 250L
    }

    private data class Sample(val generation: Long, val format: ResizeSpec)
    private var lastRawNs = Long.MIN_VALUE
    private var lastDeliveryNs = Long.MIN_VALUE
    private var eligible: Sample? = null
    private var pendingForce: Sample? = null

    // A posted force can still latch a newer buffer. Keep its identity until delivery.
    fun invalidate() { eligible = null }

    fun shouldArm(generation: Long, format: ResizeSpec?): Boolean =
        eligible?.let { it.generation == generation && it.format == format } == true

    fun requestForce(generation: Long, format: ResizeSpec?, textureInUse: Boolean): Boolean {
        if (!shouldArm(generation, format)) {
            invalidate()
            return false
        }
        if (textureInUse || pendingForce != null) return false
        pendingForce = eligible
        return true
    }

    fun admit(rawTimestampNs: Long, width: Int, height: Int, generation: Long,
              format: ResizeSpec?): AdmittedFrame? {
        val force = pendingForce
        pendingForce = null
        val isNew = rawTimestampNs > lastRawNs
        if (isNew) lastRawNs = rawTimestampNs

        // Reject even an advanced raw stamp if the force crossed a boundary.
        if (rawTimestampNs < lastRawNs || generation < 0 || format == null ||
            width != format.size.first || height != format.size.second ||
            (force != null && (force !== eligible || !shouldArm(generation, format)))) {
            invalidate()
            return null
        }
        if (isNew) {
            eligible = Sample(generation, format)
        } else if (force == null) {
            // A real draw can win a race with forceFrame; ignore its trailing duplicate.
            if (!shouldArm(generation, format)) invalidate()
            return null
        }
        val now = nowNs()
        lastDeliveryNs = maxOf(now, lastDeliveryNs + 1_000L)
        return AdmittedFrame(generation, lastDeliveryNs, repeated = !isNew)
    }
}

/** Tracks capture-time generation across WebRTC adaptation and hardware encoding.
 *  Keyed by adapted microsecond timestamp to match native VideoFrame precision. */
internal class CaptureEpochs(private val maxEntries: Int = 64) {
    private val pending = LinkedHashMap<Long, Long>(maxEntries, 0.75f, false)
    private val inFlight = LinkedHashMap<Long, Long>(maxEntries, 0.75f, false)
    private var lastRegisteredUs = Long.MIN_VALUE

    @Synchronized fun register(timestampUs: Long, generation: Long): Boolean {
        if (generation < 0 || timestampUs <= lastRegisteredUs) return false
        lastRegisteredUs = timestampUs
        pending[timestampUs] = generation
        while (pending.size > maxEntries) pending.remove(pending.keys.first())
        return true
    }

    @Synchronized fun beginEncode(timestampUs: Long, currentGeneration: Long): Long? {
        val epoch = pending.remove(timestampUs) ?: return null
        val it = pending.entries.iterator()
        while (it.hasNext() && it.next().key < timestampUs) it.remove()
        if (epoch < 0 || epoch != currentGeneration) return null
        inFlight[timestampUs] = epoch
        while (inFlight.size > maxEntries) inFlight.remove(inFlight.keys.first())
        return epoch
    }

    @Synchronized fun cancelEncode(timestampUs: Long) {
        inFlight.remove(timestampUs)
    }

    @Synchronized fun completeEncode(timestampUs: Long): Long? = inFlight.remove(timestampUs)

    @Synchronized fun clear() {
        pending.clear()
        inFlight.clear()
    }
}

internal class EpochVideoProcessor(
    private val epochs: CaptureEpochs,
    private val currentCaptureGeneration: () -> Long
) : VideoProcessor {
    @Volatile private var sink: VideoSink? = null
    override fun setSink(sink: VideoSink?) { this.sink = sink }
    override fun onCapturerStarted(success: Boolean) {}
    override fun onCapturerStopped() {}
    override fun onFrameCaptured(frame: VideoFrame) {
        val out = sink ?: return
        val gen = currentCaptureGeneration()
        if (gen < 0) return
        if (!epochs.register(frame.timestampNs / 1_000L, gen)) return
        out.onFrame(frame)
    }
}

/** Wraps VideoSource.capturerObserver on the SurfaceTextureHelper looper to enforce
 *  generation/resize fences on idle repeats and carry capture-time generation to encode. */
internal class IdleCaptureGate(
    private val helper: SurfaceTextureHelper,
    private val sink: CapturerObserver,
    epochs: CaptureEpochs,
    private val generation: () -> Long,
    private val isActive: () -> Boolean,
    private val formats: ResizeFence,
    intervalMs: Long = FrameKeepalive.DEFAULT_INTERVAL_MS,
    private val busyRetryMs: Long = FrameKeepalive.BUSY_RETRY_MS,
    nowNs: () -> Long = System::nanoTime
) : CapturerObserver {
    private val keepalive = FrameKeepalive(intervalMs, nowNs)
    private val handler = helper.handler
    private var admittedGeneration = -1L

    val processor: VideoProcessor = EpochVideoProcessor(epochs) { admittedGeneration }

    private val tick = object : Runnable {
        override fun run() {
            if (!isActive()) {
                keepalive.invalidate()
                return
            }
            val gen = generation()
            val format = formats.current
            val textureBusy = helper.isTextureInUse
            if (keepalive.requestForce(gen, format, textureBusy)) {
                helper.forceFrame()
            } else if (textureBusy && keepalive.shouldArm(gen, format)) {
                handler.postDelayed(this, busyRetryMs)
            }
        }
    }

    // Called on the helper thread, including for projection stop and resize.
    fun invalidate() {
        handler.removeCallbacks(tick)
        keepalive.invalidate()
    }

    override fun onCapturerStarted(success: Boolean) = sink.onCapturerStarted(success)

    override fun onCapturerStopped() {
        invalidate()
        sink.onCapturerStopped()
    }

    override fun onFrameCaptured(frame: VideoFrame) {
        val gen = if (isActive()) generation() else -1L
        val format = formats.current
        val admitted = keepalive.admit(frame.timestampNs, frame.rotatedWidth, frame.rotatedHeight, gen, format)
        if (admitted == null) {
            if (!keepalive.shouldArm(gen, format)) handler.removeCallbacks(tick)
            return
        }
        handler.removeCallbacks(tick)
        if (isActive()) handler.postDelayed(tick, keepalive.intervalMs)
        val wrapped = VideoFrame(frame.buffer, frame.rotation, admitted.timestampNs)
        wrapped.retain()
        admittedGeneration = admitted.generation
        try {
            sink.onFrameCaptured(wrapped)
        } finally {
            admittedGeneration = -1L
            wrapped.release()
        }
    }
}

internal class SkydiveVideo(context: EglBase.Context,
    val generation: () -> Long, val frame: (Long, Long, Int, Int) -> Unit,
    val failed: () -> Unit, private val epochs: CaptureEpochs) : VideoEncoderFactory {
    companion object {
        const val MAX_FPS = 30

        // Keep the same pixel budget in both orientations and even H.264 dimensions.
        fun captureSize(width: Int, height: Int): Pair<Int, Int> {
            val longEdge = 270 * maxOf(width, height) / minOf(width, height) * 2
            return if (width > height) longEdge to 540 else 540 to longEdge
        }

        // Desktop commands use picture coordinates. On a slow connection
        // WebRTC should shed frames before changing the screen geometry.
        fun configure(sender: RtpSender) {
            val params = sender.parameters
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
            params.encodings.forEach { it.maxBitrateBps = 1_500_000 }
            if (!sender.setParameters(params)) android.util.Log.w("Joyride", "Using WebRTC default rate control")
        }
    }

    private val factory = HardwareVideoEncoderFactory(context, false, false)
    // Preserve the clock across encoder recreation on the same connection.
    private val clock = PictureClock()
    override fun getSupportedCodecs() = factory.supportedCodecs.filter { it.name == "H264" }.toTypedArray()
    override fun createEncoder(codec: VideoCodecInfo): VideoEncoder? {
        if (codec.name != "H264") return null
        val encoder = factory.createEncoder(codec) ?: return null
        return object : VideoEncoder by encoder {
            // Reuse one allocation only after WebRTC releases its last reference.
            // Never block the codec if the previous frame is still in flight.
            private val spare = AtomicReference<ByteBuffer>()
            override fun encode(frame: VideoFrame, info: VideoEncoder.EncodeInfo): VideoCodecStatus {
                val key = frame.timestampNs / 1_000L
                if (epochs.beginEncode(key, generation()) == null) return VideoCodecStatus.NO_OUTPUT
                val status = encoder.encode(frame, info)
                if (status != VideoCodecStatus.OK) epochs.cancelEncode(key)
                return status
            }
            override fun initEncode(settings: VideoEncoder.Settings, callback: VideoEncoder.Callback) =
                encoder.initEncode(settings) { image, info ->
                    try {
                        val needed = image.buffer.remaining() + SkydiveFrames.HEADROOM
                        val storage = spare.getAndSet(null)?.takeIf { it.capacity() >= needed }
                            ?: ByteBuffer.allocateDirect(needed)
                        val timed = synchronized(clock) {
                            val (stamp, elapsed) = clock.next()
                            val data = SkydiveFrames.timedSample(image.buffer, stamp, elapsed, storage)
                            val timed = EncodedImage.builder().setBuffer(data) { spare.compareAndSet(null, storage) }
                                .setEncodedWidth(image.encodedWidth).setEncodedHeight(image.encodedHeight)
                                .setCaptureTimeNs(image.captureTimeNs).setRotation(image.rotation)
                                .setFrameType(image.frameType).setQp(image.qp).createEncodedImage()
                            try {
                                val epoch = epochs.completeEncode(image.captureTimeNs / 1_000L)
                                if (epoch != null && epoch >= 0) frame(epoch, stamp, image.encodedWidth, image.encodedHeight)
                                timed
                            } catch (failure: Throwable) {
                                timed.release()
                                throw failure
                            }
                        }
                        try {
                            callback.onEncodedFrame(timed, info)
                        } finally { timed.release() }
                    } catch (_: Exception) { failed() }
                }
        }
    }
}
