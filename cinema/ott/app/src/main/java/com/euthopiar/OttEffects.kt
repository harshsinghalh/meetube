package com.euthopiar

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.euthopiar.ui.theme.LocalReduceMotion

/** A single snapshot per settings change, never a preference read inside a draw pass. */
internal class Effects(private val data: Map<String, *>) {
    fun on(key: String) = data[key] as? Boolean ?: StudioCatalog.all[key]?.initial as? Boolean ?: true
    fun choice(key: String, initial: Int = 0) = data[key] as? Int ?: initial
}

internal val LocalEffects = compositionLocalOf { Effects(emptyMap<String, Any>()) }

@Composable
internal fun WithEffects(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(HostHooks.OPTIONS, Context.MODE_PRIVATE) }
    var settings by remember(prefs) { mutableStateOf(prefs.all) }
    DisposableEffect(prefs) {
        // Android emits one callback per changed key. Coalesce a whole save into one snapshot.
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val refresh = Runnable { settings = prefs.all }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            main.removeCallbacks(refresh)
            main.post(refresh)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        settings = prefs.all
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            main.removeCallbacks(refresh)
        }
    }
    val fx = remember(settings) { Effects(settings) }
    val platform = LocalHapticFeedback.current
    val feedback = remember(platform, fx) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (fx.on("haptic")) platform.performHapticFeedback(when (fx.choice("touch", 1)) {
                    0 -> HapticFeedbackType.TextHandleMove
                    2 -> HapticFeedbackType.LongPress
                    else -> hapticFeedbackType
                })
            }
        }
    }
    CompositionLocalProvider(
        LocalEffects provides fx,
        LocalReduceMotion provides (LocalReduceMotion.current || !fx.on("motion") ||
            !android.animation.ValueAnimator.areAnimatorsEnabled()),
        LocalHapticFeedback provides feedback
    ) { StudioHost(fx,content) }
}

@Composable
internal fun HomeDecor() {
    val style = LocalEffects.current.choice("weather")
    val fx = LocalEffects.current
    if (style in 1..3 && !LocalReduceMotion.current) key(style,fx.choice("density",1),fx.choice("drift",1)) {
        AndroidView(factory = { HostHooks.decor.create(it, style) }, modifier = Modifier.fillMaxSize())
    }
}

@Composable
internal fun Modifier.searchLight(focused: Boolean, query: String): Modifier {
    val fx = LocalEffects.current
    if (!focused) return this
    val typing = query.isNotBlank() && fx.on("typing")
    if (!typing && !fx.on("search")) return this
    val palette = remember {
        listOf(Color(0xff78e3ff), Color(0xff9081ff), Color(0xffff8fad), Color(0xffffd190))
    }
    val step = if (typing && !LocalReduceMotion.current) query.length % palette.size else 0
    val light = remember(step) { Brush.linearGradient(List(4) { palette[(it + step) % 4] }) }
    val shape = RoundedCornerShape(20.dp)
    return border(1.dp, light, shape).then(
        if (typing) Modifier.background(palette[step].copy(alpha = .09f), shape) else Modifier
    )
}

/** Only the scrubber redraws while the finger moves and during the short release spring. */
@Composable
internal fun scrubClock(active: Boolean): State<Long> {
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        if (active) {
            while (true) withFrameNanos { frame.longValue = it }
        } else if (frame.longValue != 0L) {
            val start = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                frame.longValue = now
            } while (now - start < 480_000_000L)
            frame.longValue = 0L
        }
    }
    return frame
}
