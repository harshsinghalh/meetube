package com.euthopiar

import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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

// Shared, static glass brushes. No offscreen full-window blur or continuously running clock.
private val LocalStudioGlass = staticCompositionLocalOf { true }
private val LocalStudioMotion = staticCompositionLocalOf { true }
private val studioRim = Brush.linearGradient(listOf(
    Color.White.copy(.48f),Color.White.copy(.10f),Color.White.copy(.045f),Color.White.copy(.27f)
))

@Composable
private fun Modifier.studioGlass(tint: Color, shape: Shape, strength: Float = .10f): Modifier {
    if (!LocalStudioGlass.current) return clip(shape).background(rowFill)
    val lens = remember(tint, strength) {
        Brush.linearGradient(listOf(
            lerp(Color(0xff31343b),tint,strength).copy(.9f),
            Color(0xde181a20),
            lerp(Color(0xff1e2128),tint,strength*.45f).copy(.88f)
        ))
    }
    return clip(shape).background(lens).border(1.dp,studioRim,shape)
}

// A reflection tracks the pointer. Observe the initial pass without consuming scroll or clicks.
// Only the touched layer redraws. No timers or frame callbacks are left running at rest.
@Composable
private fun Modifier.reflection(tint: Color): Modifier {
    if (!LocalStudioGlass.current || !LocalStudioMotion.current) return this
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
private val muted = Color(0xffc1c4ce)
private val rowFill = Color(0xff1b1b1d)
private val pill = RoundedCornerShape(50)
private val audio = PlaybackLanguageOptions.audioLanguages
private val captions = PlaybackLanguageOptions.subtitleLanguages
private const val AUDIO = "Pinned audio language"
private const val CAPTION = "Pinned caption language"
private const val SERVER = "Pinned server"

private val descriptions = mapOf(
    "Appearance" to "Personalize colors, sheets and navigation.",
    "Effects" to "Snow, Sakura and stars stay off your video.",
    "Posters" to "Fine-tune the artwork in your library.",
    "Player" to "Use your preferred tracks and server when available.",
    "Timeline" to "Style the playhead, scrub trail and Sakuga effects.",
    "Lighting" to "Use Fit in landscape to leave room for light."
)

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun SectionTabs(current: String, tint: Color, select: (String) -> Unit) {
    val motion = LocalStudioMotion.current
    val glass = LocalStudioGlass.current
    val track = rememberScrollState()
    // The cursor is measured in the scroll content's coordinate space. Moving
    // it invalidates only the draw pass, leaving the settings list untouched.
    val bounds = remember { mutableStateMapOf<String, Offset>() }
    val cursor = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val target = bounds[current]
    LaunchedEffect(target, motion) {
        if (target == null) return@LaunchedEffect
        if (!motion || cursor.value.y == 0f) cursor.snapTo(target)
        else cursor.animateTo(target, tween(185))
    }
    Box(Modifier.fillMaxWidth().studioGlass(tint,pill).reflection(tint)
        .horizontalScroll(track).padding(horizontal=3.dp)) {
        Row(Modifier.selectableGroup().drawWithCache {
            val top = 3.dp.toPx()
            val pad = 1.dp.toPx()
            val rim = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            val fill = Brush.verticalGradient(listOf(
                lerp(Color.White,tint,.45f).copy(.36f), tint.copy(.19f), tint.copy(.27f)))
            onDrawBehind {
                val point = cursor.value
                if (point.y > 2*pad && size.height > 2*top) {
                    val start = Offset(point.x+pad,top)
                    val extent = androidx.compose.ui.geometry.Size(point.y-2*pad,size.height-2*top)
                    if (glass) {
                        drawRoundRect(fill,start,extent,radius)
                        drawRoundRect(studioRim,start,extent,radius,style=rim)
                    } else drawRoundRect(tint.copy(.24f),start,extent,radius)
                }
            }
        }) {
            for (name in StudioCatalog.sections.keys) {
                val selected = current == name
                val request = remember { BringIntoViewRequester() }
                LaunchedEffect(selected) { if (selected) request.bringIntoView() }
                Box(Modifier.onPlaced { coordinates ->
                    bounds[name]=Offset(coordinates.positionInParent().x,coordinates.size.width.toFloat())
                }.bringIntoViewRequester(request).heightIn(min=50.dp)
                    .selectable(selected,role=Role.Tab) { if (!selected) select(name) }
                    .padding(horizontal=14.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
                    Text(name,fontSize=14.sp,fontWeight=FontWeight.SemiBold,
                        color=if (selected) Color.White else muted)
                }
            }
        }
    }
}

@Composable
private fun Toolbar(title: String, tint: Color, query: String?, enabled: Boolean, showSave: Boolean,
                    back: () -> Unit, save: () -> Unit, search: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick=back,enabled=enabled) {
            Icon(Icons.Rounded.ChevronLeft,if (showSave && query == null) "Cancel" else "Back",
                Modifier.size(40.dp).studioGlass(tint,pill).reflection(tint).padding(7.dp),tint=Color.White)
        }
        if (query != null) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            val placeholder = if (showSave) "Find a customization" else "Find a language"
            BasicTextField(value=query,onValueChange={ search(it.take(60)) },singleLine=true,
                modifier=Modifier.weight(1f).focusRequester(focus).studioGlass(tint,pill)
                    .padding(horizontal=15.dp,vertical=12.dp).semantics { contentDescription=placeholder },
                cursorBrush=SolidColor(tint),textStyle=TextStyle(color=Color.White,fontSize=16.sp),
                decorationBox={ inner -> Box {
                    if (query.isEmpty()) Text(placeholder,color=muted,fontSize=15.sp)
                    inner()
                } })
            if (query.isNotEmpty()) IconButton({ search("") }) {
                Icon(Icons.Rounded.Close,"Clear search",tint=Color.White)
            }
        } else {
            Text(title,color=Color.White,fontSize=18.sp,fontWeight=FontWeight.SemiBold,lineHeight=22.sp,
                modifier=Modifier.weight(1f).padding(start=6.dp).semantics { heading() })
            if (showSave || title == AUDIO || title == CAPTION) IconButton({ search("") },enabled=enabled) {
                Icon(Icons.Rounded.Search,"Search",Modifier.size(40.dp).studioGlass(tint,pill)
                    .reflection(tint).padding(9.dp),tint=Color.White)
            }
            if (showSave) {
                val sheen=remember(tint) { Brush.linearGradient(listOf(
                    lerp(tint,Color.White,.7f),lerp(tint,Color.White,.35f),lerp(tint,Color.White,.52f))) }
                val surface=if(LocalStudioGlass.current) Modifier.clip(pill).background(sheen).border(1.dp,studioRim,pill) else Modifier.background(tint,pill)
                TextButton(onClick=save,enabled=enabled,modifier=surface,contentPadding=PaddingValues(horizontal=16.dp),
                    colors=ButtonDefaults.textButtonColors(contentColor=Color.Black, disabledContentColor=Color.DarkGray)) {
                    Text(if (enabled) "Save" else "Saving",fontWeight=FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StudioRow(id: String, title: String, value: String?, tint: Color, active: Boolean,
                      modifier: Modifier, hint: String = "", control: @Composable () -> Unit) {
    val panel = if (LocalStudioGlass.current)
        Modifier.padding(vertical=3.dp).studioGlass(tint,RoundedCornerShape(21.dp),.035f)
    else Modifier
    Row(panel.then(modifier).fillMaxWidth().heightIn(min=68.dp).padding(horizontal=10.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically) {
        SettingArt(id,tint,active)
        Column(Modifier.weight(1f).padding(horizontal=13.dp)) {
            Text(title,color=Color.White,fontSize=15.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium)
            if (value != null) Text(value,color=lerp(tint,Color.White,.28f),fontSize=13.sp,lineHeight=18.sp,maxLines=2,
                overflow=TextOverflow.Ellipsis)
            if (hint.isNotEmpty()) Text(hint,color=muted,fontSize=12.sp,lineHeight=16.sp)
        }
        control()
    }
}

@Composable
private fun ChoiceRow(id: String, title: String, current: String, tint: Color, enabled: Boolean, open: () -> Unit) {
    StudioRow(id,title,current,tint,true,Modifier.clickable(enabled=enabled,role=Role.Button,onClick=open)) {
        if (id == "accent") Box(Modifier.size(22.dp).background(tint,pill))
        Icon(Icons.Rounded.ChevronRight,null,tint=muted)
    }
}

@Composable
private fun Picker(id: String, selected: String, query: String, tint: Color, choose: (String) -> Unit) {
    val choices = remember(id) {
        when (id) {
            AUDIO -> audio
            CAPTION -> captions
            else -> StudioCatalog.all.getValue(id).values.mapIndexed { i,label -> i.toString() to label }
        }
    }
    val shown = remember(choices,query) {
        val term = query.trim()
        if (term.isEmpty()) choices else choices.filter { it.second.contains(term,true) }
    }
    val language = id == AUDIO || id == CAPTION
    LazyColumn(Modifier.fillMaxSize().selectableGroup()) {
        if (language && query.isBlank()) item {
            Text("Choose Stream default to remove the pin.",color=muted,fontSize=14.sp,
                modifier=Modifier.padding(horizontal=10.dp, vertical=12.dp))
        }
        if (shown.isEmpty()) item { EmptySearch() }
        items(shown,key={ it.first }) { (key,label) ->
            val checked = selected == key
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (checked) tint.copy(alpha=.13f) else Color.Transparent)
                .selectable(checked,role=Role.RadioButton) { choose(key) }
                .heightIn(min=56.dp).padding(horizontal=16.dp,vertical=9.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if (id == "accent" || id == "palette" || id == "trackInk") {
                    val index = key.toInt()
                    val color = when (id) {
                        "accent" -> Color(accents[index])
                        "palette" -> Effects(mapOf("palette" to index)).back(Color(0xff101015))
                        else -> if (index==1) tint else Effects(mapOf("trackInk" to index)).track()
                    }
                    Box(Modifier.padding(end=15.dp).size(28.dp).background(color,pill)
                        .border(1.dp,Color.White.copy(alpha=.32f),pill))
                }
                Text(label,Modifier.weight(1f),color=if (checked) tint else Color.White,fontSize=16.sp)
                if (checked) Icon(Icons.Rounded.Check,null,tint=tint)
            }
        }
    }
}

@Composable
private fun EmptySearch() {
    Text("No matching settings",color=muted,modifier=Modifier.padding(20.dp))
}

@Composable
private fun OverviewLabel(group: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(group,color=Color.White,fontWeight=FontWeight.Bold,fontSize=18.sp,
            modifier=Modifier.semantics { heading() })
        Text(descriptions[group].orEmpty(),color=muted,fontSize=13.sp,lineHeight=18.sp)
    }
}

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
    // Reset on search clear as well. Keeping the old filtered index hides the first controls.
    LaunchedEffect(term,group) { scroll.scrollToItem(0) }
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
            search != null -> search = null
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
    val config = LocalConfiguration.current
    val split = (config.screenWidthDp >= 590 && config.screenHeightDp <= 460) || config.screenWidthDp >= 840
    val glass = fx.on("glass") && !fx.on("black") && fx.choice("material")!=1
    val motion = fx.on("tabMotion") && !com.euthopiar.ui.theme.LocalReduceMotion.current
    val surface=remember(glass,tint,fx) {
        val base=if (glass) fx.back(Color(0xff09090e)) else Color.Black
        Brush.verticalGradient(if (glass) listOf(lerp(base,tint,.10f),base,Color.Black)
            else listOf(Color.Black,Color.Black))
    }
    CompositionLocalProvider(LocalStudioGlass provides glass,LocalStudioMotion provides motion) {
    Box(Modifier.fillMaxSize().background(surface).safeDrawingPadding().imePadding(),
        contentAlignment=Alignment.TopCenter) {
        Column(Modifier.widthIn(max=if (split) 920.dp else 680.dp).fillMaxSize().padding(horizontal=12.dp)) {
            val pick = picker
            if (pick != null) {
                val title = StudioCatalog.all[pick]?.title ?: pick
                val selected = when (pick) {
                    AUDIO -> audioDraft ?: pins.audio
                    CAPTION -> captionDraft ?: pins.caption
                    else -> draft.getValue(pick).toString()
                }
                Toolbar(title,tint,pickerSearch,true,false,::back,::save) { pickerSearch = it }
                Picker(pick,selected,pickerSearch.orEmpty(),tint) { code ->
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
            Toolbar("Customize My OTT",tint,search,!saving,true,::back,::save) { search=it }
            if (search == null) SectionTabs(group,tint) { name ->
                if (!saving && group != name) {
                    group = name
                }
            }
            if (error) Text("Couldn’t save. Try again.",color=Color(0xffffaa93))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                val card = Modifier.studioGlass(tint,RoundedCornerShape(24.dp),.22f).reflection(tint).padding(15.dp)
                if (split && term.isEmpty()) {
                    Column(Modifier.fillMaxWidth(.33f).padding(end=12.dp,top=9.dp,bottom=9.dp)
                        .verticalScroll(rememberScrollState()).then(card)) {
                        SectionArt(group,fx,Modifier.fillMaxWidth().height(81.dp))
                        OverviewLabel(group,Modifier.padding(top=10.dp))
                    }
                }
                LazyColumn(state=scroll,modifier=Modifier.weight(1f),
                    contentPadding=PaddingValues(top=9.dp,bottom=24.dp)) {
                    if (!split && term.isEmpty()) item("sample") {
                        Row(Modifier.fillMaxWidth().padding(bottom=8.dp).then(card),
                            verticalAlignment=Alignment.CenterVertically) {
                            OverviewLabel(group,Modifier.weight(1f).padding(end=12.dp))
                            SectionArt(group,fx,Modifier.fillMaxWidth(.38f).height(81.dp))
                        }
                    }
                    if (showGrade) item("meevision") {
                        ChoiceRow("MeeVision","Color grading","Profiles and custom LUTs",tint,!saving) { HostHooks.vision.accept(context) }
                    }
                    if (showCaption) item("captions") {
                        val selected = captionDraft ?: pins.caption
                        ChoiceRow(CAPTION,CAPTION,PlaybackLanguageOptions.labelForSubtitle(selected),tint,!saving) { picker=CAPTION }
                    }
                    if (showAudio) item("audio") {
                        val selected = audioDraft ?: pins.audio
                        ChoiceRow(AUDIO,AUDIO,PlaybackLanguageOptions.labelForAudio(selected),tint,!saving) { picker=AUDIO }
                    }
                    if (showServer) item("server") {
                        val saved = pins.server
                        val pinned = saved.isNotEmpty() && !clearServer
                        StudioRow(SERVER,SERVER,if (pinned) PlaybackPins.serverLabel(saved) else null,tint,pinned,
                            Modifier,if (pinned) "" else "Pin a server in the player’s Sources menu.") {
                            if (saved.isNotEmpty()) TextButton(enabled=!saving,onClick={ clearServer=!clearServer }) {
                                Text(if (clearServer) "Undo" else "Clear",color=tint)
                            }
                        }
                    }
                    items(visible,key={ it.id },contentType={ it.initial is Boolean }) { option ->
                        val value = draft.getValue(option.id)
                        if (value is Boolean) {
                            StudioRow(option.id,option.title,null,tint,value,Modifier.toggleable(
                                value=value,enabled=!saving,role=Role.Switch) {
                                    draft = draft + (option.id to it)
                                },option.hint) {
                                Switch(checked=value,onCheckedChange=null,enabled=!saving,
                                    colors=SwitchDefaults.colors(checkedThumbColor=Color.White,checkedTrackColor=tint,
                                        uncheckedThumbColor=Color.White,uncheckedTrackColor=Color(0xff48484d),
                                        uncheckedBorderColor=Color.Transparent))
                            }
                        } else ChoiceRow(option.id,option.title,option.values[value as Int],tint,!saving) {
                            picker=option.id
                        }
                    }
                    if (visible.isEmpty() && !showCaption && !showAudio && !showServer && !showGrade) item("empty") { EmptySearch() }
                    if (term.isEmpty()) item("reset") {
                        TextButton(enabled=!saving,onClick={
                            draft = draft + visible.associate { it.id to it.initial }
                            if (group=="Player") {
                                captionDraft="en"
                                audioDraft="en"
                                clearServer=true
                            }
                        }) { Text("Reset this section",color=tint) }
                    }
                }
            }
        }
    }
}
}
