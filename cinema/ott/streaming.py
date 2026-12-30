"""Performance and media availability integration for the pinned My OTT source."""
from textwrap import dedent, indent


def install(code, core, change):
    player = code / 'ui/player'
    controls = player / 'PlayerControls.kt'
    screen = player / 'PlayerScreen.kt'
    change(screen, '    val playerHazeState = rememberHazeState()', '''    val playerHazeState = rememberHazeState()
    val effects = com.euthopiar.LocalEffects.current
    val useLiveGlass = effects.on("liveGlass") && effects.on("glass") && effects.on("blur") &&
        android.os.Build.VERSION.SDK_INT >= 31 && !remember(context) { context.isLowEndDevice() }''')
    change(screen, 'LocalPlayerHazeState provides playerHazeState', 'LocalPlayerHazeState provides playerHazeState.takeIf { useLiveGlass }')
    change(screen, 'val anyPlayerOverlayVisible = !isInPip && (', 'val anyPlayerOverlayVisible = useLiveGlass && !isInPip && (')
    change(screen, 'if (keepPlayerHazeSource) Modifier.hazeSource', 'if (useLiveGlass && keepPlayerHazeSource) Modifier.hazeSource')
    # The playback clock is a State handle here. Only read it in the timeline and timestamp leaves.
    change(screen, '''    // Only subscribe to the 20-50Hz progress stream while HUD is visible (or during scrubbing)
    val progress = if (visible || isScrubbing) {
        viewModel.playbackProgress.collectAsState().value
    } else {
        remember(visible) { viewModel.playbackProgress.value }
    }''', '''    val progress = remember(viewModel, visible, isScrubbing) { viewModel.playbackProgress.value }
    val clock = if (visible || isScrubbing) viewModel.playbackProgress.collectAsState() else null''')
    change(screen, '        bufferedPositionMs = progress.bufferedPositionMs,','''        bufferedPositionMs = progress.bufferedPositionMs,
        progressClock = clock,''')
    change(controls, '''    hideRightQuickPills: Boolean = false,
    modifier: Modifier = Modifier''','''    hideRightQuickPills: Boolean = false,
    progressClock: androidx.compose.runtime.State<PlaybackProgressState>? = null,
    modifier: Modifier = Modifier''')
    change(controls, '''    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    subtitlesActive:''','''    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    progressClock: androidx.compose.runtime.State<PlaybackProgressState>? = null,
    subtitlesActive:''')
    change(controls, '''                durationMs = durationMs,
                subtitlesActive = subtitlesActive,''','''                durationMs = durationMs,
                progressClock = progressClock,
                subtitlesActive = subtitlesActive,''')
    change(controls, '''                PlayerScrubber(
                    currentPositionMs = currentPositionMs,
                    durationMs = durationMs,
                    bufferedPositionMs = bufferedPositionMs,''','''                RollingTimeline(
                    progressClock = progressClock,
                    currentPositionMs = currentPositionMs,
                    durationMs = durationMs,
                    bufferedPositionMs = bufferedPositionMs,''')
    data = controls.read_text()
    before = data.index("    // Timecode format:")
    end = data.index("    Row(",before)
    data = data[:before] + data[end:]
    start = data.index("            Row(",data.index("// Pinned Timecode at right end"))
    end = data.index("\n        }\n    }\n}",start)
    old = data[start:end]
    assert 'text = formatTimecode(currentPositionMs,' in old
    data = data[:start] + '            RollingTimecode(progressClock, currentPositionMs, durationMs, showRemainingTime)' + data[end:]
    data += '''

@Composable
private fun RollingTimeline(
    progressClock: androidx.compose.runtime.State<PlaybackProgressState>?,
    currentPositionMs: Long, durationMs: Long, bufferedPositionMs: Long,
    isScrubbing: Boolean, scrubPositionMs: Long, showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit, onScrubStart: (Long) -> Unit, onScrubProgress: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit, modifier: Modifier
) {
    val frame = progressClock?.value
    PlayerScrubber(frame?.currentPositionMs ?: currentPositionMs, frame?.durationMs ?: durationMs,
        frame?.bufferedPositionMs ?: bufferedPositionMs, isScrubbing, scrubPositionMs, showRemainingTime,
        onToggleRemainingTime, onScrubStart, onScrubProgress, onScrubEnd, modifier)
}

@Composable
private fun RollingTimecode(
    clock: androidx.compose.runtime.State<PlaybackProgressState>?,
    initialPosition: Long, initialDuration: Long, showRemainingTime: Boolean
) {
    val label by remember(clock, initialPosition, initialDuration, showRemainingTime) {
        androidx.compose.runtime.derivedStateOf {
            val frame = clock?.value
            val pos = frame?.currentPositionMs ?: initialPosition
            val duration = (frame?.durationMs ?: initialDuration).coerceAtLeast(1L)
            Triple(pos / 1000L, (if (showRemainingTime) (duration - pos).coerceAtLeast(0L) else duration) / 1000L,
                duration >= 3_600_000L)
        }
    }
    val currentPositionMs = label.first * 1000L
    val effectiveDuration = label.second * 1000L
    val remainingMs = effectiveDuration
    val hasHours = label.third
''' + indent(dedent(old),'    ') + '\n}\n'
    controls.write_text(data)
    sources(code, core, change)


def sources(code, core, change):
    streams = core / 'streams/StreamsRepository.kt'
    change(streams, '        timeoutMs: Long = 35_000L', '''        timeoutMs: Long = 35_000L,
        onBatch: ((List<StreamItem>) -> Unit)? = null''')
    change(streams, '                    collected.addAll(completion.streams)', '''                    collected.addAll(completion.streams)
                    onBatch?.invoke(completion.streams)''')
    details = code / 'ui/details/MediaDetailsScreen.kt'
    panel = 'com.euthopiar.AudioAvailability(detail, targetEpisodeForPlay, lazySeasonEpisodes, hasAnyStreamProviders, isLiveTv)'
    change(details, '''                                    if (isTv) {
                                        EpisodeShelfSection(''', '''                                    ''' + panel + '''
                                    if (isTv) {
                                        EpisodeShelfSection(''')
    change(details, '                                // 3. Consistent TV Episode Shelf', '''                                item(key = "stream_audio_languages") {
                                    ''' + panel + '''
                                }

                                // 3. Consistent TV Episode Shelf''')
    player = code / 'ui/player'
    model = player / 'PlayerViewModel.kt'
    screen = player / 'PlayerScreen.kt'
    change(model, 'import kotlinx.coroutines.Dispatchers', '''import com.euthopiar.StreamChecks
import com.euthopiar.Reachability
import com.euthopiar.MediaEvidence
import com.euthopiar.Evidence
import kotlinx.coroutines.Dispatchers''')
    change(model, '    val badgeCoveredSlots:', '''    val passedCheck: Boolean? = null,
    val badgeCoveredSlots:''')
    change(model, '    private val probeSemaphore = Semaphore(permits = 3)', '''    private var probeGeneration = Job(viewModelScope.coroutineContext[Job])''')
    change(model, '''    private val probedHlsAudioUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val inFlightLatencyUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()''',
           '''    private val probing = java.util.concurrent.ConcurrentHashMap<String, Job>()''')
    change(model, '        currentEpisodeData = targetEpisodeData', '''        probeGeneration.cancel()
        probing.clear()
        probeGeneration = Job(viewModelScope.coroutineContext[Job])
        currentEpisodeData = targetEpisodeData''')
    change(model, '            val cachedLatency = probedLatencies[source.url]',
           '            val cachedLatency = StreamChecks.cache.get(source.url, source.headers)')
    change(model, 'cachedLatency?.healthCategory == ServerHealthCategory.UNWATCHABLE',
           'cachedLatency?.result == Reachability.REJECTED')
    change(model, '''        val probed = probedLatencies[src.url]
        if (probed != null && probed.healthCategory == ServerHealthCategory.UNWATCHABLE) return false''',
           '''        if (StreamChecks.cache.get(src.url, src.headers)?.result == Reachability.REJECTED) return false''')
    # One check serves latency, reachability, range support and language discovery.
    text = model.read_text()
    start = text.index('    private data class UrlProbeResult(')
    end = text.index('    private fun observeP2pEngineState()', start)
    text = text[:start] + '''    private fun probeServerLatency(option: ServerSourceOption) {
        val source = option.streamSource
        val generation = probeGeneration
        if (!generation.isActive || probing.containsKey(option.id)) return
        if (option.passedCheck != null && StreamChecks.cache.get(source.url, source.headers) != null) return
        val task = viewModelScope.launch(Dispatchers.IO + generation, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val evidence = when {
                source.url.startsWith("file://") || source.url.startsWith("content://") ||
                    option.id == "offline_cache" -> Evidence(Reachability.CHECKED, seekable = true)
                option.isTorrent || source.drm != null || option.isCloudStream -> MediaEvidence.unknown
                else -> StreamChecks.inspect(source.url, source.headers)
            }
            ensureActive()
            if (generation !== probeGeneration) return@launch
            val latency = evidence.elapsedMs
            val category = when {
                evidence.result == Reachability.REJECTED -> ServerHealthCategory.UNWATCHABLE
                evidence.result == Reachability.UNCERTAIN -> null
                latency <= 150L -> ServerHealthCategory.EXCELLENT
                latency <= 350L -> ServerHealthCategory.AVERAGE
                else -> ServerHealthCategory.POOR
            }
            val seekability = when (evidence.seekable) {
                true -> SeekabilityStatus.SEEKABLE
                false -> SeekabilityStatus.NON_SEEKABLE_CLOUD
                null -> SeekabilityStatus.UNKNOWN
            }
            updateServerProbeResult(option, latency.takeIf { category != null }, category, seekability, evidence)
        }
        if (probing.putIfAbsent(option.id, task) == null) {
            task.invokeOnCompletion { probing.remove(option.id, task) }
            task.start()
        } else task.cancel()
    }

    fun probeAllPendingServers() {
        _uiState.value.availableServers.forEach { probeServerLatency(it) }
    }

    fun visibleServers(state: PlayerUiState, showUnchecked: Boolean): List<ServerSourceOption> =
        state.availableServers.filter { option ->
            option.id !in failedServerIds && option.healthCategory != ServerHealthCategory.UNWATCHABLE &&
                (showUnchecked || option.passedCheck == true || state.isOfflinePlayback ||
                    (state.isPlaying && state.selectedServer?.id == option.id))
        }

    private fun confirmPlayback() {
        val active = _uiState.value.selectedServer ?: return
        val src = active.streamSource
        val existing = StreamChecks.cache.get(src.url, src.headers)
        val tracks = _uiState.value.availableAudioTracks.mapNotNull { MediaEvidence.language(it.language) }.distinct()
        val checked = Evidence(Reachability.CHECKED, tracks.ifEmpty { existing?.languages.orEmpty() },
            seekable = existing?.seekable, elapsedMs = existing?.elapsedMs ?: 0L)
        StreamChecks.cache.put(src.url, src.headers, checked)
        failedServerIds.remove(active.id)
        updateServerProbeResult(active, active.latencyMs,
            active.healthCategory?.takeUnless { it == ServerHealthCategory.UNWATCHABLE },
            SeekabilityStatus.UNKNOWN, checked)
    }

''' + text[end:]
    start = text.index('    private suspend fun measureUrlLatency(')
    end = text.index('            var cloudChanged = false', start)
    text = text[:start] + '''    private fun updateServerProbeResult(
        candidate: ServerSourceOption,
        latencyMs: Long?,
        category: ServerHealthCategory?,
        seekability: SeekabilityStatus,
        evidence: Evidence
    ) {
        val optionId = candidate.id
        _uiState.update { state ->
            if (state.availableServers.none { it.id == optionId && it.streamSource == candidate.streamSource }) {
                return@update state
            }
            if (state.isPlaying && state.selectedServer?.id == optionId &&
                evidence.result != Reachability.CHECKED) return@update state
''' + text[end:]
    start = text.index('    /**\n     * Non-blocking capped background probe')
    end = text.index('    fun closeSidePanel()',start)
    text = text[:start] + text[end:]
    model.write_text(text)
    change(model, '            probeUnlabeledHlsAudioInBackground()\n', '')
    change(model, '                        isCloudStream = updatedCloud', '''                        passedCheck = evidence.result == Reachability.CHECKED,
                        audioLanguages = evidence.languages.ifEmpty { s.audioLanguages },
                        isMultiAudio = if (evidence.languages.isEmpty()) s.isMultiAudio else evidence.languages.size > 1,
                        isCloudStream = updatedCloud''')
    change(model, '                videoFrameRendered = true\n                transientIoRetryCount = 0',
           '''                videoFrameRendered = true
                confirmPlayback()
                transientIoRetryCount = 0''')
    change(model, '        val pool = playbackPins.pool(servers, failedServerIds)', '''        val pool = playbackPins.pool(servers.filter {
            it.healthCategory != ServerHealthCategory.UNWATCHABLE &&
                StreamChecks.cache.get(it.streamSource.url, it.streamSource.headers)?.result != Reachability.REJECTED
        }, failedServerIds)''')
    change(model, '                s.id !in failedServerIds &&\n                s.healthCategory',
           '                s.id !in failedServerIds && s.passedCheck == true &&\n                s.healthCategory')
    change(screen, '    val effects = com.euthopiar.LocalEffects.current', '''    val effects = com.euthopiar.LocalEffects.current
    val includeUnchecked = effects.on("showUnchecked")
    val checkedServers = remember(uiState.availableServers, uiState.selectedServer, uiState.isPlaying,
        uiState.isOfflinePlayback, uiState.errorMessage, uiState.activeSidePanel, includeUnchecked) {
        viewModel.visibleServers(uiState, includeUnchecked)
    }''')
    change(screen, 'availableServers = uiState.availableServers,', 'availableServers = checkedServers,')
    change(screen, 'servers = uiState.availableServers,', 'servers = checkedServers,')
    change(player / 'PlayerSheets.kt', 'text = "No sources found for ${selectedCategory.label}",',
           '''text = if (isSearching) "Checking streams…" else "No matching streams yet. You can show unchecked sources in My OTT settings.",''')
