"""Checked adapters for the pinned public Compose screens. Fail on upstream drift."""


def install(code, change):
    ui = code / "ui"
    controls = ui / "player/PlayerControls.kt"
    change(ui / "player/PlayerViewModel.kt", ".setAudioProcessors(arrayOf(channelMixingAudioProcessor))",
           ".setAudioProcessors(com.euthopiar.HostHooks.audioChain(channelMixingAudioProcessor))")
    change(code / "MainActivity.kt", "AppNavHost(registry = PluginRegistry.Default)",
           "WithEffects { AppNavHost(registry = PluginRegistry.Default) }")
    change(ui / "navigation/AppNavHost.kt",
           "val glassStyle by preferencesRepository.glassStyle.collectAsState(initial = com.euthopiar.data.preferences.GlassStyle.LIQUID)",
           """val selectedGlass by preferencesRepository.glassStyle.collectAsState(initial = com.euthopiar.data.preferences.GlassStyle.LIQUID)
    val glassStyle = if (com.euthopiar.LocalEffects.current.on("glass")) selectedGlass
        else com.euthopiar.data.preferences.GlassStyle.FROSTED""")
    change(ui / "player/PlayerScreen.kt", "    val uiState by viewModel.uiState.collectAsState()",
           """    val uiState by viewModel.uiState.collectAsState()
    com.euthopiar.HableOtt.Bind(activity,mediaId,viewModel)""")
    change(ui / "player/PlayerScreen.kt", "                        view.player = exoPlayer",
           """                        view.player = exoPlayer
                        com.euthopiar.HostHooks.video.accept(view)""")

    change(controls, "package com.euthopiar.ui.player", """package com.euthopiar.ui.player

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.setProgress
import com.euthopiar.LocalEffects""")
    # Keep the existing PiP, Cast and Lock controls anchored to the end of the row.
    change(controls, """                .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing12)
                .graphicsLayer { alpha = scrubAlpha },""", """                .padding(
                    horizontal = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 380)
                        Dimens.spacing8 else Dimens.spacing24,
                    vertical = Dimens.spacing12
                )
                .graphicsLayer { alpha = scrubAlpha },""")
    change(controls, "                if (isPipSupported && onEnterPip != null) {", """                if (!isScreenLocked && !isScrubbing) {
                    com.euthopiar.HableOtt.Shortcut(Modifier.size(Dimens.minTouchTarget))
                }
                if (isPipSupported && onEnterPip != null) {""")
    change(controls, "var showTooltip by remember { mutableStateOf(false) }", """val press = rememberLiquidPressState()
    val progress = animateLiquidPressProgress(press.isPressed)
    val glass = LocalEffects.current.on("glass")
    var showTooltip by remember { mutableStateOf(false) }""")
    change(controls, """                onClickLabel = contentDescription,
                onLongClick = {""", """                onClickLabel = contentDescription,
                pressState = press,
                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                onLongClick = {""")
    change(controls, """        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (iconRes != null)""", """        Box(
            modifier = Modifier.size(PlayerTokens.SizeExpanderCircle).then(
                if (glass) Modifier.videoOverlayGlass(shape = PlayerTokens.RadiusCircle,
                    pressState = press, pressProgress = progress) else Modifier
            ),
            contentAlignment = Alignment.Center
        ) {
            if (iconRes != null)""")
    change(controls, """                Spacer(modifier = Modifier.height(Dimens.spacing2))
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeActiveDot)""", """                Box(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .size(PlayerTokens.SizeActiveDot)""")
    change(controls, """                        .videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = expanderPressState,
                            pressProgress = expanderPressProgress
                        )""", """                        .then(if (LocalEffects.current.on("glass")) Modifier.videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = expanderPressState,
                            pressProgress = expanderPressProgress
                        ) else Modifier)""")
    change(controls, "val activeFraction = if (isDragging) dragFraction else (currentPositionMs.toFloat() / effectiveDuration).coerceIn(0f, 1f)",
           """val activeFraction = if (isDragging) dragFraction else
        ((if (isScrubbing) scrubPositionMs else currentPositionMs).toFloat() / effectiveDuration).coerceIn(0f, 1f)
    val fx = LocalEffects.current
    val glow = fx.on("progress")
    val kinetic = !LocalReduceMotion.current && fx.on("timeline")
    val held = isDragging || isScrubbing
    val frames = com.euthopiar.scrubClock(held && kinetic)
    val timeline = remember { com.euthopiar.HostHooks.timeline.get() }""")
    change(controls, "this.contentDescription = progressDesc", """this.contentDescription = progressDesc
                    setProgress { fraction ->
                        if (durationMs <= 0 || !fraction.isFinite()) false else {
                            val target = (fraction.coerceIn(0f, 1f) * durationMs).toLong()
                            currentOnScrubStart(target)
                            currentOnScrubEnd(target)
                            true
                        }
                    }""")
    change(controls, "color = PlayerTokens.TrackPlayed,",
           'color = if (fx.on("redTrack")) Color(0xffff4444) else PlayerTokens.TrackPlayed,')
    change(controls, """            val knobX = playedWidth.coerceIn(knobR, width - knobR)
            drawCircle(""", """            val knobX = if (width < 2 * knobR) width / 2f else playedWidth.coerceIn(knobR, width - knobR)
            if (timeline != null && (glow || kinetic)) {
                frames.value // read in draw scope, never recompose the player on animation frames
                timeline.draw(drawContext.canvas.nativeCanvas, width, size.height, density,
                    knobX, knobR, held, glow, kinetic)
            } else drawCircle(""")
    change(controls, "val playSize = if (isPortrait)", """val animateTransport = !LocalReduceMotion.current && LocalEffects.current.on("transport")
    val playSize = if (isPortrait)""")
    change(controls, """                                    (fadeIn(tween(PlayerTokens.PlayPauseCrossfadeMs))""",
           """                                    if (!animateTransport) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                    else (fadeIn(tween(PlayerTokens.PlayPauseCrossfadeMs))""")

    home = ui / "home/HomeScreen.kt"
    change(home, "onRefresh = null", """onRefresh = {
                            if (!viewModel.isRefreshing.value) {
                                com.euthopiar.HostHooks.refresh.accept(context)
                                viewModel.refreshCatalog()
                            }
                        }""")
    change(home, "val isPreviewActive = quickActionItem != null",
           """val isPreviewActive = quickActionItem != null
        if (!isPreviewActive) com.euthopiar.HomeDecor()""")
    search = ui / "search/SearchScreen.kt"
    change(search, "package com.euthopiar.ui.search", "package com.euthopiar.ui.search\n\nimport com.euthopiar.searchLight")
    change(search, """                    .searchGlassSurface(
                        shape = ShapeCard,""", """                    .searchLight(isSearchFocused, query)
                    .searchGlassSurface(
                        shape = ShapeCard,""")
    change(search, "cursorBrush = SolidColor(TextPrimary)",
           'cursorBrush = SolidColor(if (com.euthopiar.LocalEffects.current.on("typing")) Color(0xff89eaff) else TextPrimary)')
    card = ui / "library/components/ContinueWatchingCard.kt"
    change(card, 'text = "Continue · $remainingText",',
           'text = if (com.euthopiar.LocalEffects.current.on("timeIcon")) "◷  $remainingText" else remainingText,')
    change(card, 'Box(\n            modifier = Modifier\n                .fillMaxWidth()\n                .height(LibraryDimens.progressBarHeight)',
           'if (com.euthopiar.LocalEffects.current.on("watched")) Box(\n            modifier = Modifier\n                .fillMaxWidth()\n                .height(LibraryDimens.progressBarHeight)')
    change(card, ".background(LibraryColors.ProgressFill)", ".background(androidx.compose.ui.graphics.Color(0xffff4444))")
    change(ui / "components/PosterCard.kt", "            if (progress != null && progress in 0f..1f)",
           'if (progress != null && progress in 0f..1f && com.euthopiar.LocalEffects.current.on("watched"))')
    change(ui / "components/PosterCard.kt", "progress = progress,",
           "progress = progress, color = androidx.compose.ui.graphics.Color(0xffff4444),")
    change(ui / 'details/AmbientBackdropPlayer.kt','        player.setVideoTextureView(textureView)','        player.setVideoTextureView(textureView)\n        com.euthopiar.HostHooks.grade.accept(player,textureView)')
    change(ui / 'components/TrailerPlayerSurface.kt','        player.setVideoTextureView(textureView)','        player.setVideoTextureView(textureView)\n        com.euthopiar.HostHooks.grade.accept(player,textureView)')
    change(ui / 'player/PlayerControls.kt','                    // Quick Aspect Ratio Expandable Accordion','                    com.euthopiar.MeeVisionButton()\n                    // Quick Aspect Ratio Expandable Accordion')
    captions(ui / "player/PlayerViewModel.kt", change)


def captions(model, change):
    # The public player hides the native subtitle view. The Compose renderer needs the
    # selected ID too, including when an embedded track appears after the initial manifest.
    change(model, 'private var userPreferredSubtitleLanguage: String = "en"',
           '''private var userPreferredSubtitleLanguage: String = "en"
    private var captionsDisabledForItem = false''')
    change(model, "val isSameShowTransition = isTv", """captionsDisabledForItem = false
        val isSameShowTransition = isTv""")
    change(model, "if (pref == \"off\") return false",
           'if (captionsDisabledForItem || pref == "off") return false')
    change(model, "fun selectSubtitle(option: SubtitleOption) {", """fun selectSubtitle(option: SubtitleOption) {
        captionsDisabledForItem = option.id == "off"
        applySubtitle(option, true)
    }

    private fun applySubtitle(option: SubtitleOption, manual: Boolean) {""")
    change(model, 'showToast("Subtitles: ${option.label}")', 'if (manual) showToast("Subtitles: ${option.label}")',
           3)
    change(model, "subtitleOptions.find { it.url == prevSelectedSubtitle.url }",
           "subtitleOptions.find { it.url != null && it.url == prevSelectedSubtitle.url }")
    change(model, 'val initialSubtitle = if (prevSelectedSubtitle.id != "off") {',
           '''val initialSubtitle = if (captionsDisabledForItem) subtitleOptions.first()
        else if (prevSelectedSubtitle.id.startsWith("embedded_")) defaultSubtitle ?: subtitleOptions.first()
        else if (prevSelectedSubtitle.id != "off") {''')
    change(model, "val detectedSubs = mutableListOf<SubtitleOption>()",
           """val detectedSubs = mutableListOf<SubtitleOption>()
        var preferredEmbedded: SubtitleOption? = null""")
    change(model, "detectedSubs.add(subOpt)", """detectedSubs.add(subOpt)
                    val mime = format.sampleMimeType.orEmpty()
                    if (group.isTrackSupported(i) && !mime.contains("pgs", true) && !mime.contains("vobsub", true)
                        && shouldAutoSelectSubtitle(lang ?: label)
                        && (preferredEmbedded == null || group.isTrackSelected(i))) preferredEmbedded = subOpt""")
    change(model, "val merged = (existing + detectedSubs).distinctBy { it.label }",
           """val merged = existing.filterNot { it.id.startsWith("embedded_") } + detectedSubs""")
    change(model, "                state.copy(availableSubtitles = merged)\n            }\n        }\n\n        // Video track validation",
           """                state.copy(availableSubtitles = merged)
            }
            if (_uiState.value.selectedSubtitle.id == "off" && !captionsDisabledForItem) {
                preferredEmbedded?.let { applySubtitle(it, false) }
            }
        }

        // Video track validation""")
