package com.euthopiar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The embedded process cannot depend on the mobile UI module. These colors,
 * radii, switch dimensions and type weights mirror GlassTheme and HableViews.
 * Only the studio's own draft chooses them, never the assistant's preferences. */
@Immutable
internal class StudioTheme(val mode: Int, val glass: Boolean, val motion: Boolean) {
    val amoled = mode == 0
    val sky = mode == 2
    val ink = when { amoled -> Color.White; sky -> Color(0xff111322); else -> Color(0xffeef1ff) }
    val muted = when { amoled -> Color(0xffa1a1aa); sky -> Color(0xff4a5268); else -> Color(0xffaeb5df) }
    val accent = if (amoled) Color.White else Color(0xffeef27e)
    val accentInk = if (amoled) Color.Black else Color(0xff12132b)
    val inactive = when { amoled -> Color(0xff353537); sky -> Color(0xff767e96); else -> Color(0xff494d71) }
    val rim = Brush.verticalGradient(when {
        amoled -> listOf(Color(0x2effffff), Color(0x0affffff))
        sky -> listOf(Color(0xa6ffffff), Color(0x26ffffff))
        else -> listOf(Color(0x3dffffff), Color(0x0fffffff))
    })
    val base = when { amoled -> Color(0xff0a0a0a); sky -> Color(0xffe9edf4); else -> Color(0xff1c1d3e) }
    val pane = Brush.verticalGradient(when {
        amoled -> listOf(Color(0xff121212), Color(0xff070707))
        sky -> listOf(Color(0xfff5f7fb), Color(0xffe9edf4))
        else -> listOf(Color(0xff28294e), Color(0xff181936))
    })
    val canvas = Brush.verticalGradient(if (sky)
        listOf(Color(0xff9ab4dc),Color(0xffb3c5e8),Color(0xffa8bee3))
    else listOf(Color(0xff0a0b1e),Color(0xff14123a),Color(0xff0b1030)))
}

internal val LocalStudioTheme = staticCompositionLocalOf { StudioTheme(0, true, true) }
internal val studioPill = RoundedCornerShape(50)
internal val studioCard = RoundedCornerShape(24.dp)
private val lensEase = CubicBezierEasing(.22f,1.06f,.36f,1f)

@Composable
internal fun StudioStyle(fx: Effects, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val glass = fx.on("glass") && fx.choice("material") != 1
    val motion = fx.on("tabMotion") && !com.euthopiar.ui.theme.LocalReduceMotion.current &&
        android.animation.ValueAnimator.areAnimatorsEnabled()
    val mode = fx.choice("studioTheme")
    val colors = remember(mode,glass,motion) { StudioTheme(mode,glass,motion) }
    val font = remember(context,fx.on("studioSystemFont")) {
        if (fx.on("studioSystemFont") || HostHooks.studioFont == 0) FontFamily.Default
        else try { FontFamily(context.resources.getFont(HostHooks.studioFont)) }
        catch (_: android.content.res.Resources.NotFoundException) { FontFamily.Default }
    }
    CompositionLocalProvider(LocalStudioTheme provides colors,
        LocalTextStyle provides LocalTextStyle.current.copy(fontFamily=font,fontWeight=FontWeight.Medium),
        androidx.compose.material3.LocalContentColor provides colors.ink, content=content)
}

// The stationary settings surfaces share the host's gradient and rim fallback.
// Only the wallpaper needs a bloom. No list row samples a full-size backdrop.
internal fun Modifier.studioWallpaper(theme: StudioTheme): Modifier {
    if (theme.amoled) return background(Color.Black)
    if (!theme.glass) return background(theme.canvas)
    return drawWithCache {
        val radius = size.minDimension.coerceAtLeast(1f)*.88f
        fun bloom(x: Float, y: Float, color: Color) = Brush.radialGradient(
            listOf(color,color.copy(alpha=0f)),Offset(size.width*x,size.height*y),radius)
        val left = bloom(.08f,.1f,if(theme.sky) Color(0x99a3fcfa) else Color(0x62274cb0))
        val right = bloom(.91f,.34f,if(theme.sky) Color(0x8ae6c4f7) else Color(0x533c29aa))
        onDrawBehind {
            drawRect(theme.canvas)
            drawRect(left)
            drawRect(right)
        }
    }
}

@Composable
internal fun Modifier.studioPane(shape: androidx.compose.ui.graphics.Shape=studioCard): Modifier {
    val colors = LocalStudioTheme.current
    return clip(shape).then(if (colors.glass) Modifier.background(colors.pane)
        else Modifier.background(colors.base)).border(1.dp,colors.rim,shape)
}

/** Reflow complete equal-width segments instead of cutting part of a tab off at
 * the viewport edge. Read the moving lens only from draw, including its ink. */
@Composable
internal fun StudioSegments(
    labels: List<String>, selected: Int, enabled: Boolean, tabs: Boolean = false,
    onSelect: (Int) -> Unit
) {
    val colors = LocalStudioTheme.current
    val lens = remember { Animatable(Rect.Zero,Rect.VectorConverter) }
    val boundsByCell = remember(labels) { mutableStateMapOf<Int,Rect>() }
    val target = boundsByCell[selected] ?: Rect.Zero
    LaunchedEffect(target,colors.motion) {
        if (target.isEmpty) return@LaunchedEffect
        val previous = lens.value
        if (!colors.motion || previous.isEmpty || kotlin.math.abs(previous.width-target.width) > 1f ||
            kotlin.math.abs(previous.height-target.height) > 1f) lens.snapTo(target)
        else lens.animateTo(target, tween(285,easing=lensEase))
    }
    val labelStyle = LocalTextStyle.current.copy(fontSize=13.sp,lineHeight=18.sp,
        letterSpacing=(-.1).sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,
        color=Color.Unspecified)
    Layout(modifier=Modifier.fillMaxWidth().studioPane(RoundedCornerShape(26.dp))
        .reflection(colors.ink).selectableGroup().drawWithCache {
            val cap = 23.dp.toPx()
            val maxStretch = 6.dp.toPx()
            onDrawBehind {
                val rect = if (lens.value.isEmpty) boundsByCell[selected] ?: Rect.Zero else lens.value
                if (!rect.isEmpty) {
                    // Short horizontal stretch during travel. Flinging the selector cannot
                    // move the surface outside its bounds or alter any hit targets.
                    val stretch = minOf(maxStretch, kotlin.math.abs(lens.velocity.left)*.009f,
                        minOf(rect.left,size.width-rect.right).coerceAtLeast(0f))
                    drawRoundRect(colors.accent,Offset(rect.left-stretch,rect.top),
                        androidx.compose.ui.geometry.Size(rect.width+2*stretch,rect.height),
                        CornerRadius(minOf(cap,rect.height/2f)))
                }
            }
        },content={
            labels.forEachIndexed { i, label ->
                val active = selected == i
                val center = remember { mutableStateOf(Offset.Zero) }
                Box(Modifier.onPlaced {
                    val bounds = Rect(it.positionInParent(),it.size.let { s ->
                        androidx.compose.ui.geometry.Size(s.width.toFloat(),s.height.toFloat()) })
                    center.value = bounds.center
                    boundsByCell[i] = bounds
                }.clip(studioPill)
                    .selectable(active, enabled, if(tabs) Role.Tab else Role.RadioButton) {
                        if (!active) onSelect(i)
                    }.padding(horizontal=5.dp,vertical=6.dp),contentAlignment=Alignment.Center) {
                    BasicText(label,style=labelStyle,color={
                        val lit = if (lens.value.isEmpty) active else lens.value.contains(center.value)
                        if (lit) colors.accentInk else colors.ink
                    })
                }
            }
        }) { children, constraints ->
        val width = constraints.maxWidth
        val gap = 3.dp.roundToPx()
        val widest = children.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val count = children.size
        // Three equal pairs fit large type without a lone control on a third row.
        val columns = (count downTo 1).firstOrNull {
            count%it==0 && it * (widest+gap)+gap <= width
        } ?: if (tabs) 2 else 1
        val slot = ((width-gap)/columns-gap).coerceAtLeast(1)
        val height = maxOf(48.dp.roundToPx(),children.maxOf { it.maxIntrinsicHeight(slot) })
        val items = children.map { it.measure(Constraints.fixed(slot,height)) }
        val rows = (count+columns-1)/columns
        val start = (width-columns*(slot+gap)+gap)/2
        layout(width,(height+gap)*rows+gap) {
            items.forEachIndexed { i,item ->
                item.placeRelative(start+i%columns*(slot+gap),gap+i/columns*(height+gap))
            }
        }
    }
}

@Composable
internal fun StudioSwitch(checked: Boolean) {
    val colors = LocalStudioTheme.current
    val progress = animateFloatAsState(if(checked) 1f else 0f,
        animationSpec=tween(if(colors.motion) 175 else 0),label="Switch thumb")
    Spacer(Modifier.size(52.dp,26.dp).clip(studioPill).border(1.dp,colors.rim,studioPill)
        .drawWithCache {
            val r = size.height*.4f
            val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
            onDrawBehind {
                val t = progress.value
                val x = size.height*.5f+(size.width-size.height)*(if(rtl) 1f-t else t)
                drawRect(lerp(colors.inactive,colors.accent,t))
                drawCircle(lerp(Color.White,colors.accentInk,t),r,Offset(x,center.y))
            }
        })
}
