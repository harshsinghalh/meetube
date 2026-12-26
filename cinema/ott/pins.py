"""Adapt the pinned public player. Fail closed on unmatched or ambiguous upstream edits."""
import re
from textwrap import indent


def install(code, change):
    player = code / "ui/player"
    repository = code / "data/preferences/PreferencesRepository.kt"
    vm = player / "PlayerViewModel.kt"
    screen = player / "PlayerScreen.kt"
    panel = player / "PlayerSidePanel.kt"
    controls = player / "PlayerControls.kt"

    change(repository, "    val preferredAudioLanguage: Flow<String>", """    private val serverPinKey = stringPreferencesKey("myott_pinned_server")

    val playbackPins: Flow<com.euthopiar.PlaybackPins> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            com.euthopiar.PlaybackPins(
                audio = prefs[PreferencesKeys.PREFERRED_AUDIO_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "en",
                caption = prefs[PreferencesKeys.PREFERRED_SUBTITLE_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "en",
                server = prefs[serverPinKey]?.takeIf { com.euthopiar.PlaybackPins.validServerKey(it) }.orEmpty()
            )
        }
        .distinctUntilChanged()

    val pinnedServer: Flow<String> = playbackPins.map { it.server }.distinctUntilChanged()

    // Null leaves a choice untouched. "auto" unpins a language and "" unpins the server.
    suspend fun setPlaybackPins(audio: String?, caption: String?, server: String?) {
        require(server.isNullOrEmpty() || com.euthopiar.PlaybackPins.validServerKey(server))
        context.preferencesDataStore.edit { prefs ->
            audio?.let { prefs[PreferencesKeys.PREFERRED_AUDIO_LANGUAGE] = it.trim().lowercase().ifBlank { "auto" } }
            caption?.let { prefs[PreferencesKeys.PREFERRED_SUBTITLE_LANGUAGE] = it.trim().lowercase().ifBlank { "auto" } }
            if (server != null) {
                if (server.isEmpty()) prefs.remove(serverPinKey) else prefs[serverPinKey] = server
            }
        }
    }

    val preferredAudioLanguage: Flow<String>""")

    change(player / "VideoDecoderMode.kt", "    fun labelForAudio(code: String): String {",
           """    internal fun pinLanguageCode(tag: String): String? =
        isoAliases.entries.firstOrNull { tag in it.value }?.key

    fun labelForAudio(code: String): String {""")

    # Snapshot the preferences once per episode on the stream coroutine. Remove the two main-thread
    # runBlocking reads and the two observers that would override manual changes mid-episode.
    change(vm, """        viewModelScope.launch {
            preferencesRepository.preferredAudioLanguage.collect { code ->
                if (!hasManualAudioTrackSelection) {
                    userPreferredAudioLanguage = code.takeIf { it != "auto" }
                }
                _uiState.update { it.copy(preferredAudioLanguageCode = code) }
                applyPreferredTrackLanguages()
            }
        }
        viewModelScope.launch {
            preferencesRepository.preferredSubtitleLanguage.collect { code ->
                userPreferredSubtitleLanguage = code
                applyPreferredTrackLanguages()
            }
        }
""", "")
    change(vm, """        val initialPrefAudioLang = kotlinx.coroutines.runBlocking {
            try { preferencesRepository.preferredAudioLanguage.first() } catch (_: Throwable) { "en" }
        }
        val initialPrefSubLang = kotlinx.coroutines.runBlocking {
            try { preferencesRepository.preferredSubtitleLanguage.first() } catch (_: Throwable) { "en" }
        }
        if (!hasManualAudioTrackSelection) {
            userPreferredAudioLanguage = initialPrefAudioLang.takeIf { it != "auto" }
        }
        _uiState.update { it.copy(preferredAudioLanguageCode = initialPrefAudioLang) }
        userPreferredSubtitleLanguage = initialPrefSubLang
""", "")
    change(vm, """    private var userExplicitServerSelection: Boolean = false""",
           """    @Volatile private var userExplicitServerSelection: Boolean = false
    @Volatile private var playbackPins = com.euthopiar.PlaybackPins()

    internal fun changePin(kind: com.euthopiar.PinKind, value: String) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPlaybackPins(
                    audio = value.takeIf { kind == com.euthopiar.PinKind.AUDIO },
                    caption = value.takeIf { kind == com.euthopiar.PinKind.CAPTION },
                    server = value.takeIf { kind == com.euthopiar.PinKind.SERVER }
                )
                showToast(if (value.isEmpty() || value == "auto") "Pin removed" else "Pinned for future playback")
            } catch (_: java.io.IOException) {
                showToast("Couldn't save pin. Try again.")
            }
        }
    }
""")
    change(vm, "\n        captionsDisabledForItem = false\n",
           """
        captionsDisabledForItem = false
        userExplicitServerSelection = false
        hasManualAudioTrackSelection = false
""")
    change(vm, "        streamJob = viewModelScope.launch(Dispatchers.IO) {",
           """        streamJob = viewModelScope.launch(Dispatchers.IO) {
            val pins = preferencesRepository.playbackPins.first()
            withContext(Dispatchers.Main.immediate) {
                playbackPins = pins
                userPreferredAudioLanguage = pins.audio.takeUnless { it == "auto" }
                userPreferredSubtitleLanguage = pins.caption
                _uiState.update { it.copy(preferredAudioLanguageCode = pins.audio) }
                applyPreferredTrackLanguages()
            }""")
    change(vm, """        val audioPref = userPreferredAudioLanguage
        if (!audioPref.isNullOrBlank() && audioPref != "auto") {
            builder.setPreferredAudioLanguage(audioPref)
        }""",
           """        builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setPreferredAudioLanguage(userPreferredAudioLanguage)
            .setPreferredTextLanguage(null)""")
    change(vm, "if (preferredTrack != null && !effectiveSelected.isAuto) {",
           "if (preferredTrack != null && !effectiveSelected.isAuto && !preferredTrack.isSelected) {")
    change(vm, "            val preferredTrack = if (prefLang != null",
           """            val preferredTrack = (if (hasManualAudioTrackSelection) {
                detectedAudio.firstOrNull { it.id == _uiState.value.selectedAudioTrack.id }
            } else null) ?: if (prefLang != null""")
    change(vm, """        val eligible = servers.filter { !it.isCloudStream && it.id !in failedServerIds }
        if (eligible.isEmpty()) return null
        val healthy = eligible.filter { it.healthCategory != ServerHealthCategory.UNWATCHABLE }
        val pool = healthy.ifEmpty { eligible }""",
           """        val pool = playbackPins.pool(servers, failedServerIds)""")
    change(vm, "if (isPrimeCandidate(option, hasDebrid, prefHeight)) {",
           """if ((playbackPins.server.isEmpty() || playbackPins.matches(option)) &&
                                        option.id !in failedServerIds && isPrimeCandidate(option, hasDebrid, prefHeight)) {""")
    change(vm, "if (isActive && !hasStartedPlayback) {",
           "if (isActive && !hasStartedPlayback && !userExplicitServerSelection) {")
    change(vm, "if (shouldUpgrade) {",
           "if (playbackPins.shouldUpgrade(curSelected, option, videoFrameRendered, shouldUpgrade)) {")
    change(vm, "val targetServer = _uiState.value.availableServers.firstOrNull { it.id !in failedServerIds && !it.isCloudStream } ?: option",
           "val targetServer = pickBestAutoPlayCandidate(_uiState.value.availableServers, hasDebrid, sortPrefHeight) ?: option")

    change(controls, 'if (primary == fx.on("subsFirst"))',
           'if (primary == (fx.on("alwaysCaption") || fx.on("subsFirst")))')
    change(controls, "private fun DockBareIcon(", "internal fun DockBareIcon(")
    change(controls, "if (onOpenAudioSubtitles != null) onOpenAudioSubtitles() else onOpenSubtitles()",
           "onOpenSubtitles()")
    change(screen, "            // Layer 9.5: Unlock Button",
           """            com.euthopiar.CaptionShortcut(
                uiState, covered = isInPip || isEpisodeOverlayActive || showCastPickerSheet || showTvCompanionSheet,
                modifier = Modifier.align(Alignment.TopEnd)
            ) { viewModel.openSidePanel(PlayerSidePanelType.SUBTITLES) }

            // Layer 9.5: Unlock Button""")

    # Pin controls are siblings of row selection targets in both layout variants.
    def wrap(path, expression, wrapper, expected):
        matches = list(re.finditer(expression, path.read_text(), flags=re.MULTILINE))
        if len(matches) != expected:
            raise ValueError(f"Review {wrapper} in upstream {path.name}: {len(matches)} matches")
        for match in matches:
            old = match.group()
            spaces = match.group(1)
            change(path, old, spaces + wrapper + " {\n" + indent(old, "    ") + "\n" + spaces + "}")

    wrap(screen, r"^(            )PlayerSidePanel\(\n(?: .+\n)+?\1\)$",
         "if (uiState.activeSidePanel != PlayerSidePanelType.NONE) com.euthopiar.PinPanel(viewModel::changePin)", 1)

    def row(name, callback, kind, value, count):
        expression = (r"^( +)" + name + r"\(\n(?: +[^\n]+\n){1,5}? +onClick = \{ " +
                      re.escape(callback) + r" \}\n\1\)$")
        wrap(panel, expression, f"com.euthopiar.PinRow(com.euthopiar.PinKind.{kind}, {value})", count)

    row("DrawerSelectionRow", "onSelectAudioTrack(track)", "AUDIO",
        "if (track.isAuto) null else com.euthopiar.PlaybackPins.language(track.language, track.displayName)", 2)
    row("DrawerSelectionRow", 'onSelectSubtitle(SubtitleOption("off", "Off"))', "CAPTION", '"off"', 2)
    row("DrawerSelectionRow", "onSelectSubtitle(sub)", "CAPTION",
        "com.euthopiar.PlaybackPins.language(sub.language, sub.label)", 2)
    row("StreamHeroCard", "onSelectServer(heroServer)", "SERVER",
        "com.euthopiar.PlaybackPins.serverKey(heroServer)", 1)
    row("SourceItemRow", "onSelectServer(server)", "SERVER",
        "com.euthopiar.PlaybackPins.serverKey(server)", 2)
