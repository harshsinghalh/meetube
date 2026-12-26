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

    @Test fun previewCancelRetryAndSaveOnlyTheDelta() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(20))
        val original = HostHooks.save
        try {
            Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
                val activity = controller.get()
                val prefs = activity.getSharedPreferences(HostHooks.OPTIONS,0)
                prefs.edit().clear().putInt("accent",2).putBoolean("wind",false).commit()
                val root = activity.findViewById<ViewGroup>(android.R.id.content)
                fun pump() = Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(240))
                fun nodes() = root.descendants.filterIsInstance<RootForTest>().flatMap {
                    it.semanticsOwner.getAllSemanticsNodes(mergingEnabled=true)
                }.toList()
                fun labels(node: SemanticsNode) =
                    node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
                fun press(title: String) {
                    val node = nodes().firstOrNull { title in labels(it) && it.config.contains(SemanticsActions.OnClick) }
                        ?: error("Cannot find $title among "+nodes().flatMap { labels(it) })
                    assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                    pump()
                }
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
                    error("No save result after attempt "+attempts.get()+", visible "+nodes().flatMap { labels(it) })
                }
                var closes = 0
                fun open() {
                    activity.setContent { StudioPanel("Appearance") { closes++ } }
                    pump()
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
                System.getenv("JOI_CAPTURES")?.let { path ->
                    val image = Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(image))
                    File(path,"studio.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
                    image.recycle()
                }
                press("Save")
                awaitSave { nodes().any { "Couldn’t save. Try again." in labels(it) } }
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
