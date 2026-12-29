package com.euthopiar

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euthopiar.ui.player.PlaybackLanguageOptions

internal val studioSections = StudioCatalog.sections.keys.toList()
internal const val AUDIO = "Pinned audio language"
internal const val CAPTION = "Pinned caption language"
internal const val SERVER = "Pinned server"

private val groupStarts = mapOf(
    "studioTheme" to "Editor", "palette" to "App colors", "material" to "Surfaces",
    "navStyle" to "Navigation", "weather" to "Browsing", "glass" to "Glass and glow",
    "watched" to "Thumbnails", "sound" to "Feedback", "cards" to "Artwork",
    "titles" to "Details", "alwaysCaption" to "Playback controls", "audioFirst" to "Main button row",
    "redTrack" to "Progress", "seekTap" to "Seeking", "motion" to "Sakuga",
    "edges" to "Frame", "spread" to "Diffusion", "strength" to "Light response"
)

// Group only adjacent options from the canonical catalog. A search can cut across sections.
internal fun studioGroups(options: List<Option>): Map<String,List<Option>> {
    val groups = linkedMapOf<String,MutableList<Option>>()
    var group = "Options"
    for (option in options) {
        group = groupStarts[option.id] ?: group
        groups.getOrPut(group) { mutableListOf() }.add(option)
    }
    return groups
}

@Composable
internal fun StudioHeader(
    title: String, query: String?, enabled: Boolean, showSave: Boolean,
    back: () -> Unit, save: () -> Unit, search: (String) -> Unit
) {
    val colors = LocalStudioTheme.current
    val large = LocalDensity.current.fontScale > 1.4f
    val canSearch = showSave || title == AUDIO || title == CAPTION
    Row(Modifier.fillMaxWidth().padding(vertical=9.dp).studioPane(studioPill)
        .padding(6.dp),verticalAlignment=Alignment.CenterVertically) {
        val cancel = showSave && query == null
        Box(Modifier.size(48.dp).clip(studioPill)
            .clickable(enabled=enabled,role=Role.Button,onClick=back),contentAlignment=Alignment.Center) {
            Icon(if(cancel) Icons.Rounded.Close else Icons.Rounded.ArrowBack,
                if(cancel) "Cancel" else "Back",Modifier.size(22.dp),tint=colors.ink)
        }
        if (query != null) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            val placeholder = if (showSave) "Find a customization" else "Find a language"
            BasicTextField(value=query,onValueChange={ search(it.take(60)) },singleLine=true,
                modifier=Modifier.weight(1f).focusRequester(focus).heightIn(min=48.dp)
                    .semantics { contentDescription=placeholder },
                cursorBrush=SolidColor(colors.ink),
                textStyle=LocalTextStyle.current.copy(color=colors.ink,fontSize=16.sp),
                decorationBox={ inner -> Box(contentAlignment=Alignment.CenterStart) {
                    if (query.isEmpty()) Text(if (large) "Search" else placeholder,
                        color=colors.muted,fontSize=15.sp,lineHeight=20.sp)
                    inner()
                } })
            if (query.isNotEmpty()) Box(Modifier.size(48.dp).clip(studioPill)
                .clickable(role=Role.Button) { search("") },contentAlignment=Alignment.Center) {
                Icon(Icons.Rounded.Close,"Clear search",Modifier.size(20.dp),tint=colors.ink)
            }
        } else {
            Text(title,color=colors.ink,fontSize=if (showSave) 22.sp else 18.sp,
                lineHeight=if (showSave) 28.sp else 23.sp,letterSpacing=(-.6).sp,
                fontWeight=FontWeight.Bold,
                modifier=Modifier.weight(1f).padding(horizontal=2.dp).semantics {
                    heading()
                    if (showSave) contentDescription = "Customize My OTT"
                })
            if (canSearch) Box(Modifier.size(48.dp).clip(studioPill)
                .clickable(enabled=enabled,role=Role.Button) { search("") },contentAlignment=Alignment.Center) {
                Icon(Icons.Rounded.Search,"Search",Modifier.size(22.dp),tint=colors.ink)
            }
            if (showSave) {
                Box(Modifier.studioPane(studioPill).reflection(colors.ink)
                    .clickable(enabled=enabled,role=Role.Button,onClick=save)
                    .sizeIn(minWidth=48.dp,minHeight=48.dp),
                    contentAlignment=Alignment.Center) {
                    if (large) Icon(Icons.Rounded.Check,if (enabled) "Save" else "Saving",tint=colors.ink)
                    else Text(if (enabled) "Save" else "Saving",Modifier.padding(horizontal=14.dp,vertical=6.dp),
                        color=colors.ink,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                }
            }
        }
    }
}

@Composable
internal fun StudioGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalStudioTheme.current
    Column(Modifier.fillMaxWidth().padding(top=15.dp,bottom=4.dp)) {
        Text(title,Modifier.padding(start=6.dp,end=6.dp,bottom=9.dp).semantics { heading() },
            color=colors.ink,fontWeight=FontWeight.Bold,fontSize=19.sp,lineHeight=25.sp,letterSpacing=(-.35).sp)
        Column(Modifier.fillMaxWidth().studioPane().padding(vertical=5.dp),content=content)
    }
}

@Composable
internal fun StudioRow(id: String, title: String, value: String?, active: Boolean,
    modifier: Modifier, hint: String = "", control: @Composable () -> Unit) {
    val colors = LocalStudioTheme.current
    Row(modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=14.dp,vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if (LocalDensity.current.fontScale <= 1.35f) {
            SettingArt(id,if (active) colors.ink else colors.muted,active)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f).padding(end=10.dp)) {
            Text(title,color=colors.ink,fontSize=15.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium)
            if (value != null) Text(value,color=colors.muted,fontSize=13.sp,lineHeight=18.sp)
            if (hint.isNotEmpty()) Text(hint,Modifier.padding(top=3.dp),color=colors.muted,
                fontSize=13.sp,lineHeight=18.sp)
        }
        control()
    }
}

@Composable
internal fun ChoiceRow(id: String, title: String, current: String, fx: Effects,
                      enabled: Boolean, open: () -> Unit) {
    val colors = LocalStudioTheme.current
    StudioRow(id,title,current,true,Modifier.clickable(enabled=enabled,role=Role.Button,onClick=open)) {
        val swatch = when (id) {
            "accent" -> fx.tint()
            "trackInk" -> fx.track()
            "palette" -> fx.back(Color(0xff101015))
            else -> null
        }
        if (swatch != null) Box(Modifier.size(21.dp).background(swatch,studioPill)
            .border(1.dp,colors.ink.copy(.28f),studioPill))
        Icon(Icons.Rounded.ChevronRight,null,tint=colors.muted)
    }
}

private val inlineChoices = setOf("studioTheme","material","density","drift","buttonSize","buttonShape",
    "weight","thumb","tempo","spread","precision","strength","colour","smooth","falloff","touch")

@Composable
internal fun StudioOption(option: Option, value: Any, fx: Effects, enabled: Boolean,
    open: () -> Unit, update: (Any) -> Unit) {
    val colors = LocalStudioTheme.current
    when {
        value is Boolean -> {
            StudioRow(option.id,option.title,null,value,Modifier.toggleable(
                value=value,enabled=enabled,role=Role.Switch) { update(it) },option.hint) {
                StudioSwitch(value)
            }
        }
        option.id in inlineChoices -> {
            Column(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=11.dp)) {
                Text(option.title,Modifier.padding(start=3.dp,bottom=8.dp),color=colors.ink,
                    fontSize=14.sp,lineHeight=19.sp)
                StudioSegments(option.values,value as Int,enabled) { update(it) }
            }
        }
        else -> ChoiceRow(option.id,option.title,option.values[value as Int],fx,enabled,open)
    }
}

@Composable
internal fun StudioAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors=LocalStudioTheme.current
    Box(Modifier.studioPane(studioPill).reflection(colors.ink)
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick)
        .sizeIn(minWidth=48.dp,minHeight=48.dp).padding(horizontal=14.dp,vertical=6.dp),
        contentAlignment=Alignment.Center) {
        Text(label,fontWeight=FontWeight.SemiBold,color=colors.ink,fontSize=14.sp,textAlign=TextAlign.Center)
    }
}

@Composable
internal fun StudioPicker(id: String, selected: String, query: String, tint: Color, choose: (String) -> Unit) {
    val colors = LocalStudioTheme.current
    val choices = remember(id) {
        when (id) {
            AUDIO -> PlaybackLanguageOptions.audioLanguages
            CAPTION -> PlaybackLanguageOptions.subtitleLanguages
            else -> StudioCatalog.all.getValue(id).values.mapIndexed { i,label -> i.toString() to label }
        }
    }
    val shown = remember(choices,query) {
        val term = query.trim()
        if (term.isEmpty()) choices else choices.filter { it.second.contains(term,true) }
    }
    val language = id == AUDIO || id == CAPTION
    LazyColumn(Modifier.fillMaxSize().selectableGroup(),
        contentPadding=PaddingValues(top=4.dp,bottom=24.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp)) {
        if (language && query.isBlank()) item {
            Text("Choose Stream default to remove the pin.",color=colors.muted,fontSize=14.sp,lineHeight=20.sp,
                modifier=Modifier.padding(horizontal=10.dp,vertical=6.dp))
        }
        if (shown.isEmpty()) item { EmptySearch("No matching languages") }
        items(shown,key={ it.first }) { (key,label) ->
            val checked = selected == key
            val surface = if (checked) Modifier.clip(studioCard).background(colors.accent)
                else Modifier.studioPane()
            val ink = if (checked) colors.accentInk else colors.ink
            Row(Modifier.fillMaxWidth().then(surface).reflection(ink)
                .selectable(checked,role=Role.RadioButton) { choose(key) }
                .heightIn(min=52.dp).padding(horizontal=16.dp,vertical=10.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if (id == "accent" || id == "palette" || id == "trackInk") {
                    val index = key.toInt()
                    val color = when (id) {
                        "accent" -> Color(accents[index])
                        "palette" -> Effects(mapOf("palette" to index)).back(Color(0xff101015))
                        else -> if (index==1) tint else Effects(mapOf("trackInk" to index)).track()
                    }
                    Box(Modifier.padding(end=15.dp).size(28.dp).background(color,studioPill)
                        .border(1.dp,ink.copy(alpha=.32f),studioPill))
                }
                Text(label,Modifier.weight(1f),color=ink,fontSize=16.sp,lineHeight=22.sp)
                if (checked) Icon(Icons.Rounded.Check,null,tint=ink)
            }
        }
    }
}

@Composable
internal fun EmptySearch(message: String = "No matching settings") {
    Text(message,color=LocalStudioTheme.current.muted,modifier=Modifier.padding(20.dp))
}
