package com.euthopiar

import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
    val custom = remember(fx,scheme) {
        val bg = fx.back(scheme.background)
        val tinted = fx.choice("palette") != 0
        scheme.copy(background = bg, tertiary = fx.tint(),
            surface = if (tinted || fx.on("black")) bg else scheme.surface,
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

private val muted = Color(0xffb1b3c1)
private val rowFill = Color(0xff191a22)
private val pill = RoundedCornerShape(50)

@Composable
private fun Chip(title: String, selected: Boolean, tint: Color, action: () -> Unit) {
    Box(Modifier.heightIn(min=48.dp).clip(pill).clickable(role=Role.Button,onClick=action)
        .padding(vertical=6.dp).background(if (selected) tint else Color(0xff24262f),pill)
        .padding(horizontal=15.dp,vertical=9.dp),contentAlignment=Alignment.Center) {
        Text(title,color=if (selected) Color(0xff0a0911) else Color.White,
            fontSize=13.sp,fontWeight=if(selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun ChoiceRow(title: String, values: List<String>, selected: Int, tint: Color, set: (Int)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rowFill)) {
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).clickable(role=Role.Button) { expanded = !expanded }
            .padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,color=Color.White,modifier=Modifier.weight(1.3f),fontSize=15.sp)
            Text(values.getOrNull(selected).orEmpty(),color=tint,modifier=Modifier.weight(1f),
                textAlign=androidx.compose.ui.text.style.TextAlign.End,fontSize=14.sp)
            Text(if (expanded) "  −" else "  +",color=muted,fontSize=18.sp)
        }
        if (expanded) values.forEachIndexed { i, label ->
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(role=Role.RadioButton) { set(i); expanded=false }
                .padding(horizontal=18.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(if (selected == i) "●" else "○",color=if(selected==i)tint else muted)
                Text(label,modifier=Modifier.padding(start=14.dp),fontSize=14.sp,color=Color.White)
            }
        }
    }
}

@Composable
internal fun StudioPanel(start: String, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences(HostHooks.OPTIONS, Context.MODE_PRIVATE) }
    val initial = remember { StudioCatalog.normalize(store.all) }
    var draft by rememberSaveable { mutableStateOf(initial) }
    val repo = remember { PreferencesRepository.getInstance(context.applicationContext) }
    val language by repo.preferredSubtitleLanguage.collectAsState(initial="en")
    var selectedLanguage by rememberSaveable { mutableStateOf<String?>(null) }
    val fx = remember(draft) { Effects(draft) }
    val tint = fx.tint()
    var term by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf(start) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    val visible = remember(group,term) {
        if (term.isBlank()) StudioCatalog.sections.getValue(group)
        else StudioCatalog.all.values.filter { opt -> opt.title.contains(term.trim(),true) ||
            opt.values.any { it.contains(term.trim(),true) } }
    }
    val captions = if (term.isBlank()) group=="Player" else
        "english captions default subtitle language".contains(term.trim(),true)
    LaunchedEffect(group,term) { scroll.scrollToItem(0) }
    androidx.activity.compose.BackHandler { if (!saving) close() }
    val save = {
        if (!saving) {
            saving = true
            val changes = Bundle()
            for ((key,value) in draft) if (initial[key] != value) {
                if (value is Boolean) changes.putBoolean(key,value)
                if (value is Int) changes.putInt(key,value)
            }
            scope.launch {
                val ok = try {
                    withContext(Dispatchers.IO) {
                        val written = changes.isEmpty || HostHooks.save.apply(context.applicationContext,changes)
                        if (written) {
                            val edit = store.edit()
                            for (key in changes.keySet()) when (val v = changes.get(key)) {
                                is Boolean -> edit.putBoolean(key,v)
                                is Int -> edit.putInt(key,v)
                            }
                            edit.apply()
                            selectedLanguage?.let { repo.setPreferredSubtitleLanguage(it) }
                        }
                        written
                    }
                } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                  catch (_: Exception) { false }
                saving = false
                if (ok) close() else error = true
            }
        }
        Unit
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xff08090e)).safeDrawingPadding().imePadding(),
        contentAlignment=Alignment.TopCenter) {
        val compact = maxHeight < 490.dp
        Column(Modifier.widthIn(max=680.dp).fillMaxWidth().fillMaxHeight().padding(horizontal=16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(enabled=!saving,onClick=close) { Text("Cancel",color=muted) }
                Text("Customize My OTT",modifier=Modifier.weight(1f),fontSize=if(compact)15.sp else 17.sp,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center,fontWeight=FontWeight.Bold,color=Color.White)
                TextButton(enabled=!saving,onClick=save) { Text(if(saving)"Saving" else "Save",color=tint,fontWeight=FontWeight.Bold) }
            }
            if (!compact || term.isNotEmpty()) {
                BasicTextField(value=term,onValueChange={ term=it.take(60) },singleLine=true,
                    modifier=Modifier.fillMaxWidth().clip(pill).background(rowFill).padding(horizontal=18.dp,vertical=13.dp)
                        .semantics { contentDescription="Find a customization" },
                    cursorBrush=SolidColor(tint),textStyle=TextStyle(color=Color.White,fontSize=15.sp),
                    decorationBox={ inner -> Box { if (term.isEmpty()) Text("Find a customization",color=muted,fontSize=15.sp); inner() } })
                Spacer(Modifier.height(6.dp))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                StudioCatalog.sections.keys.forEach { name ->
                    Chip(name,group==name && term.isBlank(),tint) { term=""; group=name }
                }
            }
            if (error) Text("Couldn’t save. Try again.",color=Color(0xffffaa93))
            LazyColumn(state=scroll,modifier=Modifier.fillMaxWidth().weight(1f),
                contentPadding=PaddingValues(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                if (term.isBlank()) item("sample") {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(
                        Brush.horizontalGradient(listOf(fx.back(Color(0xff161822)),androidx.compose.ui.graphics.lerp(rowFill,tint,.15f))))
                        .padding(horizontal=16.dp,vertical=13.dp)) {
                        Text(group,color=Color.White,fontWeight=FontWeight.Bold,fontSize=19.sp)
                        val description = when (group) {
                            "Player" -> "Choose your main buttons. The arrow reveals everything else."
                            "Timeline" -> "Drag with a trail, a glow or both. Reduced motion takes priority."
                            "Effects" -> "Snow, petals and stars stay off the video."
                            "Lighting" -> "Use Fit in landscape. Each side follows the nearest edge."
                            "Posters" -> "Choose what appears on catalog posters."
                            else -> "These settings apply to My OTT only."
                        }
                        Text(description,color=Color(0xffd4d5dd),fontSize=13.sp,lineHeight=18.sp)
                    }
                }
                if (captions) item("captions") {
                    val options = PlaybackLanguageOptions.subtitleLanguages
                    ChoiceRow("Default subtitle language",options.map { it.second },
                        options.indexOfFirst { it.first == (selectedLanguage ?: language) }.coerceAtLeast(0),tint) {
                        selectedLanguage = options[it].first
                    }
                }
                items(visible,key={ it.id },contentType={ it.initial is Boolean }) { option ->
                    val value = draft.getValue(option.id)
                    fun update(next: Any) { if (!saving) draft = draft + (option.id to option.checked(next)) }
                    if (value is Boolean) {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rowFill)
                            .heightIn(min=56.dp).toggleable(value=value,enabled=!saving,role=Role.Switch) { update(it) }
                            .padding(horizontal=16.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                            if (!compact) {
                                Tile(option.id, if (value) tint else muted, value)
                                Spacer(Modifier.width(12.dp))
                            }
                            Text(option.title,Modifier.weight(1f).padding(end=12.dp),color=Color.White,fontSize=15.sp)
                            Switch(checked=value,onCheckedChange=null,
                                colors=SwitchDefaults.colors(checkedThumbColor=Color.White,checkedTrackColor=tint,
                                    uncheckedThumbColor=Color.White,uncheckedTrackColor=Color(0xff515260)))
                        }
                    } else ChoiceRow(option.title,option.values,value as Int,tint) { update(it) }
                }
                if (visible.isEmpty() && !captions) item("empty") {
                    Text("No matching settings",color=muted,modifier=Modifier.padding(20.dp))
                }
                if (term.isBlank()) item("reset") {
                    TextButton(onClick={
                        draft = draft + visible.associate { it.id to it.initial }
                        if(group=="Player") selectedLanguage="en"
                    }) { Text("Reset this section",color=tint) }
                }
            }
        }
    }
}

// Small, static previews keep a long settings list cheap to scroll.
@Composable
private fun Tile(id: String, tint: Color, enabled: Boolean) {
    Canvas(Modifier.size(49.dp,36.dp).background(Color(0xff08090e),RoundedCornerShape(11.dp))) {
        val w=size.width
        val h=size.height
        val mid=center
        val unit=w*.045f
        val ink=if(enabled) tint else tint.copy(alpha=.5f)
        when (id) {
            "edges","left","right","corners","gradient","sparkle","brightness","cuts" -> {
                drawRoundRect(Brush.horizontalGradient(listOf(ink.copy(alpha=.12f),ink,Color(0xff4488aa),
                    ink,ink.copy(alpha=.12f))),Offset(0f,h*.2f),Size(w,h*.6f),CornerRadius(unit))
                drawRect(Color(0xff1c2333),Offset(w*.22f,h*.2f),Size(w*.56f,h*.6f))
                drawCircle(Color.White,w*.061f,mid)
            }
            "sound","haptic","transport","motion","tabMotion","refresh","adaptive" -> {
                for (i in 0..4) {
                    val x=w*(.22f+i*.14f)
                    val d=h*(.12f+.084f*(2-kotlin.math.abs(2-i)))
                    drawLine(ink,Offset(x,mid.y-d),Offset(x,mid.y+d),unit*1.4f,StrokeCap.Round)
                }
            }
            "typing","search","glass","blur","black","fixed","fixedTop","labels","outlines" -> {
                drawRoundRect(ink.copy(alpha=.33f),Offset(w*.11f,h*.19f),Size(w*.78f,h*.62f),CornerRadius(unit*3))
                drawCircle(ink,unit*3,Offset(w*.35f,mid.y))
                drawCircle(Color.White,unit*2,Offset(w*.68f,mid.y))
            }
            else -> {
                val end=Offset(.64f*w,mid.y)
                drawLine(Color.DarkGray,Offset(.15f*w,mid.y),Offset(.85f*w,mid.y),unit,StrokeCap.Round)
                drawLine(ink,Offset(.15f*w,mid.y),end,unit,StrokeCap.Round)
                drawCircle(Brush.radialGradient(listOf(ink,Color.Transparent),end,unit*5),unit*5,end)
                drawCircle(Color.White,unit*1.4f,end)
            }
        }
    }
}
