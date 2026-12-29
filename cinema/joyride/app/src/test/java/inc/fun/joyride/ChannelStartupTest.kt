package inc.`fun`.joyride.skydive

import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class ChannelStartupTest {
    private class Fixture {
        val alarms = mutableMapOf<Runnable,Long>()
        val failures = mutableListOf<Failure>()
        var captures = 0
        val gate = ChannelStartup({ ms, run -> alarms[run] = ms }, { alarms.remove(it) },
            { captures++ }, { failures += it })
    }

    @Test fun framingDoesNotChangeAuthorityOrCorruptABorrowedBuffer() {
        val event = """{"type":"session.created","session":{"id":"例"}}"""
        val bytes = event.toByteArray()
        val buf = ByteBuffer.allocateDirect(bytes.size + 4)
        buf.putInt(1)
        buf.put(bytes)
        buf.flip()
        buf.position(4)
        assertEquals(event, ChannelPacket.text(buf))
        assertEquals(4, buf.position())
        for (bad in listOf(ByteArray(0),byteArrayOf(123,-63,-1,125),byteArrayOf(123,0,125),
            "[]".toByteArray(), "video".toByteArray(), ("{"+" ".repeat(65535)+"}").toByteArray())) {
            assertNull(ChannelPacket.text(ByteBuffer.wrap(bad)))
        }
        val limit = "{"+" ".repeat(65534)+"}"
        assertEquals(limit, ChannelPacket.text(ByteBuffer.wrap(limit.toByteArray())))
    }

    @Test fun temporaryLossDuringStartupDefersCaptureAndCannotRestartIt() {
        repeat(1000) {
            val f = Fixture()
            f.gate.disconnected()
            val stale = f.alarms.keys.single()
            assertEquals(2000L, f.alarms[stale])
            f.gate.disconnected()
            assertEquals(1,f.alarms.size)
            if (it%2==0) f.gate.accepted()
            assertEquals(0,f.captures)
            f.gate.connected()
            if (it%2==1) assertEquals(0,f.captures)
            f.gate.accepted()
            stale.run()
            assertEquals(1,f.captures)
            assertTrue(f.alarms.isEmpty() && f.failures.isEmpty())
            f.gate.disconnected()
            assertEquals(listOf(Failure.INTERRUPTED), f.failures)
            f.gate.connected()
            assertEquals(1,f.captures)
        }
    }

    @Test fun transportFailureRacingDetailedRefusalCannotActivateOrFailTwice() {
        val f = Fixture()
        f.gate.terminal(Failure.CHANNEL)
        f.gate.terminal(Failure.PEER_FAILED)
        val grace = f.alarms.keys.single()
        assertEquals(200L,f.alarms[grace])
        f.gate.accepted()
        f.gate.connected()
        f.gate.stop()
        grace.run()
        assertTrue(f.failures.isEmpty())
        assertEquals(0,f.captures)
        val closed = Fixture()
        closed.gate.terminal(Failure.CHANNEL)
        closed.alarms.keys.single().run()
        closed.gate.accepted()
        assertEquals(listOf(Failure.CHANNEL),closed.failures)
        assertEquals(0,closed.captures)
    }

    @Test fun lostConnectionExpiresOnceAndStopRevokesPendingActivation() {
        for (stop in listOf(true,false)) {
            val f=Fixture()
            f.gate.disconnected()
            f.gate.accepted()
            val task=f.alarms.keys.single()
            if(stop) f.gate.stop()
            task.run()
            task.run()
            f.gate.connected()
            assertEquals(if(stop) emptyList() else listOf(Failure.LINK_LOST), f.failures)
            assertEquals(0,f.captures)
        }
    }

    @Test fun diagnosticContainsOnlyCountsAndFreezesOnStop() {
        val t=SessionAttempts { 6L }.begin(44339988)!!
        t.http(201)
        t.mark(Stage.ANSWER)
        t.mark(Stage.REMOTE_DESCRIPTION)
        t.mark(Stage.CHANNEL)
        t.received(true)
        t.received(false)
        t.link(false)
        t.link(true)
        t.finish(Failure.CHANNEL)
        t.released()
        val details=t.snapshot()
        assertTrue(details.contains("messages=2 binary=1"))
        assertTrue(details.contains("link_loss=1 recovered=1"))
        assertTrue(details.contains("session_created=no active=no"))
        t.link(false)
        t.received(true)
        assertEquals(details,t.snapshot())
        assertFalse(details.contains("44339988"))
    }
}
