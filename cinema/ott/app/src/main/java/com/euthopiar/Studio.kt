package com.euthopiar

import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.euthopiar.data.preferences.PreferencesRepository
import com.euthopiar.ui.player.PlaybackLanguageOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val LocalStudio = compositionLocalOf<(String) -> Unit> { {} }
internal val accents = listOf(0xffff514d,0xff64bbff,0xff55e3bb,0xffb997ff,0xffffc05d,0xffff89bb,0xffeffaff)
internal fun Effects.tint() = Color(accents.getOrElse(choice("accent")) { accents.first() })
internal fun Effects.track() = if (!on("redTrack")) Color.White else when (choice("trackInk")) {
    1 -> tint()
    2 -> Color(0xff64bbff)
    3 -> Color(0xffffc05d)
    4 -> Color(0xff55e3bb)
    5 -> Color(0xffff89bb)
    else -> Color(0xffff4444)
}
internal fun Effects.back(fallback: Color): Color = if (on("black")) Color.Black else when(choice("palette")) {
    1 -> Color(0xff16181d)
    2 -> Color(0xff09152d)
    3 -> Color(0xff210e27)
    4 -> Color(0xff061e1b)
    5 -> Color(0xff251510)
    else -> fallback
}
internal fun Effects.sheet(base: Color) = when(choice("material")) {
    1 -> Color.Black
    2 -> androidx.compose.ui.graphics.lerp(Color(0xff202435),tint(),.105f).copy(alpha=.965f)
    else -> base
}
internal fun Effects.dockSize() = when (choice("buttonSize",1)) { 0 -> 28.dp; 2 -> 40.dp; else -> 32.dp }
internal fun Effects.dockShape() = RoundedCornerShape(when(choice("buttonShape")) {1 -> 32; 2 -> 17; else -> 50})
internal fun Effects.weight() = when(choice("weight",1)) {0 -> .62f; 2 -> 1.55f; else -> 1f}
internal fun Effects.thumb() = when(choice("thumb",1)) {0 -> .75f; 2 -> 1.4f; else -> 1f}

@Composable
internal fun StudioHost(fx: Effects, content: @Composable () -> Unit) {
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    val open = remember { { name: String -> page = name } }
    val context = LocalContext.current
    LaunchedEffect(context,fx.on("refresh"),fx.on("motion")) {
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
        if (activity != null) HostHooks.styles.accept(activity,null)
    }
    val scheme = MaterialTheme.colorScheme
    val bg = fx.back(scheme.background)
    val tinted = fx.choice("palette") != 0
    val black = fx.on("black")
    val accent = fx.tint()
    val custom = remember(scheme,bg,tinted,black,accent) {
        scheme.copy(background = bg, tertiary = accent,
            surface = if (tinted || black) bg else scheme.surface,
            surfaceVariant = if (tinted) androidx.compose.ui.graphics.lerp(bg,Color.White,.09f) else scheme.surfaceVariant)
    }
    CompositionLocalProvider(LocalStudio provides open) {
        MaterialTheme(colorScheme=custom,typography=MaterialTheme.typography,shapes=MaterialTheme.shapes) {
            content()
            page?.let { start ->
                Dialog(onDismissRequest = { page = null }, properties = DialogProperties(
                    usePlatformDefaultWidth = false, dismissOnClickOutside = false, dismissOnBackPress = false
                )) { StudioPanel(start) { page = null } }
            }
        }
    }
}

// A reflection tracks the pointer. Observe the initial pass without consuming scroll or clicks.
// Only the touched layer redraws. No timers or frame callbacks are left running at rest.
@Composable
internal fun Modifier.reflection(tint: Color): Modifier {
    val theme = LocalStudioTheme.current
    if (!theme.glass || !theme.motion) return this
    val point = remember { mutableStateOf<Offset?>(null) }
    return pointerInput(Unit) {
        awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            try {
                point.value=down.position
                do {
                    val move=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id==down.id }
                    point.value=move?.position
                } while (move?.pressed==true)
            } finally { point.value=null }
        }
    }.drawWithCache {
        val radius=110.dp.toPx()
        val light=Brush.radialGradient(listOf(Color.White.copy(.18f),tint.copy(.12f),Color.Transparent),
            center=Offset.Zero,radius=radius)
        onDrawBehind {
            point.value?.let { p ->
                drawContext.canvas.save()
                drawContext.canvas.translate(p.x,p.y)
                drawCircle(light,radius,center=Offset.Zero)
                drawContext.canvas.restore()
            }
        }
    }
}
private val audio = PlaybackLanguageOptions.audioLanguages
private val captions = PlaybackLanguageOptions.subtitleLanguages
private val descriptions = mapOf(
    "Appearance" to "Personalize colors, sheets and navigation.",
    "Effects" to "Snow, Sakura and stars stay off your video.",
    "Posters" to "Fine-tune the artwork in your library.",
    "Player" to "Use your preferred tracks and server when available.",
    "Timeline" to "Style the playhead, scrub trail and Sakuga effects.",
    "Lighting" to "Use Fit in landscape to leave room for light."
)

private fun matchesLanguage(term: String, label: String, values: List<Pair<String,String>>) =
    label.contains(term,true) || values.any { it.second.contains(term,true) }

@Composable
internal fun StudioPanel(start: String, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences(HostHooks.OPTIONS,Context.MODE_PRIVATE) }
    val initial = remember { StudioCatalog.normalize(store.all) }
    var draft by rememberSaveable { mutableStateOf(initial) }
    val repo = remember { PreferencesRepository.getInstance(context.applicationContext) }
    val pins by repo.playbackPins.collectAsState(initial=PlaybackPins())
    var audioDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var captionDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var clearServer by rememberSaveable { mutableStateOf(false) }
    val fx = remember(draft) { Effects(draft) }
    val tint = fx.tint()
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    var group by rememberSaveable { mutableStateOf(start.takeIf { it in StudioCatalog.sections } ?: "Appearance") }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerSearch by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    val term = search.orEmpty().trim()
    val visible = remember(group,term) {
        if (term.isEmpty()) StudioCatalog.sections.getValue(group)
        else StudioCatalog.all.values.filter { opt -> opt.title.contains(term,true) ||
            opt.values.any { it.contains(term,true) } || opt.hint.contains(term,true) }
    }
    val showAudio = if (term.isEmpty()) group=="Player" else remember(term) { matchesLanguage(term,AUDIO,audio) }
    val showCaption = if (term.isEmpty()) group=="Player"
        else remember(term) { matchesLanguage(term,"$CAPTION subtitles default subtitle language",captions) }
    val showGrade = (group=="Player" && term.isEmpty()) || term.isNotEmpty() && "MeeVision color grading profiles LUT".contains(term,true)
    val showServer = if (term.isEmpty()) group=="Player" else "$SERVER source stream".contains(term,true)
    fun back() {
        if (saving) return
        when {
            pickerSearch != null -> pickerSearch = null
            picker != null -> picker = null
            search != null -> { search = null; scroll.requestScrollToItem(0) }
            else -> close()
        }
    }
    androidx.activity.compose.BackHandler { back() }
    fun save() {
        if (saving) return
        saving = true
        error = false
        val changes = Bundle()
        for ((key,value) in draft) if (initial[key] != value) {
            if (value is Boolean) changes.putBoolean(key,value)
            if (value is Int) changes.putInt(key,value)
        }
        val selectedAudio = audioDraft
        val selectedCaption = captionDraft
        val server = if (clearServer) "" else null
        scope.launch {
            val ok = try {
                withContext(Dispatchers.IO) {
                    val written = changes.isEmpty || HostHooks.save.apply(context.applicationContext,changes)
                    if (written) {
                        if (selectedAudio != null || selectedCaption != null || server != null) {
                            repo.setPlaybackPins(selectedAudio,selectedCaption,server)
                        }
                        val edit = store.edit()
                        for (key in changes.keySet()) when (val v = changes.get(key)) {
                            is Boolean -> edit.putBoolean(key,v)
                            is Int -> edit.putInt(key,v)
                        }
                        edit.apply()
                    }
                    written
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { false }
            saving = false
            if (ok) close() else error = true
        }
    }
    val groups = remember(visible,term) {
        if (term.isEmpty()) studioGroups(visible)
        else StudioCatalog.sections.mapValues { (_,options) -> options.filter { it in visible } }
            .filterValues { it.isNotEmpty() }
    }.toList()
    StudioStyle(fx) {
        val colors = LocalStudioTheme.current
        val bigType = LocalDensity.current.fontScale > 1.35f
        BoxWithConstraints(Modifier.fillMaxSize().studioWallpaper(colors).safeDrawingPadding().imePadding(),
            contentAlignment=Alignment.TopCenter) {
            val split = (maxWidth >= 590.dp && maxHeight <= 460.dp) || maxWidth >= 840.dp
            val compact = maxWidth < 350.dp
            // Let the selector scroll away when it would take most of the available window.
            val scrollTabs = bigType || maxHeight < 300.dp || (maxWidth < 590.dp && maxHeight < 430.dp)
            val tabs: @Composable () -> Unit = {
                StudioSegments(studioSections,studioSections.indexOf(group),!saving,tabs=true) { index ->
                    group = studioSections[index]
                    scroll.requestScrollToItem(0)
                }
            }
            Column(Modifier.widthIn(max=if (split) 920.dp else 680.dp).fillMaxSize()
                .padding(horizontal=if (compact) 12.dp else 16.dp)) {
                val pick = picker
                if (pick != null) {
                    val title = StudioCatalog.all[pick]?.title ?: pick
                    val selected = when (pick) {
                        AUDIO -> audioDraft ?: pins.audio
                        CAPTION -> captionDraft ?: pins.caption
                        else -> draft.getValue(pick).toString()
                    }
                    StudioHeader(title,pickerSearch,true,false,::back,::save) { pickerSearch = it }
                    StudioPicker(pick,selected,pickerSearch.orEmpty(),tint) { code ->
                        when (pick) {
                            AUDIO -> audioDraft=code
                            CAPTION -> captionDraft=code
                            else -> draft = draft + (pick to StudioCatalog.all.getValue(pick).checked(code.toInt()))
                        }
                        pickerSearch = null
                        picker = null
                    }
                    return@Column
                }
                StudioHeader("My OTT",search,!saving,true,::back,::save) {
                    search=it
                    scroll.requestScrollToItem(0)
                }
                if (search == null && !scrollTabs) tabs()
                if (error) Text("Couldn’t save. Try again.",Modifier.padding(8.dp),
                    color=if(colors.sky) Color(0xff77142a) else Color(0xffffb2ac))
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    if (split && search == null) {
                        Column(Modifier.fillMaxWidth(.34f).padding(end=14.dp,top=12.dp,bottom=12.dp)
                            .verticalScroll(rememberScrollState())) {
                            StudioPreview(group,fx,stacked=true)
                        }
                    }
                    LazyColumn(state=scroll,modifier=Modifier.weight(1f),
                        contentPadding=PaddingValues(bottom=28.dp)) {
                        if (scrollTabs && search == null) item("sections") { tabs() }
                        if (!split && search == null) item("sample") {
                            Spacer(Modifier.height(12.dp))
                            StudioPreview(group,fx,stacked=bigType)
                        }
                        if (showGrade || showAudio || showCaption || showServer) item("defaults") {
                            StudioGroup("Playback preferences") {
                                if (showGrade) ChoiceRow("MeeVision","Color grading","Profiles and custom LUTs",fx,!saving) {
                                    HostHooks.vision.accept(context)
                                }
                                if (showCaption) {
                                    val selected = captionDraft ?: pins.caption
                                    ChoiceRow(CAPTION,CAPTION,PlaybackLanguageOptions.labelForSubtitle(selected),fx,!saving) {
                                        picker=CAPTION
                                    }
                                }
                                if (showAudio) {
                                    val selected = audioDraft ?: pins.audio
                                    ChoiceRow(AUDIO,AUDIO,PlaybackLanguageOptions.labelForAudio(selected),fx,!saving) {
                                        picker=AUDIO
                                    }
                                }
                                if (showServer) {
                                    val saved = pins.server
                                    val pinned = saved.isNotEmpty() && !clearServer
                                    StudioRow(SERVER,SERVER,if (pinned) PlaybackPins.serverLabel(saved) else null,pinned,
                                        Modifier,if (pinned) "" else if (clearServer) "Pin will be removed on save."
                                        else "Pin a server in the player’s Sources menu.") {
                                        if (saved.isNotEmpty()) StudioAction(if (clearServer) "Undo" else "Clear",
                                            !saving) { clearServer=!clearServer }
                                    }
                                }
                            }
                        }
                        items(groups,key={ it.first }) { (heading,options) ->
                            StudioGroup(heading) {
                                for (option in options) key(option.id) {
                                    StudioOption(option,draft.getValue(option.id),fx,!saving,{ picker=option.id }) {
                                        draft = draft + (option.id to option.checked(it))
                                    }
                                }
                            }
                        }
                        if (visible.isEmpty() && !showCaption && !showAudio && !showServer && !showGrade)
                            item("empty") { EmptySearch() }
                        if (search == null) item("reset") {
                            Box(Modifier.fillMaxWidth().padding(top=18.dp),contentAlignment=Alignment.Center) {
                                StudioAction("Reset this section",!saving) {
                                    draft = draft + visible.associate { it.id to it.initial }
                                    if (group=="Player") {
                                        captionDraft="en"
                                        audioDraft="en"
                                        clearServer=true
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioPreview(group: String, fx: Effects, stacked: Boolean) {
    val colors = LocalStudioTheme.current
    val card = Modifier.fillMaxWidth().studioPane().reflection(colors.ink).padding(14.dp)
    val label: @Composable (Modifier) -> Unit = { position ->
        Column(position) {
            Text(group,Modifier.semantics { heading() },color=colors.ink,fontSize=19.sp,
                lineHeight=24.sp,letterSpacing=(-.35).sp,fontWeight=FontWeight.Bold)
            Text(descriptions[group].orEmpty(),Modifier.padding(top=4.dp),color=colors.muted,
                fontSize=13.sp,lineHeight=18.sp)
        }
    }
    if (stacked) Column(card) {
        SectionArt(group,fx,Modifier.fillMaxWidth().height(95.dp))
        label(Modifier.padding(top=10.dp))
    } else Row(card,verticalAlignment=Alignment.CenterVertically) {
        label(Modifier.weight(1f).padding(start=2.dp,end=12.dp))
        SectionArt(group,fx,Modifier.fillMaxWidth(.4f).height(84.dp))
    }
}
