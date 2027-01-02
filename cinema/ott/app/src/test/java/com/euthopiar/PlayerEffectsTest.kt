package com.euthopiar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w860dp-h390dp-land-xhdpi")
class PlayerEffectsTest {
    @Test fun englishAndExplicitCaptionChoicesPersist() {
        val repo = PreferencesRepository.getInstance(RuntimeEnvironment.getApplication())
        runBlocking(Dispatchers.IO) {
            assertEquals("en", repo.preferredSubtitleLanguage.first())
            for (code in listOf("hi","es","off","auto","en")) {
                repo.setPreferredSubtitleLanguage(code)
                assertEquals(code,repo.preferredSubtitleLanguage.first())
            }
        }
        for (label in listOf("eng","en-US","English (CC)"))
            assertTrue(PlaybackLanguageOptions.matchesLanguage(label,"en"))
        assertFalse(PlaybackLanguageOptions.matchesLanguage("hi-IN","en"))
        assertFalse(PlaybackLanguageOptions.matchesLanguage("en","off"))
    }

    @Test fun accessibleDockAndScrubberSurviveSettingsChanges() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val prefs = activity.getSharedPreferences(HostHooks.OPTIONS, 0)
            val root = activity.window.decorView as ViewGroup
            val target = System.getenv("JOI_CAPTURES")
            // Optional integration run with the actual host renderer on the runtime classpath.
            if (System.getenv("OTT_HOST_RENDERER") == "1") {
                val type = Class.forName("com.newtube.mobile.cinema.SakugaTimeline")
                val renderer = type.getConstructor(android.content.SharedPreferences::class.java).newInstance(prefs)
                val draw = type.methods.single { it.name == "draw" }
                HostHooks.timeline = java.util.function.Supplier {
                    HostHooks.Timeline { canvas,w,h,dp,x,r,down,glow,motion ->
                        draw.invoke(renderer,canvas,w,h,dp,x,r,down,glow,motion)
                    }
                }
            }
            var position by mutableLongStateOf(24000)
            var commits = 0
            var clicks = 0
            val clicked = { clicks++; Unit }
            activity.setContent {
                WithEffects {
                    Column(Modifier.fillMaxSize().background(Color(0xff111524)).padding(24.dp),
                        verticalArrangement = Arrangement.Bottom) {
                        PlayerScrubber(position,100000,88000,false,0,
                            onScrubStart = {}, onScrubProgress = {},
                            onScrubEnd = { position = it; commits++ })
                        PlayerActionDock(true,PlayerSidePanelType.NONE,
                            onOpenEpisodes = clicked, onOpenSources = clicked,
                            onOpenAudio = clicked, onOpenSubtitles = clicked,
                            onOpenQuality = clicked, onOpenTuning = clicked,
                            onOpenPip = clicked, onOpenCast = clicked,
                            onOpenExternalPlayer = clicked, onOpenInfo = clicked,
                            subtitlesActive = true, currentPositionMs = position,durationMs = 100000)
                    }
                }
            }
            fun pump() = Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(460))
            fun nodes() = root.descendants.filterIsInstance<RootForTest>().flatMap {
                it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            }.toList()
            pump()
            val setter = nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.SetProgress)?.action }
            repeat(101) { i ->
                assertTrue(setter(i/100f))
                assertTrue(kotlin.math.abs(i*1000L-position)<=1)
            }
            assertEquals(101,commits)
            assertFalse(setter(Float.NaN))
            assertTrue(setter(.54f))
            pump()
            fun press(label: String, settle: Boolean = true) {
                val actions = nodes().mapNotNull { it.config.getOrNull(SemanticsActions.OnClick) }
                val matches = actions.filter { it.label == label }
                assertEquals("Action $label in ${actions.map { it.label }}", 1, matches.size)
                assertTrue(matches.single().action!!.invoke())
                if (settle) pump()
            }
            // Only the tested UI fills the export. Leave the test activity's title and
            // the unused space above the dock outside this canvas.
            val image = target?.let { Bitmap.createBitmap(root.width,460,Bitmap.Config.ARGB_8888) }
            var index = 0
            fun drawFrame(name: String? = null) {
                if (image == null || target == null) return
                val canvas = Canvas(image)
                canvas.translate(0f,(image.height - root.height).toFloat())
                root.draw(canvas)
                val file = File(target,"dock${index++}.png")
                file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
                if (name != null) file.copyTo(File(target,name),overwrite = true)
            }
            fun idleFrames(count: Int) = repeat(count) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40))
                drawFrame()
            }
            idleFrames(7)
            drawFrame("ott-controls.png")
            press("Expand dock",false)
            idleFrames(16)
            // Exercise a real pointer sequence, including a reversal. Only the release commits.
            val track = nodes().single { it.config.getOrNull(SemanticsActions.SetProgress) != null }.boundsInWindow
            val start = SystemClock.uptimeMillis()
            fun dispatch(action: Int, fraction: Float, delayMs: Long = 40L) {
                val event = MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,
                    track.left + track.width * fraction,track.center.y,0)
                try {
                    assertTrue(activity.dispatchTouchEvent(event))
                } finally {
                    event.recycle()
                }
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(delayMs))
            }
            dispatch(MotionEvent.ACTION_DOWN,.35f)
            for (n in 1..32) {
                val fraction = if (n<=20) .35f+n*.025f else .85f-(n-20)*.03f
                dispatch(MotionEvent.ACTION_MOVE,fraction)
                drawFrame(if (n==12) "ott-scrub.png" else null)
            }
            assertEquals(102,commits)
            dispatch(MotionEvent.ACTION_UP,.49f)
            assertEquals(103,commits)
            assertTrue(kotlin.math.abs(position - 49000L) <= 100)
            idleFrames(8)
            press("Collapse dock",false)
            idleFrames(16)
            for (mode in listOf(false,true)) {
                prefs.edit().putBoolean("glass",mode).putBoolean("motion",mode).commit()
                pump()
                for (id in listOf(R.string.myott_player_audio_tracks_desc,R.string.myott_player_subtitles_desc,
                    R.string.myott_player_video_quality_desc,R.string.myott_player_stream_sources_desc,
                    R.string.myott_player_episodes,R.string.myott_player_settings_desc)) press(activity.getString(id))
            }
            assertEquals(12,clicks)

            // Moving an action to the second row must preserve exactly one live handler.
            val audio = activity.getString(R.string.myott_player_audio_tracks_desc)
            fun count(label: String) = nodes().count {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == label
            }
            prefs.edit().putBoolean("audioFirst",false).putBoolean("seekTap",false)
                .putInt("buttonSize",2).putInt("buttonShape",2).commit()
            pump()
            assertEquals(0,count(audio))
            press("Expand dock",false)
            idleFrames(20)
            assertEquals(1,count(audio))
            assertEquals(1,count("Customize My OTT"))
            press(audio,false)
            assertEquals(13,clicks)
            // AnimatedVisibility retains the exiting subtree until the end of its
            // transition. Step the virtual frame clock through collapse before
            // verifying that the action has left the accessibility tree.
            idleFrames(20)
            assertEquals(1,count("Expand dock"))
            assertEquals(0,count(audio))
            image?.recycle()

            val before = commits
            dispatch(MotionEvent.ACTION_DOWN,.13f)
            dispatch(MotionEvent.ACTION_UP,.13f)
            assertEquals(before,commits)
            dispatch(MotionEvent.ACTION_DOWN,.13f)
            dispatch(MotionEvent.ACTION_MOVE,.37f)
            dispatch(MotionEvent.ACTION_MOVE,.73f)
            dispatch(MotionEvent.ACTION_UP,.73f)
            assertEquals(before+1,commits)
            assertTrue(kotlin.math.abs(position - 73000L) <= 100)

            // Simulate 10 seconds at 120 inputs/sec through Compose. Every sweep
            // reverses direction twice. Only the last move before lift may seek.
            ShadowChoreographer.setFrameDelay(Duration.ofNanos(8_333_333))
            repeat(10) { cycle ->
                val old = commits
                var last = 0f
                repeat(120) { sample ->
                    val x = if (sample<40) .05f+.90f*sample/40
                        else if (sample<80) .95f-.90f*(sample-40)/40
                        else .05f+.90f*(sample-80)/40
                    val fraction = if (cycle%2==0) x else 1-x
                    val action = when (sample) {
                        0 -> MotionEvent.ACTION_DOWN
                        119 -> MotionEvent.ACTION_UP
                        else -> MotionEvent.ACTION_MOVE
                    }
                    dispatch(action,fraction, if (sample%3==2) 9L else 8L)
                    if (sample<119) {
                        assertEquals(old, commits)
                        last=fraction
                    }
                }
                assertEquals(old+1,commits)
                assertTrue(kotlin.math.abs(position-last*100000f)<=100f)
            }
            pump()
        }
    }
}

// The guest library forks once per class. A second Compose activity in the
// same worker otherwise inherits the previous paused Choreographer.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w860dp-h390dp-land-xhdpi")
class PlayerEffectsTopBarTest {
    @Test fun assistantSharesTopBarAndLeavesNoTargetWhenLockedScrubbingOrHidden() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        val previous = HostHooks.hable
        val oldMixer = HostHooks.stems
        var mixes = 0
        var calls = 0
        try {
            HostHooks.stems = java.util.function.Function { activity ->
                android.view.View(activity).apply {
                    contentDescription = "StemFusion audio mixer"
                    setOnClickListener { mixes++ }
                }
            }
            HostHooks.hable = java.util.function.Function { activity ->
                android.view.View(activity).apply {
                    contentDescription = "Ask Hable"
                    setOnClickListener { calls++ }
                }
            }
            Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
                val activity = controller.get()
                val root = activity.window.decorView as ViewGroup
                var locked by mutableStateOf(false)
                var scrubbing by mutableStateOf(false)
                var visible by mutableStateOf(true)
                activity.setContent {
                    WithEffects {
                        PlayerTopBar(visible = visible, isScrubbing = scrubbing,
                            title = "A long video title ".repeat(15), subtitle = null,
                            isTvSeries = false, seasonNumber = null, episodeNumber = null,
                            isScreenLocked = locked, onToggleLock = {}, isPipSupported = true,
                            onEnterPip = {}, onBack = {})
                    }
                }
                // Advance the paused Compose clock one frame at a time. A single jump
                // can start the exit tween without running its completion frame.
                fun pump() = repeat(23) {
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
                }
                fun mixer() = root.descendants.filter { it.contentDescription == "StemFusion audio mixer" }.toList()
                fun buttons() = root.descendants.filter { it.contentDescription == "Ask Hable" }.toList()
                pump()
                val hit = buttons().single()
                assertEquals(96,hit.width)
                assertTrue(hit.performClick())
                assertEquals(1,calls)
                val stem = mixer().single()
                assertEquals(96,stem.width)
                val first = IntArray(2)
                val second = IntArray(2)
                hit.getLocationInWindow(first)
                stem.getLocationInWindow(second)
                assertTrue(kotlin.math.abs(first[0]-second[0]) >= stem.width)
                assertTrue(stem.performClick())
                assertEquals(1,mixes)
                val labels = root.descendants.filterIsInstance<RootForTest>().flatMap {
                    it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                }.mapNotNull { it.config.getOrNull(SemanticsActions.OnClick)?.label }.toList()
                assertTrue(labels.contains("Picture in Picture"))
                assertTrue(labels.contains(activity.getString(R.string.myott_player_cast_external_desc)))
                assertTrue(labels.contains(activity.getString(R.string.myott_player_lock_desc)))
                locked = true
                pump()
                assertTrue(buttons().isEmpty())
                assertTrue(mixer().isEmpty())
                locked = false
                scrubbing = true
                pump()
                assertTrue(buttons().isEmpty())
                assertTrue(mixer().isEmpty())
                scrubbing = false
                pump()
                assertEquals(1,buttons().size)
                visible = false
                pump()
                assertTrue(buttons().isEmpty())
                assertTrue(mixer().isEmpty())
            }
        } finally {
            HostHooks.hable = previous
            HostHooks.stems = oldMixer
        }
    }
}

// Keep the 120 Hz virtual display separate from the 50 Hz accessibility
// test. Each guest test class owns one Activity and paused Choreographer.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w860dp-h390dp-land-xhdpi")
class RollingPlaybackControlsTest {
    @Test fun visibleControlsTrackFastPlaybackAndStayInteractive() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofNanos(8_333_333))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val root = activity.window.decorView as ViewGroup
            val clock = mutableStateOf(PlaybackProgressState(0L, 90_000L, 100_000L))
            var audioClicks = 0
            var committed = -1L
            var parentPasses = 0
            activity.setContent {
                CompositionLocalProvider(LocalEffects provides Effects(mapOf("audioFirst" to true, "clock" to true))) {
                    Column(Modifier.fillMaxSize().background(Color(0xff111524)).padding(24.dp),
                        verticalArrangement = Arrangement.Bottom) {
                        SideEffect { parentPasses++ }
                        PlayerBottomControls(
                            visible = true, isScrubbing = false,
                            currentPositionMs = 0L, durationMs = 100_000L, bufferedPositionMs = 90_000L,
                            scrubPositionMs = 0L, playbackSpeed = 2f, isTvSeries = true, hasNextEpisode = true,
                            mediaTitle = "Playback check", episodeTitle = "Controls",
                            onScrubStart = {}, onScrubProgress = {}, onScrubEnd = { committed = it },
                            onOpenSpeed = {}, onOpenAudioSubtitles = { audioClicks++ },
                            onOpenSettings = {}, onNextEpisode = {}, progressClock = clock
                        )
                    }
                }
            }
            fun advance(ms: Long) = Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
            fun nodes() = root.descendants.filterIsInstance<RootForTest>().flatMap {
                it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            }.toList()
            val audio = activity.getString(R.string.myott_player_audio_tracks_desc)
            advance(600)
            val startPasses = parentPasses
            // 120 synthetic updates per second at double playback speed. This measures state handling,
            // not hardware frame timing. Read both leaves and invoke a real action after each second.
            repeat(3) { second ->
                repeat(120) { sample ->
                    val position = (second * 120 + sample + 1) * 2000L / 120
                    clock.value = PlaybackProgressState(position, 90_000, 100_000)
                    advance(if (sample % 3 == 2) 9 else 8)
                }
                advance(40)
                val current = nodes()
                val expected = (second + 1) * 2000L
                val range = current.firstNotNullOf { it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) }
                assertEquals(expected / 100_000f, range.current, .0001f)
                val labels = current.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                assertTrue("Expected elapsed time, got $labels", labels.any { it.text == formatTimecode(expected) })
                val action = current.mapNotNull { it.config.getOrNull(SemanticsActions.OnClick) }.single { it.label == audio }
                assertTrue(action.action!!.invoke())
                assertEquals(second + 1, audioClicks)
            }
            assertEquals("Progress leaked into the parent controls", startPasses, parentPasses)
            val seek = nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.SetProgress)?.action }
            assertTrue(seek(.75f))
            assertEquals(75_000L, committed)
            System.getenv("JOI_CAPTURES")?.let { folder ->
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                root.draw(Canvas(bitmap))
                File(folder, "ott-visible-controls.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
        }
    }
}
