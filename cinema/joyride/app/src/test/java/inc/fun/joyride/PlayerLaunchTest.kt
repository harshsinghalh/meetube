package inc.`fun`.joyride

import org.junit.Assert.*
import org.junit.Test

class PlayerLaunchTest {
    @Test fun onlyANewExplicitTapCanAskForConsent() {
        val launch = PlayerLaunch()
        for (tap in listOf(false, true)) for (restored in listOf(false, true))
            for (history in listOf(false, true)) for (ready in listOf(false, true)) {
                launch.received(tap, restored, history, now = 1000)
                assertEquals(tap && !restored && !history && ready, launch.take(1020, ready))
                assertFalse(launch.take(1040, ready = true))
            }
    }

    @Test fun skippingSetupOrReturningLateDropsTheRequest() {
        val launch = PlayerLaunch()
        launch.received(true, false, false, now = 50)
        launch.cancel()
        assertFalse(launch.take(60, ready = true))
        launch.received(true, false, false, now = 100)
        assertFalse(launch.take(180_100, ready = true))
    }

    @Test fun duplicateLifecycleEventsNeverReplayAStart() {
        val launch = PlayerLaunch()
        repeat(10_000) { tap ->
            val now = tap * 10L
            launch.received(true, false, false, now)
            assertTrue(launch.take(now, ready = true))
            repeat(10) { assertFalse(launch.take(now + it, ready = true)) }
        }
    }
}
