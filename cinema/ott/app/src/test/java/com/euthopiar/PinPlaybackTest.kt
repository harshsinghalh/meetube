package com.euthopiar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.core.view.descendants
import com.euthopiar.core.model.StreamSource
import com.euthopiar.data.preferences.PreferencesRepository
import com.euthopiar.ui.player.*
import java.io.File
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w860dp-h480dp-land-xhdpi")
class PinPlaybackTest {
    private fun stream(id: String, sub: String = "North", provider: String = "Studio") = ServerSourceOption(
        id = id, serverName = "$provider › $sub", primaryServer = provider, subServer = sub,
        streamSource = StreamSource(url = "https://example.invalid/$id?token=ephemeral", matchScore = .95)
    )

    @Test fun onlyStableDisplayNamesAndExplicitLanguagesArePinnable() {
        assertEquals("Studio › North", PlaybackPins.serverKey(stream("one", "North (1080p)")))
        assertEquals("Studio", PlaybackPins.serverKey(stream("one", "1080p")))
        assertEquals("भारत › दिल्ली", PlaybackPins.serverKey(stream("one", "दिल्ली", "भारत")))
        for (unsafe in listOf("Source 4", "1080p", "Default", "https://example.org/key", "X?auth=a", "")) {
            val candidate = stream("x", provider = unsafe).copy(serverName = unsafe)
            assertNull(unsafe, PlaybackPins.serverKey(candidate))
        }
        assertNull(PlaybackPins.serverKey(stream("offline_cache")))
        assertNull(PlaybackPins.serverKey(stream("one").copy(isCloudStream = true)))
        assertNull(PlaybackPins.serverKey(stream("one", "server?token=private")))
        assertEquals("hi", PlaybackPins.language("hin", null))
        assertEquals("en", PlaybackPins.language("en-US", null))
        assertEquals("en", PlaybackPins.language("und", "English (CC)"))
        assertEquals("es", PlaybackPins.language(null, "Español"))
        assertEquals("fr", PlaybackPins.language(null, "French [CC] #2"))
        assertEquals("de", PlaybackPins.language("German · Forced", null))
        assertNull(PlaybackPins.language("und", "Track 2"))
        assertNull(PlaybackPins.language(null, "unknown.eng.video.srt"))
    }

    @Test fun distinctPinsSurvivePartialWritesAndUnpinning() = runBlocking(Dispatchers.IO) {
        val repo = PreferencesRepository.getInstance(RuntimeEnvironment.getApplication())
        val initial = repo.playbackPins.first()
        try {
            repo.setPlaybackPins("hi", "en", "Studio › North")
            assertEquals(PlaybackPins("hi", "en", "Studio › North"), repo.playbackPins.first())
            repo.setPlaybackPins(null, "off", null)
            assertEquals("off", repo.preferredSubtitleLanguage.first())
            assertEquals("hi", repo.preferredAudioLanguage.first())
            assertEquals("Studio › North", repo.pinnedServer.first())
            val before = repo.playbackPins.first()
            val refused = runCatching { repo.setPlaybackPins("en", null, "https://example.org/?token=secret") }
            assertTrue(refused.exceptionOrNull() is IllegalArgumentException)
            assertEquals(before, repo.playbackPins.first())
            repo.setPlaybackPins("auto", "auto", "")
            assertEquals(PlaybackPins("auto", "auto", ""), repo.playbackPins.first())
        } finally {
            repo.setPlaybackPins(initial.audio, initial.caption, initial.server)
        }
    }

    @Test fun renewedStreamsKeepTheirServerWithoutDefeatingHealthChecks() {
        val pins = PlaybackPins(server = PlaybackPins.serverKey(stream("first"))!!)
        val fallback = stream("local", "South")
        val cloud = stream("cloud").copy(isCloudStream = true)
        val down = stream("offline").copy(healthCategory = ServerHealthCategory.UNWATCHABLE)
        repeat(1200) { index ->
            val next = stream("episode$index", "north", "STUDIO")
            val all = listOf(fallback, down, next, cloud)
            assertEquals(listOf(next), pins.pool(all, emptySet()))
            assertEquals(listOf(fallback), pins.pool(all, setOf(next.id)))
            assertEquals(listOf(fallback), pins.pool(listOf(fallback, cloud), emptySet()))
            assertTrue(pins.pool(listOf(cloud, next), setOf(next.id)).isEmpty())
            assertTrue(pins.shouldUpgrade(fallback, next, frameRendered = false, higherScore = false))
            assertFalse(pins.shouldUpgrade(fallback, next, frameRendered = true, higherScore = true))
            assertFalse(pins.shouldUpgrade(next, fallback, frameRendered = false, higherScore = true))
            assertTrue(PlaybackPins().shouldUpgrade(next, fallback, frameRendered = false, higherScore = true))
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun playerRowsAndHiddenControlsHaveIndependentActions() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        Robolectric.buildActivity(ComponentActivity::class.java).apply {
            get().requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        }.setup().use { controller ->
            val activity = controller.get()
            val repo = PreferencesRepository.getInstance(activity)
            val old = runBlocking(Dispatchers.IO) { repo.playbackPins.first() }
            val root = activity.window.decorView as ViewGroup
            val cc = activity.getString(R.string.myott_player_subtitles_desc)
            val server = stream("one")
            val hindi = AudioTrackOption(id = "h", label = "Hindi", language = "hi")
            val english = SubtitleOption("e", "English", "eng")
            val base = PlayerUiState(isLoading = false, controlsVisible = false)
            var state by mutableStateOf(base)
            var covered by mutableStateOf(false)
            var pinned: Pair<PinKind, String>? = null
            var selectedRows = 0
            var opens = 0
            fun pump() = Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(460))
            fun actions() = root.descendants.filterIsInstance<RootForTest>().flatMap {
                it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            }.mapNotNull { it.config.getOrNull(SemanticsActions.OnClick) }.toList()
            fun press(label: String) {
                val all = actions()
                val target = all.singleOrNull { it.label == label }
                assertNotNull("Expected one $label in " + all.map { it.label }, target)
                assertTrue(target!!.action!!.invoke())
                pump()
            }
            try {
                runBlocking(Dispatchers.IO) { repo.setPlaybackPins("en", "en", "Studio › North") }
                activity.setContent {
                    CompositionLocalProvider(LocalEffects provides Effects(mapOf("alwaysCaption" to true))) {
                        Box(Modifier.fillMaxSize().background(Color(0xff111524))) {
                            CaptionShortcut(state, covered, Modifier.align(Alignment.TopEnd)) { opens++ }
                            PinPanel({ kind, value -> pinned = kind to value }) {
                                PlayerSidePanel(
                                    activePanel = state.activeSidePanel, playbackSpeed = 1f, onSelectSpeed = {},
                                    audioTracks = listOf(hindi), selectedAudioTrack = hindi,
                                    onSelectAudioTrack = { selectedRows++ },
                                    subtitles = listOf(english), selectedSubtitle = english,
                                    onSelectSubtitle = { selectedRows++ },
                                    servers = listOf(server), selectedServer = server,
                                    onSelectServer = { selectedRows++ }, qualities = emptyList(),
                                    onSelectQuality = {}, onDismiss = {}
                                )
                            }
                        }
                    }
                }
                pump()
                press(cc)
                assertEquals(1, opens)
                for (hidden in listOf(base.copy(controlsVisible = true), base.copy(isScreenLocked = true),
                    base.copy(isScrubbing = true), base.copy(isLoading = true))) {
                    state = hidden
                    pump()
                    assertFalse(actions().any { it.label == cc })
                }
                state = base
                covered = true
                pump()
                assertFalse(actions().any { it.label == cc })
                covered = false
                fun panel(type: PlayerSidePanelType) {
                    state = base.copy(activeSidePanel = type)
                    repeat(3) { pump() }
                    assertFalse(actions().any { it.label == cc })
                    System.getenv("JOI_CAPTURES")?.let { dir ->
                        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                        root.draw(Canvas(bitmap))
                        File(dir, "ott-pins-" + type.name.lowercase() + ".png").outputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bitmap.recycle()
                    }
                }
                panel(PlayerSidePanelType.AUDIO)
                press("Pin Hindi audio for future playback")
                assertEquals(PinKind.AUDIO to "hi", pinned)
                panel(PlayerSidePanelType.SUBTITLES)
                press("Unpin English captions")
                assertEquals(PinKind.CAPTION to "auto", pinned)
                press("Pin captions off for future playback")
                assertEquals(PinKind.CAPTION to "off", pinned)
                panel(PlayerSidePanelType.SOURCES)
                press("Unpin Studio › North server")
                assertEquals(PinKind.SERVER to "", pinned)
                assertEquals(0, selectedRows)
            } finally {
                runBlocking(Dispatchers.IO) { repo.setPlaybackPins(old.audio, old.caption, old.server) }
            }
        }
    }
}
