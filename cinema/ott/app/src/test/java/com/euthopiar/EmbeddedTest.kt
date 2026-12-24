package com.euthopiar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.descendants
import com.euthopiar.data.local.AppDatabase
import com.euthopiar.data.local.WatchlistEntity
import com.euthopiar.data.update.AppUpdateManager
import com.euthopiar.data.update.UpdateCheckState
import java.io.File
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w405dp-h876dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmbeddedTest {
    @Test fun watchlistWritesAreScopedToTheSelectedProfile() {
        val db = AppDatabase.getInstance(RuntimeEnvironment.getApplication())
        val dao = db.watchlistDao()
        runBlocking(Dispatchers.IO) {
            for (profile in listOf("first", "second")) {
                dao.insertBatch((0 until 240).map {
                    WatchlistEntity(it.toString(), profile, "Movie $it", null, null, "MOVIE", null, 2026)
                })
            }
            repeat(120) { dao.softDelete(it.toString(), "first") }
            assertEquals(120, dao.observeWatchlist("first").first().size)
            assertEquals(240, dao.observeWatchlist("second").first().size)
            assertTrue(dao.observeWatchlist().first().isEmpty())
        }
        db.close()
    }

    @Test fun updaterCannotReplaceTheHost() {
        val manager = AppUpdateManager.getInstance(RuntimeEnvironment.getApplication())
        runBlocking {
            manager.checkForUpdates(false)
            assertEquals(UpdateCheckState.Idle, manager.updateState.value)
            manager.checkForUpdates(true)
            assertTrue(manager.updateState.value is UpdateCheckState.Error)
            assertEquals("1.9.9", manager.getCurrentVersionName())
        }
    }

    @Test fun launchOriginalActivityAndContinueAsGuest() {
        // Drive vsync explicitly. The original poster marquee continuously requests frames.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(40))
        val app = RuntimeEnvironment.getApplication()
        EuthopiarApp().startInHost(app)
        Robolectric.buildActivity(MainActivity::class.java).setup().use { controller ->
            val root = controller.get().window.decorView as ViewGroup
            fun pump(ms: Long) {
                repeat(10) {
                    Thread.sleep(35)
                    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms / 10))
                }
            }
            fun capture(name: String) {
                val target = System.getenv("JOI_CAPTURES") ?: return
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                root.draw(Canvas(bitmap))
                File(target, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            fun nodes() = root.descendants.filterIsInstance<RootForTest>().flatMap {
                it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            }.toList()
            fun press(label: Int) {
                val title = app.getString(label)
                val action = nodes().firstOrNull { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == title } == true &&
                        node.config.getOrNull(SemanticsActions.OnClick) != null
                }?.config?.getOrNull(SemanticsActions.OnClick)
                assertTrue("Button unavailable: $title", action?.action?.invoke() == true)
                pump(1500)
            }
            pump(12000)
            capture("ott-welcome")
            val guest = app.getString(R.string.myott_onboarding_continue_guest)
            val button = nodes().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == guest } == true
            }
            assertNotNull("Guest button missing from ${nodes().map { it.config.getOrNull(SemanticsProperties.Text) }}", button)
            assertTrue(button!!.config[SemanticsActions.OnClick].action!!.invoke())
            pump(1100)
            capture("ott-profile")
            assertTrue(nodes().none { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == guest } == true
            })
            val edit = nodes().mapNotNull { it.config.getOrNull(SemanticsActions.SetText) }.first()
            assertTrue(edit.action!!.invoke(androidx.compose.ui.text.AnnotatedString("Living Room")))
            pump(400)
            for (page in listOf("regions", "appearance", "playback")) {
                press(R.string.myott_onboarding_continue)
                capture("ott-$page")
            }
            press(R.string.myott_onboarding_enter_app)
            pump(3200)
            // The preference write uses a real I/O dispatcher while Compose runs on
            // virtual time. Drain the UI queue and wait for the write under CPU load.
            val prefs = com.euthopiar.data.preferences.PreferencesRepository.getInstance(app)
            fun completed() = runBlocking(Dispatchers.IO) { prefs.firstRunCompleted.first() }
            var attempts = 0
            while (!completed() && attempts++ < 30) pump(400)
            assertTrue("Guest onboarding did not persist", completed())
            capture("ott-home")
        }
    }
}
