package app.aether.ui.lyrics

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.aether.core.designsystem.glass.LocalReduceMotion
import app.aether.core.lyrics.LyricsLine
import app.aether.core.lyrics.LyricsWord
import app.aether.ui.lyrics.line.ContinuousLine
import app.aether.ui.lyrics.line.LineScript
import java.util.function.BooleanSupplier
import java.util.function.LongConsumer
import java.util.function.LongSupplier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

internal data class LyricLook(
    val scale: Int = 100,
    val center: Boolean = false,
    val bloom: Boolean = true,
    val reduced: Boolean = false,
    val ink: Color = Color.White,
)
internal val LocalLyricLook = staticCompositionLocalOf { LyricLook() }

object LightingLyrics {
    @Composable
    private fun Look(look: LyricLook, content: @Composable () -> Unit) {
        val density = LocalDensity.current
        val scaled = remember(density, look.scale) {
            Density(density.density, density.fontScale * look.scale.coerceIn(75, 150) / 100f)
        }
        CompositionLocalProvider(
            LocalDensity provides scaled,
            LocalLyricLook provides look,
            LocalReduceMotion provides (look.reduced || LocalReduceMotion.current),
            content = content,
        )
    }

    /** Only the explicitly linked display settings affect AETHER's own native page. */
    @Composable
    internal fun SharedLook(content: @Composable () -> Unit) {
        val context = LocalContext.current
        val prefs = remember(context) { context.getSharedPreferences("lighting.lyric.look", Context.MODE_PRIVATE) }
        fun read() = if (!prefs.getBoolean("linked", false)) LyricLook() else LyricLook(
            prefs.getInt("scale", 100), prefs.getBoolean("center", false),
            prefs.getBoolean("bloom", true), prefs.getBoolean("reduced", false),
            Color(prefs.getInt("ink", 0).takeUnless { it == 0 } ?: -1),
        )
        var look by remember(prefs) { mutableStateOf(read()) }
        DisposableEffect(prefs) {
            val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> look = read() }
            prefs.registerOnSharedPreferenceChangeListener(changed)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(changed) }
        }
        Look(look, content)
    }

    private fun decode(row: Bundle): LyricsLine {
        val text = row.getString("text").orEmpty()
        val marks = row.getLongArray("words")
        val words = buildList {
            if (marks != null) for (p in 0 until marks.size - 3 step 4) {
                val from = marks[p + 2].toInt()
                val to = marks[p + 3].toInt()
                if (from >= 0 && to > from && to <= text.length && marks[p + 1] > marks[p]) {
                    add(LyricsWord(marks[p], text.substring(from, to), marks[p + 1]))
                }
            }
        }
        return LyricsLine(row.getLong("start"), text, words = words)
    }

    /** No Container, second player or network. The active host owns time, lyrics and transport. */
    @JvmStatic
    fun mount(context: Context, options: Bundle, rows: List<Bundle>, position: LongSupplier,
              playing: BooleanSupplier, seek: LongConsumer): View {
        val lines = rows.map(::decode)
        val translations = rows.map { it.getString("gloss") }.takeIf { it.any { s -> !s.isNullOrBlank() } }.orEmpty()
        val style = options.getInt("style", 2)
        val roman = options.getBoolean("roman") && translations.isEmpty()
        val look = LyricLook(options.getInt("scale", 100), options.getBoolean("center"),
            options.getBoolean("bloom", true), options.getBoolean("reduced"), Color(options.getInt("ink", -1)))
        val shown = mutableStateOf(false)
        val host = object : FrameLayout(context) {
            override fun onVisibilityAggregated(isVisible: Boolean) {
                super.onVisibilityAggregated(isVisible)
                shown.value = isVisible
            }
        }
        val now = { position.asLong.coerceAtLeast(0L) }
        val view = ComposeView(context)
        host.addView(view, -1, -1)
        view.setContent {
            if (shown.value) Look(look) {
                var advancing by remember { mutableStateOf(playing.asBoolean) }
                val clock = remember { mutableLongStateOf(now()) }
                LaunchedEffect(Unit) {
                    while (isActive) {
                        advancing = playing.asBoolean
                        if (style == 0) clock.longValue = now()
                        delay(if (advancing) 80L else 200L)
                    }
                }
                val glosses by produceState(translations) {
                    if (roman && style != 0) value = withContext(Dispatchers.Default) { Romaniser.lines(lines) }
                }
                when (style) {
                    0 -> {
                        val japanese = remember { if (roman) Romaniser.japanese(lines.map { it.text }) else null }
                        Constellations(lines, japanese, clock, advancing, Modifier.fillMaxSize())
                    }
                    1 -> {
                        val script = remember(glosses) {
                            val shownLines = if (glosses.isEmpty()) lines else lines.mapIndexed { i, line ->
                                glosses.getOrNull(i)?.let { line.copy(text = it, words = emptyList()) } ?: line
                            }
                            LineScript.synced(shownLines, options.getLong("duration").takeIf { it > 0 })
                        }
                        ContinuousLine(now, script, lines.first().text, advancing, "Lyrics written as one line")
                    }
                    else -> Verse(lines, glosses, now, advancing, { seek.accept(it) },
                        modifier = Modifier.fillMaxSize(), latinFirst = roman && options.getBoolean("latin"))
                }
            }
        }
        return host
    }
}
