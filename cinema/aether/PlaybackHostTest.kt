package app.aether.player

import android.app.Application
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import app.aether.core.model.MediaId
import app.aether.core.model.Track
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test

class PlaybackHostTest {
    @Test fun movingBetweenStylesDoesNotReopenOrRestartMusic() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        var position = 12500L
        var wanted = true
        var attached = 0
        val taps = mutableListOf<String>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) {
                _, method, args ->
            when (method.name) {
                "addListener" -> { attached++; null }
                "removeListener" -> { attached--; null }
                "getCurrentTracks" -> Tracks.EMPTY
                "getBufferedPosition", "getCurrentPosition" -> position
                "getDuration" -> 180000L
                "getPlaybackState" -> Player.STATE_READY
                "isPlaying", "getPlayWhenReady" -> wanted
                "getShuffleModeEnabled" -> false
                "getRepeatMode" -> Player.REPEAT_MODE_OFF
                "getPlayerError" -> null
                "pause" -> { wanted = false; null }
                "play" -> { wanted = true; null }
                "seekTo" -> { position = args!![0] as Long; null }
                else -> error("Unexpected player call: " + method.name)
            }
        } as Player
        val queue = (1..30).map { Track(MediaId.of("ytm", "id$it"), "Song $it", emptyList()) }
        val connection = PlaybackConnection(Application(), scope)
        try {
            connection.inherit(player, { emptyList() }) { fail("Empty queue command") }
            assertFalse(connection.inherited)
            assertEquals(0, attached)
            repeat(500) {
                connection.inherit(player, { queue }) { cmd -> taps.add(cmd) }
                assertEquals(1, attached)
                assertEquals(queue, connection.state.value.queue)
                assertEquals(12500L + it, connection.positionNow())
                assertTrue(wanted)
                connection.toggle()
                assertFalse(wanted)
                connection.toggle()
                connection.seekTo(12501L + it)
                connection.next()
                connection.previous()
                connection.detachInherited()
                assertEquals(0, attached)
                assertTrue(wanted)
            }
            assertEquals(List(500) { listOf("next", "previous") }.flatten(), taps)
        } finally { scope.cancel() }
    }
}
