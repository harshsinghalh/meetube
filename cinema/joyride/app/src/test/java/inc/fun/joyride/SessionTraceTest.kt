package inc.`fun`.joyride.skydive

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SessionTraceTest {
    @Test fun staleCallbacksCannotActivateOrTerminateReplacementAndOneStopWins() {
        var time = 0L
        val history = SessionAttempts { time++ }
        val seed = Random(187)
        var stale: SessionTrace? = null
        repeat(1000) {
            val trace = checkNotNull(history.begin(5))
            assertNull(history.begin(5))
            assertTrue(trace.mark(Stage.CONSENT))
            assertTrue(trace.mark(Stage.GRANTED))
            assertFalse(history.claim(trace.number + 1, 5))
            assertTrue(history.claim(trace.number, 5))
            assertFalse(history.claim(trace.number, 5))
            assertFalse(trace.mark(Stage.LIVE))
            val events = listOf(Stage.CHANNEL, Stage.ANSWER, Stage.CREATED, Stage.LIVE, Stage.MIC,
                Stage.OFFER, Stage.VIDEO, Stage.ICE, Stage.SIGNALING, Stage.REMOTE_DESCRIPTION)
            for (stage in events.shuffled(seed)) {
                stale?.let {
                    assertFalse(it.mark(stage))
                    assertFalse(it.finish(Failure.UNKNOWN))
                }
                trace.mark(stage)
                assertTrue(trace.snapshot().length < 1500)
            }
            assertTrue(trace.finish(Failure.STOPPED))
            assertFalse(trace.finish(Failure.THROTTLED))
            assertNull(history.begin(5))
            trace.released()
            stale = trace
        }
    }

    @Test fun detailsRetainFirstFailureAndNoRemoteTextOrAccount() {
        val history = SessionAttempts { 42L }
        val trace = checkNotNull(history.begin(999888777))
        trace.mark(Stage.SIGNALING)
        trace.http(401)
        trace.mark(Stage.REFRESH)
        trace.http(400)
        assertTrue(trace.finish(Failure.TRANSPORT, Stage.SIGNALING))
        trace.http(200)
        trace.mark(Stage.CREATED)
        assertFalse(trace.finish(Failure.UNKNOWN))
        trace.released()
        val report = trace.snapshot()
        assertTrue(report.contains("cause=transport"))
        assertTrue(report.contains("stage=signaling"))
        assertTrue(report.contains("http=400"))
        assertTrue(report.contains("session_created=no"))
        assertTrue(report.contains("refreshed=yes"))
        assertTrue(report.contains("cleanup=done"))
        assertFalse(report.contains("999888777"))
        assertFalse(report.contains("200"))
    }

    @Test fun changedAccountInvalidatesLaunchAndFailedConsentNeverClaims() {
        val history = SessionAttempts { 33L }
        val trace = checkNotNull(history.begin(8))
        assertFalse(history.claim(trace.number, 8))
        trace.mark(Stage.GRANTED)
        assertFalse(history.claim(trace.number, 9))
        assertFalse(trace.mark(Stage.CREATED))
        assertEquals(Failure.ACCOUNT, trace.failure)
        val next = checkNotNull(history.begin(9))
        assertNotEquals(next.number, trace.number)
        assertFalse(history.claim(trace.number, 8))
    }

    @Test fun validOfferRequiresMatchingCreationAndNeverLosesConcurrentMilestones() {
        val trace = checkNotNull(SessionAttempts { 1L }.begin(0))
        trace.mark(Stage.OFFER)
        trace.mark(Stage.ANSWER)
        trace.mark(Stage.CHANNEL)
        assertFalse(trace.mark(Stage.LIVE))
        trace.mark(Stage.REMOTE_DESCRIPTION)
        trace.mark(Stage.CREATED)
        assertTrue(trace.mark(Stage.LIVE))
        assertFalse(trace.mark(Stage.LIVE))
        trace.mark(Stage.VIDEO)
        assertTrue(trace.snapshot().contains("session_created=yes active=yes"))
    }
}
