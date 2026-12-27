package com.euthopiar

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.AtomicFile
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.euthopiar.data.preferences.PreferencesRepository
import com.euthopiar.ui.player.subtitles.*
import com.euthopiar.ui.theme.SubtitleColors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.io.*

/** The first read takes a snapshot. Subsequent edits never write Euthopiar's player store. */
object HableCaptions {
    internal data class Caption(val enabled: Boolean, val config: CaptionStyleConfig)
    private fun file(c: Context) = AtomicFile(File(c.noBackupFilesDir, "hable-cues-1"))
    private val writer = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = kotlinx.coroutines.sync.Mutex()
    private fun store(c: Context, v: Caption) {
        val file = file(c)
        val stream = file.startWrite()
        try {
            with(DataOutputStream(stream)) {
                writeInt(1)
                writeBoolean(v.enabled)
                with(v.config) {
                    writeInt(safeFontSizeSp); writeUTF(color); writeUTF(fontStyle.id); writeBoolean(isBold)
                    writeUTF(edgeStyle.id); writeUTF(backgroundStyle.id); writeInt(safeBackgroundOpacityPercent)
                    writeUTF(animationStyle.id); writeUTF(verticalPosition.id); writeUTF(horizontalAlign.id)
                    writeInt(safeVerticalOffsetPercent)
                }
                flush()
            }
            file.finishWrite(stream)
        } catch (e: Exception) { file.failWrite(stream); throw e }
    }
    private suspend fun read(c: Context): Caption = withContext(Dispatchers.IO) {
        lock.lock()
        try {
            try {
                DataInputStream(file(c).openRead()).use {
                    require(it.readInt() == 1)
                    Caption(it.readBoolean(), CaptionStyleConfig(
                        fontSizeSp = it.readInt().coerceIn(12,34), color = it.readUTF(),
                        fontStyle = CaptionFontStyle.fromId(it.readUTF()), isBold = it.readBoolean(),
                        edgeStyle = CaptionEdgeStyle.fromId(it.readUTF()), backgroundStyle = CaptionBackgroundStyle.fromId(it.readUTF()),
                        backgroundOpacityPercent = it.readInt().coerceIn(0,100), animationStyle = CaptionAnimationStyle.fromId(it.readUTF()),
                        verticalPosition = CaptionVerticalPosition.fromId(it.readUTF()), horizontalAlign = CaptionHorizontalAlign.fromId(it.readUTF()),
                        verticalOffsetPercent = it.readInt().coerceIn(0,40)))
                }
            } catch (e: FileNotFoundException) {
                val initial = Caption(true, PreferencesRepository.getInstance(c).captionStyleConfig.first())
                store(c, initial)
                initial
            }
        } finally { lock.unlock() }
    }
    @JvmStatic fun attach(host: Activity, root: FrameLayout, transcript: TextView, orb: View, motion: Boolean) {
        val owner = host as? ComponentActivity ?: return
        val content = ComposeView(host)
        content.setViewTreeLifecycleOwner(owner)
        content.setViewTreeSavedStateRegistryOwner(owner)
        var text by mutableStateOf(transcript.text.toString())
        transcript.doAfterTextChanged { text = it.toString().take(160) }
        val pad = (14 * host.resources.displayMetrics.density).toInt()
        root.addView(content, FrameLayout.LayoutParams(-1,-2).apply {
            leftMargin = pad; rightMargin = pad
        })
        var style: CaptionStyleConfig? = null
        fun place() {
            val config = style ?: return
            val max = (root.height - content.height - pad).coerceAtLeast(pad)
            val delta = config.safeVerticalOffsetPercent * root.height / 100
            val y = when(config.verticalPosition) {
                CaptionVerticalPosition.TOP -> delta
                CaptionVerticalPosition.LOWER_THIRD -> root.height * 2/3 - delta
                else -> max - delta
            }
            val top = orb.y.toInt()
            val safe = if (y + content.height > top - pad && y < top + orb.height + pad)
                top - pad - content.height else y
            content.translationY = safe.coerceIn(pad,max).toFloat()
        }
        val layout = View.OnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> place() }
        content.addOnLayoutChangeListener(layout)
        orb.addOnLayoutChangeListener(layout)
        root.addOnLayoutChangeListener(layout)
        content.setContent {
            var config by remember { mutableStateOf<CaptionStyleConfig?>(null) }
            LaunchedEffect(Unit) {
                val value = runCatching { read(host.applicationContext) }.getOrNull()
                if(value?.enabled == true) {
                    style = value.config
                    config = value.config
                    content.post { place() }
                }
            }
            val cue = config
            if(cue != null && text.isNotBlank()) {
                val align = when(cue.horizontalAlign) {
                    CaptionHorizontalAlign.START -> Alignment.CenterStart
                    CaptionHorizontalAlign.END -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
                Box(Modifier.fillMaxWidth(),contentAlignment=align) {
                    AnimatedCaptionCue(text, if(motion && android.animation.ValueAnimator.areAnimatorsEnabled()) cue
                        else cue.copy(animationStyle=CaptionAnimationStyle.NONE), maxLines=2)
                }
            }
        }
    }

    @Composable private fun options(title: String, names: List<String>, selected: Int, select: (Int)->Unit) {
        Text(title, color=Color(0xffb5c2db), modifier=Modifier.padding(top=12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { index, name ->
                FilterChip(index == selected, { select(index) }, { Text(name) },shape=RoundedCornerShape(22.dp))
            }
        }
    }

    @Composable internal fun Editor(owner: Activity) {
        var model by remember { mutableStateOf<Caption?>(null) }
        var failed by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        val app = owner.applicationContext
        LaunchedEffect(Unit) {
            runCatching { read(app) }.onSuccess { model=it }.onFailure { failed=true }
        }
        MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xffbee2ff), secondaryContainer=Color(0xff384667))) {
            Column(Modifier.fillMaxSize().background(Color(0xff0b0e19)).systemBarsPadding().padding(horizontal=18.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text("Hable captions",style=MaterialTheme.typography.titleLarge, modifier=Modifier.weight(1f),color=Color.White)
                    TextButton(enabled=model!=null && !saving, onClick={
                        val save=model ?: return@TextButton
                        saving=true
                        writer.launch {
                            lock.lock()
                            val done=try { runCatching { store(app, save) }.isSuccess } finally { lock.unlock() }
                            withContext(Dispatchers.Main) {
                                if(!owner.isDestroyed) { if(done) owner.finish() else { failed=true;saving=false } }
                            }
                        }
                    }) { Text("Save") }
                }
                if(failed) Text("Couldn’t access caption preferences",color=Color(0xffff9b93))
                val v=model ?: return@Column
                val p=v.config
                fun change(next: CaptionStyleConfig){model=v.copy(config=next)}
                Box(Modifier.fillMaxWidth().height(116.dp).background(Color(0xff343650),RoundedCornerShape(28.dp)),
                    contentAlignment=Alignment.Center) {
                    if(v.enabled) AnimatedCaptionCue("Play the next track",p,maxLines=2,replayKey=p.hashCode())
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=28.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Show my words",color=Color.White,modifier=Modifier.weight(1f))
                        Switch(v.enabled,{model=v.copy(enabled=it)})
                    }
                    Text("Applies only to Hable. Movie subtitles keep their own style.",color=Color(0xffaebcd9))
                    if(v.enabled) {
                        options("Presets",SubtitlePreset.entries.map{it.label},SubtitlePreset.matchingPreset(p)?.ordinal ?: -1) {
                            change(SubtitlePreset.entries[it].toConfigPreservingPlacement(p))
                        }
                        options("Typeface",CaptionFontStyle.entries.map{it.label},p.fontStyle.ordinal){change(p.copy(fontStyle=CaptionFontStyle.entries[it]))}
                        options("Weight",listOf("Regular","Bold"),if(p.isBold)1 else 0){change(p.copy(isBold=it==1))}
                        val colors=SubtitleColors.allPresets.map{it.first}
                        options("Color",colors.map{SubtitleColors.displayLabel(it)},colors.indexOf(p.color)){change(p.copy(color=colors[it]))}
                        Text("Size   "+p.safeFontSizeSp+" sp",color=Color.White)
                        Slider(p.safeFontSizeSp.toFloat(),{change(p.copy(fontSizeSp=it.toInt()))},valueRange=12f..34f,steps=21)
                        options("Edge",CaptionEdgeStyle.entries.map{it.label},p.edgeStyle.ordinal){change(p.copy(edgeStyle=CaptionEdgeStyle.entries[it]))}
                        options("Background",CaptionBackgroundStyle.entries.map{it.label},p.backgroundStyle.ordinal){change(p.copy(backgroundStyle=CaptionBackgroundStyle.entries[it]))}
                        if(p.backgroundEnabled) {
                            Text("Opacity   "+p.safeBackgroundOpacityPercent+"%",color=Color.White)
                            Slider(p.safeBackgroundOpacityPercent.toFloat(),{change(p.copy(backgroundOpacityPercent=it.toInt()))},valueRange=0f..100f)
                        }
                        options("Motion",CaptionAnimationStyle.entries.map{it.label},p.animationStyle.ordinal){change(p.copy(animationStyle=CaptionAnimationStyle.entries[it]))}
                        options("Placement",CaptionVerticalPosition.entries.map{it.label},p.verticalPosition.ordinal){change(p.copy(verticalPosition=CaptionVerticalPosition.entries[it]))}
                        options("Alignment",CaptionHorizontalAlign.entries.map{it.label},p.horizontalAlign.ordinal){change(p.copy(horizontalAlign=CaptionHorizontalAlign.entries[it]))}
                        Text("Inset   "+p.safeVerticalOffsetPercent+"%",color=Color.White)
                        Slider(p.safeVerticalOffsetPercent.toFloat(),{change(p.copy(verticalOffsetPercent=it.toInt()))},valueRange=0f..40f)
                    }
                }
            }
        }
    }
}

class HableCueSettings : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { HableCaptions.Editor(this) }
    }
}
