package com.euthopiar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import com.euthopiar.data.preferences.PreferencesRepository
import com.euthopiar.ui.player.PlaybackLanguageOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.core.view.descendants
import java.io.File
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
class StudioTest {
    @Test fun onlyRecognizedOptionsReachTheHost() {
        val options = StudioCatalog.all
        assertEquals(StudioCatalog.sections.values.sumOf { it.size }, options.size)
        assertTrue(options.size >= 75)
        for (section in StudioCatalog.sections.values) {
            assertEquals(section,studioGroups(section).values.flatten())
        }
        val data = Bundle().apply {
            putString("account", "unrelated")
            putInt("weather",99)
            putInt("glass",1)
            putBoolean("where",true)
            putBoolean("shortcut",true)
        }
        assertTrue(StudioCatalog.filter(data).isEmpty)
        val defaults = StudioCatalog.normalize(emptyMap<String,Any>())
        assertEquals(0,defaults["where"])
        assertEquals(0,defaults["weather"])
        for ((id,item) in options) {
            assertEquals(item.initial,defaults[id])
            if (item.initial is Int) {
                assertTrue(item.initial in item.values.indices)
                for (n in item.values.indices) {
                    data.putInt(id,n)
                    assertEquals(n, StudioCatalog.filter(data).getInt(id,-1))
                }
                data.putInt(id,-1)
                assertFalse(StudioCatalog.filter(data).containsKey(id))
            } else {
                for (v in listOf(false,true)) {
                    data.putBoolean(id,v)
                    assertEquals(v, StudioCatalog.filter(data).getBoolean(id,!v))
                }
            }
            data.remove(id)
        }
    }

}

// Each screen gets a fresh Compose frame dispatcher. This module forks once per test
// class, so a pending focus or scroll animation cannot retain the next test's activity.
private class Screen(private val activity: ComponentActivity) {
    private val root = activity.findViewById<ViewGroup>(android.R.id.content)
    // Deliver pending snapshot notifications before advancing each frame. A single large
    // clock jump can leave the lazy list between removing the old rows and measuring new ones.
    fun pump() {
        repeat(5) {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40))
            root.descendants.filterIsInstance<RootForTest>().forEach { it.measureAndLayoutForTest() }
        }
    }
    fun nodes() = root.descendants.filterIsInstance<RootForTest>().flatMap {
        it.semanticsOwner.getAllSemanticsNodes(mergingEnabled=true)
    }.toList()
    private fun labels(node: SemanticsNode) =
        node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty() +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    fun labels(): List<String> = nodes().flatMap { labels(it) }
    fun press(title: String) {
        fun button() = nodes().firstOrNull { title in labels(it) && it.config.contains(SemanticsActions.OnClick) }
        waitUntil { button()!=null }
        val node = checkNotNull(button())
        assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
        pump()
    }
    fun search(value: String) {
        press("Search")
        waitUntil { nodes().any { it.config.contains(SemanticsActions.SetText) } }
        val field = nodes().single { it.config.contains(SemanticsActions.SetText) }
        assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
        pump()
    }
    fun waitUntil(condition: () -> Boolean) {
        repeat(500) {
            pump()
            if (condition()) return
            Thread.sleep(15)
        }
        error("Timeout with "+labels())
    }
    fun capture(name: String) {
        System.getenv("JOI_CAPTURES")?.let { path ->
            val image = Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(image))
            File(path,"$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
            image.recycle()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
class StudioPinsTest {
    @Test fun playerPinsUseIndependentDraftsAndLazyLanguageSearch() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val repo = PreferencesRepository.getInstance(activity.applicationContext)
            val before = PlaybackPins(audio="ta",caption="en",server="My server")
            fun readPins() = runBlocking(Dispatchers.IO) { repo.playbackPins.first() }
            runBlocking(Dispatchers.IO) { repo.setPlaybackPins(before.audio,before.caption,before.server) }
            val ui = Screen(activity)
            var closes = 0
            fun open() {
                activity.setContent { StudioPanel("Player") { closes++ } }
                ui.waitUntil { "My server" in ui.labels() }
            }
            open()
            ui.press("Clear")
            ui.press("Pinned caption language")
            ui.waitUntil { ui.nodes().any { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton } }
            val radioCount = ui.nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton }
            assertTrue("Expected a lazy list, got $radioCount rows",
                radioCount in 1 until PlaybackLanguageOptions.subtitleLanguages.size)
            ui.search("vietnam")
            ui.press("Vietnamese")
            ui.waitUntil { "Vietnamese" in ui.labels() && "Tamil" in ui.labels() }
            assertTrue("Tamil" in ui.labels())
            assertTrue("Vietnamese" in ui.labels())
            ui.press("Cancel")
            assertEquals(1,closes)
            assertEquals(before,readPins())
            activity.setContent {}
            ui.pump()
            open()
            ui.press("Clear")
            ui.press("Undo")
            ui.press("Pinned caption language")
            ui.press("Hindi")
            ui.press("Pinned audio language")
            ui.press("Stream default")
            ui.waitUntil { "Save" in ui.labels() && "Hindi" in ui.labels() }
            ui.capture("studio-player")
            ui.press("Clear")
            ui.search("always show caption")
            ui.press("Always show caption button")
            ui.press("Back")
            ui.press("Save")
            ui.waitUntil { closes == 2 }
            assertEquals(PlaybackPins(audio="auto",caption="hi",server=""), readPins())
            assertTrue(activity.getSharedPreferences(HostHooks.OPTIONS,0).getBoolean("alwaysCaption",false))
        }
    }

}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
class StudioLandscapeTest {
    @Config(qualifiers="w680dp-h360dp-land-mdpi")
    @Test fun landscapeShowsLightingAlongsideControls() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val ui = Screen(activity)
            activity.setContent { StudioPanel("Lighting") {} }
            ui.pump()
            ui.press("Left side")
            ui.capture("studio-lighting")
            ui.search("Sakuga")
            ui.waitUntil { "Sakuga motion" in ui.labels() }
            assertTrue("Sakuga motion" in ui.labels())
            ui.press("Back")
            assertTrue("Side lighting" in ui.labels())
        }
    }

}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
class StudioCompactTest {
    @Config(qualifiers="w320dp-h568dp-port-mdpi")
    @Test fun compactScreenRetainsHeaderAndPinPicker() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val ui = Screen(activity)
            activity.setContent { StudioPanel("Player") {} }
            ui.pump()
            val tabs = ui.nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }
            assertEquals(studioSections.size,tabs.size)
            val minHeight = 48f * activity.resources.displayMetrics.density
            for (tab in tabs) {
                val bounds = tab.boundsInRoot
                assertTrue("Unusable tab $bounds",bounds.width >= minHeight-1f && bounds.height >= minHeight-1f)
            }
            ui.capture("studio-compact")
            ui.press("Pinned caption language")
            ui.press("Off")
            ui.waitUntil { "Save" in ui.labels() }
            assertTrue("Off" in ui.labels())
            assertTrue("Save" in ui.labels())
        }
    }

}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
class StudioSaveTest {
    @Test fun previewCancelRetryAndSaveOnlyTheDelta() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        val original = HostHooks.save
        try {
            Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
                val activity = controller.get()
                val prefs = activity.getSharedPreferences(HostHooks.OPTIONS,0)
                prefs.edit().clear().putInt("accent",2).putBoolean("wind",false).commit()
                val ui = Screen(activity)
                fun pump() = ui.pump()
                fun press(title: String) = ui.press(title)
                val writes = java.util.concurrent.LinkedBlockingQueue<Bundle>()
                val attempts = java.util.concurrent.atomic.AtomicInteger()
                HostHooks.save = java.util.function.BiFunction { _, delta ->
                    writes.add(Bundle(delta))
                    attempts.incrementAndGet() > 1
                }
                fun awaitSave(received: () -> Boolean) {
                    // The IO dispatcher uses real time. Advancing just the simulated
                    // frame clock can exhaust every retry before a write gets CPU time.
                    val sent = writes.poll(15, java.util.concurrent.TimeUnit.SECONDS)
                        ?: error("Save did not reach the host")
                    assertEquals(setOf("weather"),sent.keySet())
                    assertEquals(2,sent.getInt("weather"))
                    repeat(500) {
                        pump()
                        if (received()) return
                        Thread.sleep(15)
                    }
                    error("No save result after attempt "+attempts.get()+", visible "+ui.labels())
                }
                var closes = 0
                fun open() {
                    activity.setContent { StudioPanel("Appearance") { closes++ } }
                    pump()
                    ui.capture("studio-appearance")
                    press("Midnight")
                    ui.capture("studio-midnight")
                    press("Sky")
                    ui.capture("studio-sky")
                    press("AMOLED")
                    press("Effects")
                    press("Home animation")
                    press("Sakura")
                }
                open()
                press("Cancel")
                assertEquals(1,closes)
                assertFalse(prefs.contains("weather"))
                assertEquals(0,attempts.get())
                activity.setContent { }
                pump()
                open()
                ui.capture("studio")
                press("Save")
                awaitSave { "Couldn’t save. Try again." in ui.labels() }
                assertFalse(prefs.contains("weather"))
                assertEquals(1,closes)
                press("Save")
                awaitSave { closes == 2 }
                assertEquals(2,closes)
                assertEquals(2,attempts.get())
                assertEquals(2,prefs.getInt("weather",-1))
                assertEquals(2,prefs.getInt("accent",-1))
                assertFalse(prefs.getBoolean("wind",true))
            }
        } finally { HostHooks.save = original }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
class AssistantCaptionsTest {
    @Test fun firstReadCopiesTheMovieStyleAndLaterEditsAreIndependent() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        val repo = PreferencesRepository.getInstance(RuntimeEnvironment.getApplication())
        runBlocking(Dispatchers.IO) {
            repo.setCaptionBold(false)
            repo.setCaptionVerticalOffsetPercent(29)
        }
        fun movie() = runBlocking(Dispatchers.IO) { repo.captionStyleConfig.first() }
        fun open(check: (Screen) -> Unit) {
            Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
                val activity = controller.get()
                activity.setContent { HableCaptions.Editor(activity) }
                val ui = Screen(activity)
                ui.waitUntil { "Show my words" in ui.labels() }
                check(ui)
                ui.press("Save")
                ui.waitUntil { activity.isFinishing }
            }
        }
        fun selected(ui: Screen, label: String) = ui.nodes().any {
            it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == label } == true &&
                it.config.getOrNull(SemanticsProperties.Selected) == true
        }
        fun toggle(ui: Screen) {
            val switch = ui.nodes().single { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
            assertTrue(switch.config[SemanticsActions.OnClick].action!!.invoke())
            ui.pump()
        }
        open { ui ->
            assertTrue(selected(ui,"Regular"))
            assertTrue(ui.labels().any { it.contains("29%") })
            ui.press("Bold")
            assertTrue(selected(ui,"Bold"))
            ui.capture("assistant-captions")
        }
        assertFalse(movie().isBold)
        runBlocking(Dispatchers.IO) { repo.setCaptionVerticalOffsetPercent(7) }
        val changedMovie = movie()
        open { ui ->
            assertTrue(selected(ui,"Bold"))
            assertTrue(ui.labels().any { it.contains("29%") })
            toggle(ui)
            ui.waitUntil { "Typeface" !in ui.labels() }
        }
        open { ui ->
            assertFalse("Typeface" in ui.labels())
            toggle(ui)
            ui.waitUntil { selected(ui,"Bold") }
        }
        assertEquals(changedMovie, movie())
        assertEquals(7, movie().safeVerticalOffsetPercent)
    }
}
