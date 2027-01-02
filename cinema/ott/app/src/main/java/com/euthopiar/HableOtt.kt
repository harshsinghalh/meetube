package com.euthopiar

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.euthopiar.ui.util.findActivity
import com.euthopiar.ui.player.PlayerSidePanelType
import com.euthopiar.ui.player.PlayerViewModel

/** Bound only during composition. No player references or stream URLs cross the process boundary. */
object HableOtt {
    private class Binding(val owner: Activity, val session: Int, val player: PlayerViewModel)
    private var current: Binding? = null
    private var generation = 0

    @Composable
    internal fun Shortcut(modifier: Modifier) {
        val create = HostHooks.hable ?: return
        val owner = LocalContext.current.findActivity() ?: return
        AndroidView(factory = { create.apply(owner) }, modifier = modifier)
        val stem = HostHooks.stems
        if (stem != null && LocalEffects.current.on("stemShortcut")) {
            AndroidView(factory = { stem.apply(owner) }, modifier = modifier)
        } else {
            androidx.compose.runtime.LaunchedEffect(Unit) { HostHooks.resetMix.run() }
        }
    }

    @Composable
    internal fun Bind(owner: Activity?, media: String, model: PlayerViewModel) {
        DisposableEffect(owner, media, model) {
            val binding = owner?.let { Binding(it, ++generation, model) }
            current = binding
            onDispose { if (current === binding) current = null }
        }
    }

    @JvmStatic
    fun command(owner: Activity, name: String, amount: Int, language: String): String? {
        val entry = current?.takeIf { it.owner === owner } ?: return null
        val model = entry.player
        val state = model.uiState.value
        if (name == "SESSION") return listOf(entry.session, state.playerInstanceVersion,
            state.seasonNumber, state.episodeNumber,
            state.selectedServer?.let { PlaybackPins.serverKey(it) }).joinToString("/")
        if (name == "PIN_TARGET") return state.selectedServer?.let { PlaybackPins.serverKey(it) }
        if (state.isScreenLocked || owner.isInPictureInPictureMode) return "Locked"
        if (name == "LOCK") return null
        if (state.isScrubbing || state.isFastForwarding2x) return "Finish the current gesture first"
        if (state.isLoading) return "Wait for the player to load"
        val code = mapOf("english" to "en","hindi" to "hi","spanish" to "es","french" to "fr",
            "german" to "de","japanese" to "ja","tamil" to "ta","telugu" to "te")[language]
        when (name) {
            "PAUSE" -> model.pause()
            "PLAY" -> model.play()
            "NEXT" -> if (state.hasNextEpisode) model.playNextEpisode() else return "No next episode"
            "PREVIOUS" -> if (state.hasPrevEpisode) model.playPrevEpisode() else return "No previous episode"
            "SEEK", "ABSOLUTE" -> {
                val progress = model.playbackProgress.value
                if (progress.durationMs <= 0) return "Seeking unavailable"
                val target = (if (name == "SEEK") progress.currentPositionMs else 0L) + amount * 1000L
                model.seekTo(target.coerceIn(0,progress.durationMs))
            }
            "SPEED" -> model.setPlaybackSpeed(amount/100f)
            "CAPTIONS" -> {
                val options = state.availableSubtitles
                val selected = when {
                    amount < 0 -> options.find { it.id == "off" }
                    language.isEmpty() -> options.find { it.id != "off" }
                    else -> options.find { it.id != "off" && code != null &&
                        PlaybackPins.language(it.language,it.label) == code }
                } ?: return "Caption track unavailable"
                model.selectSubtitle(selected)
            }
            "AUDIO" -> {
                val option = state.availableAudioTracks.find { !it.isAuto && code != null &&
                    PlaybackPins.language(it.language, it.label) == code } ?: return "Audio track unavailable"
                model.selectAudioTrack(option)
            }
            "QUALITY" -> model.openSidePanel(PlayerSidePanelType.VIDEO_QUALITY)
            "SOURCES" -> model.openSidePanel(PlayerSidePanelType.SOURCES)
            "PIN_SERVER" -> {
                val key = state.selectedServer?.let { PlaybackPins.serverKey(it) } ?: return "No pinnable server"
                model.changePin(PinKind.SERVER, key)
                return "Saving server preference…"
            }
            "PIN_AUDIO", "PIN_CAPTION" -> {
                if (code == null) return "Choose a language first"
                if (name == "PIN_AUDIO" && state.availableAudioTracks.none {
                        !it.isAuto && PlaybackPins.language(it.language, it.label) == code
                    }) return "Audio track unavailable"
                if (name == "PIN_CAPTION" && state.availableSubtitles.none {
                        it.id != "off" && PlaybackPins.language(it.language, it.label) == code
                    }) return "Caption track unavailable"
                model.changePin(if (name == "PIN_AUDIO") PinKind.AUDIO else PinKind.CAPTION,
                    code)
                return "Saving language preference…"
            }
            else -> return null
        }
        // The view model owns completion and shows its own errors for asynchronous operations.
        return "Sent to My OTT"
    }
}
