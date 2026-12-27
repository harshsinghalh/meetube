"""Customization adapters checked against the reviewed Euthopiar revision."""
from textwrap import indent, dedent


def between(path, start, end, change, transform):
    source = path.read_text()
    assert source.count(start) == 1, (path.name, start)
    first = source.index(start)
    last = source.index(end, first)
    old = source[first:last]
    change(path, old, transform(old))


def install(code, change):
    ui = code / "ui"
    settings = ui / "settings/SettingsRootScreen.kt"
    change(settings,'    val context = LocalContext.current\n',
           '    val context = LocalContext.current\n    val openStudio = com.euthopiar.LocalStudio.current\n')
    change(settings,'                item(key = "account_row") {','''                item(key = "myott_customizations") {
                    SettingsHairlineRow(
                        title = "Customize My OTT",
                        subtitle = "Themes, effects, player buttons, timeline and lighting",
                        icon = SettingsPage.Appearance.icon,
                        onClick = { openStudio("Appearance") }
                    )
                }
                item(key = "account_row") {''')
    change(settings,'title = "My OTT",','title = "Local videos and updates",')
    change(settings,'subtitle = "Side lighting, Sakuga, local videos & companion updates"',
           'subtitle = "Local library, player handoffs and update checks"')

    nav = ui / "navigation/AppNavHost.kt"
    change(nav, "    val cardScaleMode by preferencesRepository", """    val studio = com.euthopiar.LocalEffects.current
    val chosenCards by preferencesRepository""")
    change(nav, "    val navbarStyle by preferencesRepository", """    val cardScaleMode = when (studio.choice("cards")) {
        1 -> com.euthopiar.data.preferences.CardScaleMode.COMPACT
        2 -> com.euthopiar.data.preferences.CardScaleMode.BALANCED
        3 -> com.euthopiar.data.preferences.CardScaleMode.FLAGSHIP
        else -> chosenCards
    }
    val chosenNav by preferencesRepository""")
    change(nav,'    val isAmoledMode by preferencesRepository','''    val navbarStyle = when(studio.choice("navStyle")) {
        1 -> com.euthopiar.data.preferences.NavbarStyle.FLOATING
        2 -> com.euthopiar.data.preferences.NavbarStyle.DOCKED
        else -> chosenNav
    }
    val savedAmoled by preferencesRepository''')
    change(nav,'    val isUiBlurEnabled by preferencesRepository','    val savedBlur by preferencesRepository')
    change(nav,'    val selectedGlass by preferencesRepository','''    val isAmoledMode = studio.on("black") || (studio.choice("palette") == 0 && savedAmoled)
    val isUiBlurEnabled = studio.on("blur") && savedBlur
    val selectedGlass by preferencesRepository''')
    # Animated navigation already redraws its source. A forced texture capture on
    # every transition frame doubles the work. Keep the start and settled samples.
    between(nav,'                val visibleEntries by navController.visibleEntries.collectAsState()',
            '                val isLiquidStyleActive =',change,
            lambda _: """                val isHomeActiveRoute = currentRoute == NavTab.HOME.route
                val captureNavHostLiquid = captureLiquidBackdrop && !isFullscreen && !isHomeActiveRoute
                val transitioning = visibleEntries.size > 1
                LaunchedEffect(currentRoute, transitioning, captureLiquidBackdrop, isAnyFullscreenVisible, studio) {
                    if (!captureLiquidBackdrop || isAnyFullscreenVisible) return@LaunchedEffect
                    liquidBackdropController.forceRefresh()
                    if (transitioning && !studio.on("adaptive")) {
                        repeat(45) {
                            withFrameNanos { }
                            liquidBackdropController.forceRefresh()
                        }
                    } else if (!transitioning) {
                        withFrameNanos { }
                        liquidBackdropController.forceRefresh()
                    }
                }
""")
    change(nav, "isVisible = navbarVisible.value && !isAnyFullscreenVisible",
           'isVisible = (studio.on("fixed") || navbarVisible.value) && !isAnyFullscreenVisible',2)
    change(nav, 'if (showBottomNav && navbarVisible.value)', 'if (showBottomNav && (studio.on("fixed") || navbarVisible.value))')
    change(nav, 'val reduceMotion = LocalReduceMotion.current',
           'val reduceMotion = LocalReduceMotion.current || !com.euthopiar.LocalEffects.current.on("tabMotion")')
    change(nav, '            var showNavbarProfileSwitcher by remember', '''            // Only draw on browsing routes. Never leak particles through the transition to video.
            if (studio.choice("where")==1 && visibleEntries.none { it.destination.route?.startsWith("player") == true } &&
                (currentRoute.substringBefore('?') in listOf(NavTab.SEARCH.route, NavTab.LIBRARY.route,
                    NavTab.PROFILE.route, "downloads", "recommender"))) {
                com.euthopiar.HomeDecor()
            }
            LaunchedEffect(currentRoute) {
                if (currentRoute == NavTab.SEARCH.route && studio.on("search") && !reduceMotion)
                    activity?.let { com.euthopiar.HostHooks.search.accept(it) }
            }
            var showNavbarProfileSwitcher by remember''')
    change(ui/"home/HomeScreen.kt",'scrollFraction = { headerScrollFraction },',
           'scrollFraction = if (com.euthopiar.LocalEffects.current.on("fixedTop")) ({ 0f }) else ({ headerScrollFraction }),')

    change(ui/"details/MediaDetailsScreen.kt", "        // Full Trailer Interactive In-Window Overlay",
           '''        if (!isTrailerPlaybackActive && !showTrailerDialog && com.euthopiar.LocalEffects.current.choice("where")==1)
            com.euthopiar.HomeDecor()

        // Full Trailer Interactive In-Window Overlay''')
    bar = ui/"navigation/FloatingNavbar.kt"
    change(bar,'                    Box(modifier = contentPaddingModifier) {','                    if (isLiquidGlass && !reduceMotion) {\n                        androidx.compose.ui.viewinterop.AndroidView(\n                            factory = { context -> com.euthopiar.HostHooks.prism.apply(context) },\n                            modifier = Modifier.matchParentSize()\n                        )\n                        androidx.compose.runtime.LaunchedEffect(selectedIndexForPill) {\n                            com.euthopiar.HostHooks.pulse.run()\n                        }\n                    }\n                    Box(modifier = contentPaddingModifier) {',2)
    change(bar,'import androidx.compose.ui.unit.sp','import androidx.compose.ui.unit.sp\nimport com.euthopiar.tint')
    change(bar,"val reduceMotion = LocalReduceMotion.current",
           'val reduceMotion = LocalReduceMotion.current || !com.euthopiar.LocalEffects.current.on("tabMotion")',2)
    change(bar,'                val handleTabClick: () -> Unit = {\n                    onTabRipple(i)','''
                val fx = com.euthopiar.LocalEffects.current
                val labels = fx.on("labels")
                val glow = when(fx.choice("bloom",1)) {
                    0 -> Color.Transparent
                    2 -> fx.tint()
                    3 -> listOf(Color(0xffff595e), Color(0xff60d5ff), Color(0xfff1c75c), Color(0xffa5ffcf), Color(0xffed93ff))[tab.ordinal % 5]
                    else -> Color.White
                }
                val handleTabClick: () -> Unit = {
                    onTabRipple(i)''')
    change(bar,'.size(if (tab == NavTab.PROFILE && style == NavbarStyle.DOCKED) 32.dp else 28.dp)',
           '.size(if (labels) 20.dp else if (tab == NavTab.PROFILE && style == NavbarStyle.DOCKED) 32.dp else 28.dp)')
    change(bar,'val haloTint = if (isLiquidGlass) Color.White else Color(0xFFB8C6E4)','val haloTint = glow')
    change(bar,'if (sAlpha > 0.01f) {','''if (glow != Color.Transparent && isHighlighted && fx.choice("bloom",1) >= 2) {
                                    drawCircle(brush = Brush.radialGradient(listOf(glow.copy(alpha=.48f),Color.Transparent),
                                        radius=size.maxDimension*.96f),radius=size.maxDimension*.96f)
                                }
                                if (glow != Color.Transparent && sAlpha > 0.01f) {''')
    change(bar,'''                                tint = tint,
                                modifier = Modifier.size(Dimens.iconL)
                            )
                        }
                    }''','''                                tint = tint,
                                modifier = Modifier.size(if(labels) 20.dp else Dimens.iconL)
                            )
                        }
                    }
                    if (labels) Text(tabLabel,color=tint,maxLines=1,fontSize=10.sp,lineHeight=12.sp,
                        overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)''')

    sheet = ui/"components/AppBottomSheet.kt"
    change(sheet,'import androidx.compose.ui.graphics.Color\n','import androidx.compose.ui.graphics.Color\nimport com.euthopiar.sheet\n')
    change(sheet,'containerColor = containerColor,','containerColor = com.euthopiar.LocalEffects.current.sheet(containerColor),')
    glass = ui/"theme/EuthopiarGlassTokens.kt"
    change(glass,'package com.euthopiar.ui.theme','package com.euthopiar.ui.theme\n\nimport com.euthopiar.sheet')
    change(glass, '    val isDialogRole = surfaceRole == GlassSurfaceRole.MODAL_DIALOG', '''    val isDialogRole = surfaceRole == GlassSurfaceRole.MODAL_DIALOG
    val studio = com.euthopiar.LocalEffects.current
    if ((isSheetRole || isDialogRole) && studio.choice("material") != 0) {
        return@composed this.clip(shape).background(studio.sheet(Color.Black),shape)
    }''')
    if 'import androidx.compose.ui.draw.clip\n' not in glass.read_text():
        change(glass, 'import com.euthopiar.sheet', 'import com.euthopiar.sheet\nimport androidx.compose.ui.draw.clip')
    if 'import androidx.compose.foundation.background\n' not in glass.read_text():
        change(glass, 'import com.euthopiar.sheet', 'import com.euthopiar.sheet\nimport androidx.compose.foundation.background')
    card = ui/"components/PosterCard.kt"
    change(card,'import androidx.compose.ui.unit.dp','import androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.sp\nimport com.euthopiar.track')
    change(card,'    val cardShape = RoundedCornerShape(CardDimensions.posterCornerRadius(scaleMode))','''    val fx = com.euthopiar.LocalEffects.current
    val cardShape = RoundedCornerShape(when(fx.choice("radius")) {
        1 -> 0.dp
        2 -> 8.dp
        3 -> 16.dp
        4 -> 24.dp
        else -> CardDimensions.posterCornerRadius(scaleMode)
    })''')
    change(card,'.border(Dimens.HairlineWidth, EuthopiarColors.HairlineDividerSubtle, cardShape)',
           '.then(if(fx.on("outlines")) Modifier.border(Dimens.HairlineWidth,EuthopiarColors.HairlineDividerSubtle,cardShape) else Modifier)')
    change(card,'            ReleaseStatusBadge(','''            if (year != null && year > 0 && fx.on("years"))
                androidx.compose.material3.Text(year.toString(),color=androidx.compose.ui.graphics.Color.White,
                    fontSize=11.sp,lineHeight=14.sp,modifier=Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .background(androidx.compose.ui.graphics.Color(0xcc08090f),RoundedCornerShape(6.dp))
                        .padding(horizontal=6.dp,vertical=3.dp))
            if (fx.on("badges")) ReleaseStatusBadge(''')
    change(card,'if (showTitleBelow) {','if (showTitleBelow && fx.on("titles")) {')
    change(card,'rawRating = rating,','rawRating = if (fx.on("ratings")) rating else null,')
    change(card,'color = androidx.compose.ui.graphics.Color(0xffff4444),','color = fx.track(),')
    player(ui/"player",change)


def player(folder, change):
    source = folder/"PlayerControls.kt"
    change(source, "import com.euthopiar.LocalEffects", """import com.euthopiar.LocalEffects
import com.euthopiar.dockShape
import com.euthopiar.dockSize
import com.euthopiar.thumb
import com.euthopiar.weight
import com.euthopiar.track""")
    change(source,'val timeline = remember { com.euthopiar.HostHooks.timeline.get() }',
           'val timeline = remember(fx) { com.euthopiar.HostHooks.timeline.get() }')
    change(source,'visible = isDragging && componentWidthPx > 0f,','visible = fx.on("pill") && isDragging && componentWidthPx > 0f,')
    change(source,'                    Text(\n                        text = deltaFormatted,','                    if (fx.on("offset")) Text(\n                        text = deltaFormatted,')
    change(source,'val h = trackHeight.toPx()','val h = trackHeight.toPx() * fx.weight()')
    change(source,'val knobR = knobSize.toPx() / 2f','val knobR = knobSize.toPx() * fx.thumb() / 2f')
    change(source,'if (bufferedFraction > 0f) {','if (fx.on("buffer") && bufferedFraction > 0f) {')
    change(source,'if (fx.on("redTrack")) Color(0xffff4444) else PlayerTokens.TrackPlayed','fx.track()')
    change(source,'''                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isDragging = true''','''                .pointerInput(fx.on("seekTap")) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val anchor = if (fx.on("seekTap")) down else
                            awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                                ?: return@awaitEachGesture
                        isDragging = true''')
    change(source,'(down.position.x / w).coerceIn(0f, 1f)', '(anchor.position.x / w).coerceIn(0f, 1f)')
    change(source,'import androidx.compose.foundation.gestures.awaitEachGesture',
           'import androidx.compose.foundation.gestures.awaitEachGesture\nimport androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation')
    change(folder/"PlayerViewModel.kt",'val timeout = customDelayMs ?: if (_uiState.value.isEpisodeSelectorOpen) 8000L else 3500L',
           '''val normal = getApplication<Application>().getSharedPreferences(com.euthopiar.HostHooks.OPTIONS,0)
                .getInt("hide",0)
            val timeout = customDelayMs ?: when (normal) {
                1 -> 2000L
                2 -> 5000L
                3 -> 8000L
                4 -> return
                else -> 3500L
            }''')
    between(source, '    var isExpanded by remember { mutableStateOf(false) }\n    var showRemainingTime',
            '/**\n * Bare Outline Dock Icon',change,dock)
    change(source,'val glass = LocalEffects.current.on("glass")','''val fx = LocalEffects.current
    val glass = fx.on("glass")''')
    change(source,'Modifier.size(PlayerTokens.SizeExpanderCircle).then(', 'Modifier.size(fx.dockSize()).then(')
    change(source,'Modifier.videoOverlayGlass(shape = PlayerTokens.RadiusCircle,\n                    pressState = press,',
           'Modifier.videoOverlayGlass(shape = fx.dockShape(),\n                    pressState = press,')
    change(source,'                    showTooltip = true\n                    scope.launch {',
           '                    if (fx.on("tips")) showTooltip = true\n                    scope.launch {')


def dock(text):
    # Keep upstream labels, click handlers, capability checks and the native chevron.
    first = text.index('            // 1. Audio Button')
    divider = text.index('            // Expanded items')
    extras = text.index('                    if (onOpenPip != null)')
    arrow = text.index('            // Expander Chevron')
    end = text.index('        Spacer(modifier = Modifier.width(Dimens.spacing8))',arrow)
    codes = ['audio','subs','quality','source','episodes','tuning','pip','external','cast','info']
    sections = ['// 1. Audio Button','// 2. Subtitles Button','// Video Quality Button',
                '// 3. Sources','// 4. Episodes','// 5. Settings / Tuning','// Expanded items',
                'if (onOpenPip != null)','if (onOpenExternalPlayer != null)',
                'if (onOpenCast != null)','if (onOpenInfo != null)']
    starts = [text.index(section) for section in sections]
    assert starts == sorted(starts)
    starts.append(text.rindex('                }\n            }',extras,arrow))
    blocks = [part for idx,part in enumerate(zip(starts,starts[1:])) if idx != 6]
    actions = []
    for name,(a,b) in zip(codes,blocks):
        body = dedent(' ' * (12 if a<extras else 20)+text[a:b].rstrip())
        actions.append('        if (primary == fx.on("'+name+'First")) {\n'+indent(body,'            ')+'\n        }')
    functions = '''
    val fx = LocalEffects.current
    val studio = com.euthopiar.LocalStudio.current
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(isExpanded) {
        if (isExpanded && !reduceMotion) kotlinx.coroutines.delay(PlayerTokens.DockExpandDurationMs.toLong())
        if (reduceMotion) scroll.scrollTo(if (isExpanded) scroll.maxValue else 0)
        else scroll.animateScrollTo(if (isExpanded) scroll.maxValue else 0)
    }

    @Composable
    fun actions(primary: Boolean) {
''' + '\n'.join(actions) + '''
        if (!primary) DockBareIcon(iconRes=R.drawable.myott_ic_player_speed_gauge,
            contentDescription="Customize My OTT", onClick={ isExpanded=false; studio("Player") })
    }

'''
    head = text[:first].replace('    // Chevron rotation', functions+'    // Chevron rotation')
    head = head.replace('.horizontalScroll(rememberScrollState())','.horizontalScroll(scroll)')
    expansion = text[divider:extras] + '''                    actions(false)
                }
            }
        }
'''
    # Pin the arrow outside the scrolling region on narrow screens.
    chevron = text[arrow:end].rstrip()
    assert chevron.endswith('        }')
    chevron = chevron[:-9].replace('PlayerTokens.SizeExpanderCircle','fx.dockSize()').replace(
        'shape = PlayerTokens.RadiusCircle','shape = fx.dockShape()')
    clock = text[end:].replace('        Box(\n            modifier = Modifier\n                .heightIn',
        '        if (fx.on("clock")) Box(\n            modifier = Modifier\n                .heightIn')
    return head+'            actions(true)\n'+expansion+chevron+'\n\n'+clock
