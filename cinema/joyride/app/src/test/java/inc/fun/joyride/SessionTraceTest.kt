package inc.`fun`.joyride.skydive

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SessionTraceTest {
    @Test fun channel201RejectionRecordsOnlySafeFieldNamesAndNeverMarksLive() {
        for (field in listOf("platform", "keyboard", "sensitive/private")) {
            val history = SessionAttempts { 3330L }
            val t = checkNotNull(history.begin(4, basic = true))
            t.http(201)
            t.mark(Stage.ANSWER)
            t.mark(Stage.PROTOCOL)
            t.mark(Stage.CHANNEL)
            t.received(false)
            t.validation("invalid_value", field)
            assertTrue(t.finish(Failure.SCHEMA))
            t.released()
            val report = t.snapshot()
            assertTrue(report.contains("session_created=no active=no"))
            assertTrue(report.contains("request=basic input=voice"))
            assertTrue(report.contains("http=201"))
            assertFalse(report.contains("sensitive"))
            assertTrue(report.contains("field=" + if ('/' in field) "other" else field))
        }
    }

    @Test fun basicRecoveryRequiresAnExplicitOptionalRejectionAndCompleteCleanup() {
        fun failed(field: String, kind: String = "invalid_value", basic: Boolean = false, text: String = "",
                   cleaned: Boolean = true, failure: Failure = Failure.SCHEMA): SessionTrace {
            val trace = checkNotNull(SessionAttempts { 0L }.begin(1, text, basic))
            trace.validation(kind, field)
            trace.finish(failure)
            assertFalse(trace.canTryBasic())
            trace.released(cleaned)
            return trace
        }
        for (field in listOf("keyboard", "drawing", "reasoning_effort", "command_extensions", "previews")) {
            assertTrue(failed(field, "unknown_parameter").canTryBasic())
            assertTrue(failed(field, "invalid_parameter").canTryBasic())
            assertFalse(failed(field, "missing_required_parameter").canTryBasic())
            assertFalse(failed(field, text = "do not replay").canTryBasic())
            assertFalse(failed(field, basic = true).canTryBasic())
            assertFalse(failed(field, cleaned = false).canTryBasic())
            assertFalse(failed(field, failure = Failure.ACCESS).canTryBasic())
        }
        for (field in listOf("platform", "timing", "transport", "other", "private")) {
            assertFalse(failed(field).canTryBasic())
        }
    }

    @Test fun textIsSingleUseAndNeverLeaksAcrossCallbacksOrAccounts() {
        val history = SessionAttempts { 100L }
        repeat(1000) { index ->
            val text = "Private task $index"
            val trace = checkNotNull(history.begin(1, text))
            assertFalse(trace.voice)
            assertNull(trace.takeTask())
            assertFalse(trace.snapshot().contains(text))
            trace.mark(Stage.GRANTED)
            when (index % 3) {
                0 -> assertFalse(history.claim(trace.number, 2))
                1 -> trace.finish(Failure.CANCELLED)
                2 -> {
                    assertTrue(history.claim(trace.number, 1))
                    assertEquals(text, trace.takeTask())
                    trace.finish(Failure.STOPPED)
                }
            }
            assertNull(trace.takeTask())
            assertFalse(trace.snapshot().contains(text))
            trace.released()
        }
        val voice = checkNotNull(history.begin(1))
        assertTrue(voice.voice)
        voice.mark(Stage.GRANTED)
        assertTrue(history.claim(voice.number, 1))
        assertEquals("", voice.takeTask())
    }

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
