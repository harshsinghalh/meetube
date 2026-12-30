package app.aether

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import app.aether.core.data.Settings
import app.aether.core.designsystem.boot.BootFilm
import app.aether.core.model.ArtistRef
import app.aether.core.model.Artwork
import app.aether.core.model.MediaId
import app.aether.core.model.Track
import app.aether.ui.AetherRoot
import java.util.function.Consumer
import java.util.function.Supplier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The optional AAR exposes framework types so the lightweight builds need no Compose dependencies. */
object LightingPane {
    val NowPlayingAsked = MutableStateFlow(false)
    private var first = true
    private var actions: Consumer<String>? = null
    fun command(name: String) = actions?.accept(name)

    // Reading the mode's preferences must not start its service, database or network.
    @JvmStatic fun settings(context: Context, patch: Bundle?): Bundle {
        val target = AetherApp.existing?.container?.settings ?: Settings(context.applicationContext)
        val values = Bundle()
        fun flag(name: String, old: Boolean, setter: (Boolean) -> Unit) {
            val value = patch?.getBoolean(name, old) ?: old
            if (value != old) setter(value)
            values.putBoolean(name, value)
        }
        with(target) {
            flag("glass", simpleGlass.value, ::setSimpleGlass)
            flag("motion", reduceMotion.value, ::setReduceMotion)
            flag("haptic", haptics.value, ::setHaptics)
            flag("artist", artistArt.value, ::setArtistArt)
            flag("words", coverWords.value, ::setCoverWords)
            flag("roman", romanise.value, ::setRomanise)
            flag("latin", latinFirst.value, ::setLatinFirst)
            val style = patch?.getInt("style", lyricsStyle.value) ?: lyricsStyle.value
            if (style in 0..2 && style != lyricsStyle.value) setLyricsStyle(style)
            values.putInt("style", lyricsStyle.value)
            flag("light", coverLight.value, ::setCoverLight)
            flag("screen", fullScreen.value, ::setFullScreen)
            flag("data", efficient.value, ::setEfficient)
            flag("mix", automix.value, ::setAutomix)
            val seconds = patch?.getInt("fade", crossfade.value) ?: crossfade.value
            if (seconds != crossfade.value) setCrossfade(seconds.coerceIn(0,12))
            values.putInt("fade", crossfade.value)
        }
        return values
    }

    @JvmStatic fun observe(listener: Runnable): Runnable? {
        val container = AetherApp.existing?.container ?: return null
        val job = container.scope.launch {
            container.playback.state.collect { listener.run() }
        }
        return Runnable { job.cancel() }
    }

    @JvmStatic fun control(action: String): Bundle? {
        val playback = AetherApp.existing?.container?.playback ?: return null
        if (action == "host") {
            playback.pauseForLighting()
            return null
        }
        if (action == "now") NowPlayingAsked.value = true
        if (playback.inherited) return null
        when (action) {
            "next" -> playback.next()
            "previous" -> playback.previous()
            "toggle" -> playback.toggle()
        }
        val state = playback.state.value
        val song = state.queue.getOrNull(state.index) ?: return null
        return Bundle().apply {
            putString("id", song.id.value)
            putString("title", song.title)
            putString("artist", song.artists.joinToString { it.name })
            putString("art", song.artwork.url(240))
            putBoolean("playing", state.wanted)
            putLong("duration", state.durationMs)
            putLong("position", playback.position.value)
        }
    }

    @JvmStatic fun mount(activity: Activity, flags: Bundle, player: Player?,
                         queue: Supplier<List<Bundle>>, callback: Consumer<String>): View {
        val runtime = AetherApp.of(activity)
        val container = runtime.container
        val reduced = android.provider.Settings.Global.getFloat(activity.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        val boot = first && !reduced && !container.settings.reduceMotion.value && flags.getBoolean("intro")
        if (boot) BootFilm.prepare(activity)
        first = false
        if (flags.getBoolean("now")) NowPlayingAsked.value = true
        val playback = container.playback
        if (player != null && !playback.state.value.wanted) {
            playback.inherit(player, {
                queue.get().mapNotNull { row ->
                    val id = row.getString("id") ?: return@mapNotNull null
                    Track(MediaId.of("ytm", id), row.getString("title") ?: id,
                        listOfNotNull(row.getString("artist")?.let { ArtistRef(it) }),
                        artwork = row.getString("art")?.let { Artwork.single(it) } ?: Artwork.None)
                }
            }, callback)
        }
        if (boot && container.settings.onboarded.value) container.askHomeAhead()
        actions = callback
        return ComposeView(activity).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            setContent {
                val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                val types = WindowInsetsCompat.Type.systemBars()
                DisposableEffect(Unit) {
                    val previous = bars.systemBarsBehavior
                    onDispose {
                        if (actions === callback) {
                            actions = null
                            playback.detachInherited()
                            bars.systemBarsBehavior = previous
                            if (container.settings.fullScreen.value) bars.show(types)
                        }
                    }
                }
                LaunchedEffect(container) {
                    container.settings.fullScreen.collect { full ->
                        if (full) {
                            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            bars.hide(types)
                        } else bars.show(types)
                    }
                }
                AetherRoot(container, playBoot = boot, systemReducesMotion = reduced)
                // The welcome film already owns a video decoder. Starting the audio service
                // during cold composition can exhaust Android's service-start deadline.
                // Dispose cancels this wait when the user returns to MeeTune. Explicit queue
                // actions can still connect immediately through PlaybackConnection.with.
                LaunchedEffect(playback) {
                    container.settings.onboarded.first { it }
                    withFrameNanos { }
                    withFrameNanos { }
                    if (!playback.inherited) playback.connect()
                }
            }
        }
    }
}
