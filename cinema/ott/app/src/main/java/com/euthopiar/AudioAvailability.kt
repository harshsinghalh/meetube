package com.euthopiar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.euthopiar.core.model.EpisodeItem
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.streams.StreamsRepository
import com.euthopiar.ui.details.mediaDetailsGlassSurface
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn

internal data class AudioQuery(
    val id: String, val type: String, val season: Int?, val episode: Int?,
    val title: String, val year: Int?, val imdbId: String?
)

internal fun audioQuery(detail: MediaDetail, target: EpisodeItem?, live: Boolean): AudioQuery {
    val first = detail.episodes.firstOrNull()
    val series = !live && (detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME) &&
        (first == null || first.seasonNumber > 0)
    val data = when {
        series -> target?.data?.takeIf { it.contains(':') }
            ?: "${detail.id}:${target?.seasonNumber ?: 1}:${target?.episodeNumber ?: 1}"
        else -> first?.data?.takeIf { it.isNotBlank() } ?: detail.id
    }.removePrefix("tmdb:").removePrefix("tmdb/")
    val parts = data.split(':')
    val season = if (series) parts.getOrNull(parts.size - 2)?.toIntOrNull() else null
    val episode = if (series) parts.lastOrNull()?.toIntOrNull() else null
    val id = if (parts.size >= 3 && season != null && episode != null) parts.dropLast(2).joinToString(":") else data
    return AudioQuery(id, when { live -> "live"; series -> "tv"; else -> "movie" }, season, episode,
        detail.title, detail.year, detail.imdbId)
}

// The snapshot path keeps the foreground player's active provider query intact.
private fun streamAudio(query: AudioQuery) = channelFlow {
    val urls = Channel<Pair<String, Map<String, String>>>(64)
    val seen = mutableSetOf<Pair<String, Map<String, String>>>()
    repeat(3) {
        launch {
            for ((url, headers) in urls) {
                val result = StreamChecks.inspect(url, headers)
                if (result.result == Reachability.CHECKED) send(result.languages)
            }
        }
    }
    try {
        StreamsRepository.fetchStreamsSnapshot(
            type = query.type, videoId = query.id, season = query.season, episode = query.episode,
            title = query.title, year = query.year, imdbId = query.imdbId, timeoutMs = 10_000
        ) { batch ->
            synchronized(seen) {
                for (item in batch) {
                    if (seen.size >= 64) break
                    val url = item.playableDirectUrl ?: continue
                    if (item.isTorrentStream || item.isCached || !item.infoHash.isNullOrBlank()) continue
                    val key = url to item.headers
                    if (seen.add(key)) urls.trySend(key)
                }
            }
        }
    } finally {
        urls.close()
    }
}.flowOn(Dispatchers.IO)

@Composable
internal fun AudioAvailability(
    detail: MediaDetail, target: EpisodeItem?, episodes: List<EpisodeItem>,
    hasProviders: Boolean, live: Boolean
) {
    if (!hasProviders || !LocalEffects.current.on("checkAudio")) return
    val selected = target ?: episodes.firstOrNull()
    val query = remember(detail, selected, live) { audioQuery(detail, selected, live) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var refresh by remember(query) { mutableIntStateOf(0) }
    var checking by remember(query) { mutableStateOf(true) }
    var verified by remember(query) { mutableIntStateOf(0) }
    var languages by remember(query) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(query, lifecycle, refresh) {
        // A system dialog or a short trip to the player should not start a second provider scan.
        // Keep only the display state in this composition. Refresh, title or episode changes reset it.
        var freshUntil = 0L
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (android.os.SystemClock.elapsedRealtime() < freshUntil) return@repeatOnLifecycle
            checking = true
            verified = 0
            languages = emptySet()
            try {
                delay(300) // Avoid competing with the first artwork transition or quick navigation.
                withTimeoutOrNull(14_000L) {
                    streamAudio(query).collect { tracks ->
                        verified++
                        if (tracks.isNotEmpty()) languages = languages + tracks
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep any successful provider's results. No request URL or tokens in messages.
            } finally {
                checking = false
                if (isActive || verified > 0) {
                    freshUntil = android.os.SystemClock.elapsedRealtime() + if (languages.isEmpty()) 5_000 else 30_000
                }
            }
        }
    }

    val accent = MaterialTheme.colorScheme.primary
    val episode = if (query.season != null && query.episode != null) "  ·  S${query.season} E${query.episode}" else ""
    val status = when {
        checking && languages.isEmpty() -> "Checking stream audio…"
        languages.isNotEmpty() && checking -> "Audio tracks found · Checking more streams…"
        languages.isNotEmpty() -> "Languages listed in reachable streams"
        verified > 0 -> "No language tags found. Check Audio during playback."
        else -> "Audio could not be confirmed. Try again later."
    }
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth()
            .mediaDetailsGlassSurface(RoundedCornerShape(22.dp))
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Headphones, null, Modifier.size(21.dp), tint = accent)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Audio & dubs$episode", color = Color.White, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold)
                Text(status, color = Color.White.copy(alpha = .73f), style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { refresh++ }, enabled = !checking) {
                Icon(Icons.Default.Refresh, "Recheck stream languages", tint = Color.White.copy(if (checking) .32f else .9f))
            }
        }
        if (languages.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp, end = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (code in languages.sorted()) {
                    Text(Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()),
                        Modifier.background(accent.copy(.14f), CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }
    }
}
