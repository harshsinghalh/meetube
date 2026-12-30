package inc.`fun`.joyride.skydive

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import org.json.JSONObject

class ProtocolTest {
    @Test fun rotationPreservesCaptureBudgetAndEvenDimensions() {
        assertEquals(540 to 1212, SkydiveVideo.captureSize(1080, 2426))
        assertEquals(1212 to 540, SkydiveVideo.captureSize(2426, 1080))
        assertEquals(540 to 540, SkydiveVideo.captureSize(1080, 1080))
    }

    @Test fun signalingRecognizesOnlyExplicitUsageLimits() {
        fun limited(status: Int, body: String) =
            SkydiveSignaling.Status(status, body.byteInputStream()).usageLimited()
        assertTrue(limited(429, """{"error":{"type":"usage_limit_reached"}}"""))
        assertFalse(limited(400, """{"code":"rate_limit_exceeded"}"""))
        assertFalse(limited(429, """{"error":{"code":"input_size_limit_exceeded"}}"""))
        assertFalse(limited(429, """{"message":"rate_limit_exceeded"}"""))
        assertFalse(limited(429, "Too many requests"))
        assertFalse(limited(403, """{"code":"rate_limit_exceeded"}"""))
        assertFalse(SkydiveSignaling.Status(429, null).usageLimited())
    }

    @Test fun accessDenialIsSeparateFromLoginAndTransportErrors() {
        fun denied(code: Int, detail: String = "") =
            SkydiveSignaling.Status(code, detail.byteInputStream()).accessDenied()
        assertTrue(denied(403))
        assertTrue(denied(400, "skydive_not_enabled"))
        assertFalse(denied(400, "Your account does not have access"))
        assertFalse(denied(400, "You don't have access to Skydive"))
        assertFalse(denied(401))
        assertFalse(denied(429))
        assertFalse(denied(400, "invalid access token"))
        assertFalse(denied(400, "unsupported platform"))
    }

    @Test fun burstFramesWaitForTheNextRealMillisecond() {
        var ns = 0L
        val waits = mutableListOf<Long>()
        val clock = PictureClock({ ns }, { waits.add(it); ns += it }, 4_000_000_000_000L)
        ns = 591_100_000
        val first = clock.next()
        ns = 591_920_000
        val second = clock.next()
        assertEquals(first.first + 1, second.first)
        assertEquals(592_000L, second.second)
        assertEquals(listOf(80_000L), waits)
        ns = 625_000_000
        assertEquals(4_000_000_000_625L, clock.next().first)
        assertEquals(1, waits.size)
    }

    @Test fun earlyWakeStillMatchesTheEmbeddedTimestamp() {
        var ns = 0L
        var wakes = 0
        val clock = PictureClock({ ns }, { if (wakes++ > 0) ns += it }, 3_950_123_456_788L)
        clock.next()
        val (stamp, elapsed) = clock.next()
        assertEquals(2, wakes)
        val sample = SkydiveFrames.timedSample(ByteBuffer.wrap(byteArrayOf(0,0,1,101,1)), stamp, elapsed)
        sample.position(23)
        val seconds = sample.int.toLong() and 0xffffffffL
        val millis = ((sample.int.toLong() and 0xffffffffL) * 1000) shr 32
        assertEquals(stamp, seconds * 1000 + millis)
    }

    @Test fun timing() {
        val prefix = byteArrayOf(0,0,0,1,103,12,0,0,1,104,4)
        val slice = byteArrayOf(0,0,0,1,101,99,11)
        val input = ByteBuffer.wrap(prefix + slice)
        val sample = SkydiveFrames.timedSample(input, 3_950_123_456_789, 0L)
        val bytes = ByteArray(sample.remaining()).also { sample.get(it) }
        assertArrayEquals(prefix + byteArrayOf(0,0,0,1,6,5,40), bytes.copyOf(prefix.size+7))
        assertArrayEquals(slice, bytes.takeLast(slice.size).toByteArray())
        assertEquals(0, input.position())
        val time = ByteBuffer.wrap(bytes, prefix.size + 5 + 18, 8)
        assertEquals(3950123456L, time.int.toLong() and 0xffffffffL)
        assertEquals(789L, ((time.int.toLong() and 0xffffffffL) * 1000) shr 32)
    }
    @Test fun reusedBufferExposesOnlyThisFrame() {
        val storage = ByteBuffer.allocateDirect(4096)
        val prefix = byteArrayOf(0, 0, 1, 101)
        val large = ByteBuffer.wrap(prefix + ByteArray(1200) { 49 })
        SkydiveFrames.timedSample(large, 1050, 18, storage)
        val input = ByteBuffer.wrap(prefix + byteArrayOf(21, 7))
        val fresh = SkydiveFrames.timedSample(input, 2000, 0)
        val reused = SkydiveFrames.timedSample(input, 2000, 0, storage)
        assertEquals(fresh, reused)
        assertTrue(reused.isDirect)
        assertEquals(fresh.remaining(), reused.capacity())
    }
    @Test fun signaling() {
        val offer = SkydiveSignaling.offer("sdp")
        assertEquals("skydive", offer.getJSONObject("session").getString("type"))
        assertEquals(0, offer.getJSONObject("transport").getInt("dcid"))
        val basic = SkydiveSignaling.offer("sdp", true, true)
        val caps = basic.getJSONObject("session").getJSONObject("computer")
        assertEquals("android", caps.getString("platform"))
        assertTrue(caps.getJSONObject("timing").getBoolean("client_action_freshness"))
        assertEquals(2, caps.length())
        assertEquals(0, basic.getJSONObject("transport").getInt("dcid"))
        val ink = SkydiveSignaling.offer("sdp", true)
        for (request in listOf(offer, ink)) {
            assertEquals("android", request.getJSONObject("session").getJSONObject("computer").getString("platform"))
        }
        fun drawing(o: JSONObject) = o.getJSONObject("session").getJSONObject("computer")
            .getJSONObject("drawing").getJSONArray("supported")
        assertEquals(0, drawing(offer).length())
        assertEquals(2, drawing(ink).length())
        assertEquals("ink", drawing(ink).getString(0))
        assertEquals("annotations.clear", drawing(ink).getString(1))
        val answer = JSONObject("""{"session":{"id":"a"},"transport":{"type":"webrtc","sdp":"v=0"}}""")
        assertEquals("a", SkydiveSignaling.parse(answer).id())
        answer.getJSONObject("transport").put("dcid", 1)
        assertThrows(java.io.IOException::class.java) { SkydiveSignaling.parse(answer) }
    }

    private val portrait = ResizeSpec(0, 540 to 1170)

    @Test fun idleRepeatUsesDeliveryTimeAndKeepsRealFrameCadence() {
        var mono = 10_000_000_000L
        val gate = FrameKeepalive(nowNs = { mono })
        val raw = 500_000_000_000L
        assertEquals(AdmittedFrame(7, mono, false), gate.admit(raw, 540, 1170, 7, portrait))
        // Neither an unexpected duplicate nor a busy texture should disarm the timer.
        assertNull(gate.admit(raw, 540, 1170, 7, portrait))
        assertFalse(gate.requestForce(7, portrait, textureInUse = true))
        assertTrue(gate.shouldArm(7, portrait))

        mono += 1_000_000_000L
        assertTrue(gate.requestForce(7, portrait, textureInUse = false))
        assertEquals(AdmittedFrame(7, mono, true), gate.admit(raw, 540, 1170, 7, portrait))
        mono += 200_000_000L
        assertEquals(AdmittedFrame(7, mono, false), gate.admit(raw + 900_000_000L, 540, 1170, 7, portrait))
    }

    @Test fun blockedFramesNeverArmOrRearmTheTimer() {
        val gate = FrameKeepalive()
        assertNull(gate.admit(100, 540, 1170, -1, portrait))
        assertNull(gate.admit(100, 540, 1170, 7, portrait))
        assertFalse(gate.shouldArm(7, portrait))
        assertNotNull(gate.admit(101, 540, 1170, 7, portrait))
        assertNull(gate.admit(102, 540, 1170, -1, portrait))
        assertFalse(gate.requestForce(8, portrait, textureInUse = false))
        assertNull(gate.admit(102, 540, 1170, 8, portrait))
    }

    @Test fun realDrawWinsAgainstSameWindowForceAndTrailingDuplicate() {
        val gate = FrameKeepalive()
        gate.admit(100, 540, 1170, 7, portrait)
        assertTrue(gate.requestForce(7, portrait, textureInUse = false))
        assertFalse(gate.admit(101, 540, 1170, 7, portrait)!!.repeated)
        assertNull(gate.admit(101, 540, 1170, 7, portrait))
        assertTrue(gate.shouldArm(7, portrait))
    }

    @Test fun pendingForceCannotCrossGenerationEvenWithANewerBuffer() {
        for (raw in listOf(100L, 101L)) {
            val gate = FrameKeepalive()
            gate.admit(100, 540, 1170, 7, portrait)
            assertTrue(gate.requestForce(7, portrait, textureInUse = false))
            assertNull(gate.admit(raw, 540, 1170, 8, portrait))
            assertNull(gate.admit(raw, 540, 1170, 8, portrait))
            assertFalse(gate.shouldArm(8, portrait))
            assertNotNull(gate.admit(raw + 1, 540, 1170, 8, portrait))
            assertTrue(gate.shouldArm(8, portrait))
        }
    }

    @Test fun equalSizeResizeStillRetiresOutstandingForce() {
        val formats = ResizeFence(portrait.size)
        val gate = FrameKeepalive()
        gate.admit(100, 540, 1170, 7, formats.current)
        assertTrue(gate.requestForce(7, formats.current, textureInUse = false))
        val spec = formats.request(portrait.size)
        assertNull(formats.current)
        gate.invalidate()
        formats.apply(spec) { fail("Unnecessary format change") }
        assertEquals(1L, formats.current!!.epoch)
        assertNull(gate.admit(101, 540, 1170, 7, formats.current))
        assertNull(gate.admit(101, 540, 1170, 7, formats.current))
        assertNotNull(gate.admit(102, 540, 1170, 7, formats.current))
    }

    @Test fun rawRegressionDisarmsWithoutLoweringHighWaterMark() {
        val gate = FrameKeepalive()
        gate.admit(100, 540, 1170, 7, portrait)
        assertNull(gate.admit(99, 540, 1170, 7, portrait))
        assertFalse(gate.shouldArm(7, portrait))
        assertNull(gate.admit(100, 540, 1170, 7, portrait))
        assertNotNull(gate.admit(101, 540, 1170, 7, portrait))
    }

    @Test fun olderResizeCompletionCannotOpenANewerFence() {
        val formats = ResizeFence(portrait.size)
        val first = formats.request(1170 to 540)
        lateinit var second: ResizeSpec
        formats.apply(first) { second = formats.request(portrait.size) }
        assertEquals(first, formats.applied)
        assertNull(formats.current)
        formats.apply(second) {}
        assertEquals(second, formats.current)
    }

    @Test fun firstMatchingDrawAfterResizeCanArmImmediately() {
        val formats = ResizeFence(portrait.size)
        val gate = FrameKeepalive()
        gate.admit(100, 540, 1170, 7, formats.current)
        val spec = formats.request(1170 to 540)
        assertFalse(gate.requestForce(7, formats.current, textureInUse = false))
        assertNull(gate.admit(101, 540, 1170, 8, formats.current))
        formats.apply(spec) { assertNull(formats.current) }
        assertNotNull(gate.admit(102, 1170, 540, 8, formats.current))
        assertTrue(gate.requestForce(8, formats.current, textureInUse = false))
        assertTrue(gate.admit(102, 1170, 540, 8, formats.current)!!.repeated)
        assertNull(gate.admit(103, 540, 1170, 8, formats.current))
        assertFalse(gate.shouldArm(8, formats.current))
    }

    @Test fun failedResizeLeavesFenceClosed() {
        val formats = ResizeFence(portrait.size)
        val spec = formats.request(1170 to 540)
        assertThrows(IllegalStateException::class.java) {
            formats.apply(spec) { error("Display unavailable") }
        }
        assertEquals(portrait, formats.applied)
        assertNull(formats.current)
    }

    @Test fun captureEpochsRejectsStaleQueuedFramesAndPreservesOriginalEpoch() {
        val epochs = CaptureEpochs(maxEntries = 4)
        // Non-increasing or negative registrations are rejected.
        assertFalse(epochs.register(1000L, -1L))
        assertTrue(epochs.register(1000L, 7L))
        assertFalse(epochs.register(1000L, 7L))
        assertFalse(epochs.register(999L, 7L))

        // Queued frame captured at 7 is rejected at encode when generation advances to 8.
        assertNull(epochs.beginEncode(1000L, currentGeneration = 8L))

        // Frame encoded at 7 completes with original epoch 7 even if generation later advances to 8.
        assertTrue(epochs.register(2000L, 7L))
        assertEquals(7L, epochs.beginEncode(2000L, currentGeneration = 7L))
        assertEquals(7L, epochs.completeEncode(2000L))
        assertNull(epochs.completeEncode(2000L))

        // Newer encode prunes skipped older pending frames, and cancelEncode cleans up in-flight.
        assertTrue(epochs.register(3000L, 8L))
        assertTrue(epochs.register(4000L, 8L))
        assertEquals(8L, epochs.beginEncode(4000L, currentGeneration = 8L))
        assertNull(epochs.beginEncode(3000L, currentGeneration = 8L))
        epochs.cancelEncode(4000L)
        assertNull(epochs.completeEncode(4000L))

        // Capacity bound evicts oldest entries.
        for (i in 1..6) assertTrue(epochs.register(5000L + i * 100L, 9L))
        assertNull(epochs.beginEncode(5100L, currentGeneration = 9L))
        assertNull(epochs.beginEncode(5200L, currentGeneration = 9L))
        assertEquals(9L, epochs.beginEncode(5300L, currentGeneration = 9L))
    }
}
