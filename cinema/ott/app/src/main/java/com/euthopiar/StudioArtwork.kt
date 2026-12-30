package com.euthopiar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

private val coral = Color(0xffff655b)
private val gold = Color(0xffffbf4d)
private val sky = Color(0xff69bbff)
private val lilac = Color(0xffc3aaff)
private val spectral = listOf(sky,lilac,coral,gold,sky)
private val chip = RoundedCornerShape(11.dp)
private val previewShape = RoundedCornerShape(16.dp)

// The draft drives the illustration. Gradients and geometry are rebuilt only on
// a style or bounds change. Nothing here needs a decoder, blur layer or clock.
@Composable
internal fun SectionArt(group: String, fx: Effects, modifier: Modifier) {
    Spacer(modifier.clip(previewShape).drawWithCache {
        val w = size.width
        val h = size.height
        val ink = fx.tint()
        val unit = minOf(h,w)
        val scene = Brush.verticalGradient(listOf(Color(0xff191849),Color(0xff6853a8),Color(0xffea788b),Color(0xffffbf79)),0f,h*.72f)
        val violet = Color(0xff4b3692)
        val dawn = Color(0xffffae79)
        val light = group=="Lighting"
        val ambient = fx.on("edges") && light
        val inset = if (light) w*.19f else 0f
        val spread = w*(.18f+.04f*fx.choice("spread"))
        val intensity = (fx.choice("strength",3)+1)*.25f
        val left = Brush.radialGradient(listOf(violet.copy(alpha=intensity),Color.Transparent),
            Offset(inset,h*.48f),spread)
        val right = Brush.radialGradient(listOf(dawn.copy(alpha=intensity),Color.Transparent),
            Offset(w-inset,h*.56f),spread)
        val hills = Path().apply {
            moveTo(inset,h*.42f)
            lineTo(w*.39f,h*.66f)
            lineTo(w*.59f,h*.51f)
            lineTo(w*.69f,h*.61f)
            lineTo(w-inset,h*.47f)
            lineTo(w-inset,h)
            lineTo(inset,h)
            close()
        }
        val ridge = Path().apply {
            moveTo(inset,h*.76f)
            lineTo(w*.53f,h*.59f)
            lineTo(w*.76f,h*.72f)
            lineTo(w-inset,h*.63f)
            lineTo(w-inset,h)
            lineTo(inset,h)
            close()
        }
        val plate = fx.back(Color(0xff10101e))
        val track = fx.track()
        val head = Offset(w*.62f,h*.79f)
        val glow = Brush.radialGradient(listOf(track,Color.Transparent),head,unit*.24f)
        val sun = Offset(w*.69f,h*.4f)
        val sunset = Brush.radialGradient(listOf(Color(0xffffeda7),dawn.copy(.65f),Color.Transparent),sun,unit*.57f)
        val mountain = Brush.verticalGradient(listOf(Color(0xffa85a82),Color(0xff332151)),h*.46f,h*.78f)
        val horizon = Brush.verticalGradient(listOf(Color(0xff392348),plate),h*.54f,h*.86f)
        val stars = List(19) { i -> Offset(inset+(w-2*inset)*((i*37+9)%97)/98f,h*((i*29+19)%53)/130f) }
        val posters = listOf(violet,coral,sky).map { Brush.verticalGradient(listOf(it,plate),0f,h*.85f) }
        val petal = Path().apply {
            moveTo(0f,0f)
            cubicTo(-unit*.07f,-unit*.035f, -unit*.04f,-unit*.13f,0f,-unit*.094f)
            cubicTo(unit*.035f,-unit*.13f, unit*.065f,-unit*.06f,0f,0f)
        }
        onDrawBehind {
            if (group=="Posters") {
                drawRect(plate)
                val radius = floatArrayOf(.06f,0f,.04f,.09f,.13f)[fx.choice("radius")]
                val cardWidth = w*(.274f+fx.choice("cards")*.011f)
                val corner = CornerRadius(unit*radius)
                for (i in 0..2) {
                    val x = w*(i+.5f)/3-cardWidth/2
                    val top = Offset(x,h*.07f)
                    val card = Size(cardWidth,h*.69f)
                    drawRoundRect(posters[i],top,card,corner)
                    if (fx.on("outlines")) drawRoundRect(Color.White.copy(.4f),top,card,corner,style=Stroke(1.dp.toPx()))
                    drawCircle(Color.White.copy(.55f),cardWidth*.21f,Offset(x+cardWidth*.5f,h*.38f))
                    if (fx.on("badges")) drawRoundRect(ink,Offset(x+cardWidth*.12f,h*.13f),
                        Size(cardWidth*.4f,h*.065f),CornerRadius(unit*.026f))
                    if (fx.on("titles")) drawRoundRect(Color.White.copy(.85f),Offset(x,h*.82f),
                        Size(cardWidth*.8f,h*.036f),CornerRadius(unit*.015f))
                    if (fx.on("ratings")) drawCircle(gold,h*.021f,Offset(x+h*.022f,h*.92f))
                    if (fx.on("years")) drawLine(mutedInk,Offset(x+cardWidth*.26f,h*.92f),
                        Offset(x+cardWidth*.71f,h*.92f),h*.035f)
                }
                return@onDrawBehind
            }
            if (light) {
                drawRect(Color.Black)
                if (ambient && fx.on("left")) drawRect(left)
                if (ambient && fx.on("right")) drawRect(right)
            }
            drawRect(scene,Offset(inset,0f),Size(w-2*inset,h))
            for (i in stars.indices) drawCircle(Color.White.copy(.36f+i%3*.12f),unit*(.004f+i%3*.002f),stars[i])
            drawCircle(sunset,unit*.57f,sun)
            drawCircle(Color(0xfffff0bd),unit*.106f,sun)
            drawPath(hills,mountain)
            drawPath(ridge,horizon)
            if (group=="Effects" && fx.on("motion")) {
                for (i in 0 until (9+fx.choice("density",1)*6)) {
                    val x = w*((i*71+14)%97)/99f
                    val y = h*((i*47+28)%89)/97f
                    val point = Offset(x,y)
                    when (fx.choice("weather")) {
                        1 -> drawCircle(Color.White.copy(.88f),unit*(.013f+i%3*.006f),point)
                        2 -> rotate(i*48f,point) {
                            translate(point.x, point.y) {
                                drawPath(petal, if (i%2==0) Color(0xffffc6e1) else Color(0xffff81b6))
                            }
                        }
                        3 -> {
                            drawLine(gold,Offset(x-unit*.03f,y),Offset(x+unit*.03f,y),unit*.015f)
                            drawLine(Color.White,Offset(x,y-unit*.045f),Offset(x,y+unit*.045f),unit*.015f)
                        }
                    }
                }
            }
            if (group=="Appearance" || group=="Effects") {
                val floating = fx.choice("navStyle") != 2
                val x = if (floating) w*.1f else 0f
                drawRoundRect(fx.sheet(if (fx.on("glass")) Color.White.copy(.16f) else plate),
                    Offset(x,h*.69f),Size(w-2*x,h*.24f),CornerRadius(if (floating) h*.12f else 0f))
                for (i in 0..3) {
                    val cx = x+(w-2*x)*(i+.5f)/4
                    val color = if (i==0) ink else mutedInk
                    drawCircle(color,unit*.036f,Offset(cx,h*(if (fx.on("labels")) .775f else .81f)))
                    if (fx.on("labels")) drawLine(color,Offset(cx-unit*.05f,h*.865f),
                        Offset(cx+unit*.05f,h*.865f),unit*.018f)
                }
            }
            if (group=="Timeline" || group=="Player") {
                if (group=="Player") {
                    val r=fx.dockSize().value*.0055f*unit
                    val radius=when (fx.choice("buttonShape")) { 1 -> .64f; 2 -> .34f; else -> 1f }
                    drawRoundRect(Color.Black.copy(.51f),center-Offset(r,r),Size(r*2,r*2),CornerRadius(r*radius))
                    for (i in -1..1 step 2) {
                        val x = center.x+i*r*.26f
                        drawLine(Color.White,Offset(x,center.y-r*.38f),Offset(x,center.y+r*.38f),
                            r*.21f,StrokeCap.Round)
                    }
                }
                val line=unit*.036f*fx.weight()
                val radius=unit*.054f*fx.thumb()
                drawLine(mutedInk.copy(.42f),Offset(w*.1f,head.y),Offset(w*.90f,head.y),line,StrokeCap.Round)
                if (fx.on("buffer")) drawLine(mutedInk,head,Offset(w*.76f,head.y),line,StrokeCap.Round)
                drawLine(track,Offset(w*.1f,head.y),head,line,StrokeCap.Round)
                if (fx.on("progress")) drawCircle(glow,unit*.24f,head)
                drawCircle(Color.White,radius,head)
                if (group=="Timeline" && fx.on("motion") && fx.on("timeline")) {
                    for (i in 0..4) {
                        val y=head.y-unit*(.04f+i*.026f)
                        drawLine(if (i%2==0) track else Color.White,Offset(w*(.15f+i*.059f),y),
                            Offset(w*.58f,head.y-unit*.045f),unit*.013f,StrokeCap.Round)
                    }
                }
            }
        }
    })
}

private val mutedInk = Color(0xffaeafba)

@Composable
internal fun SettingArt(id: String, tint: Color, enabled: Boolean) {
    val symbol = when (id) {
        "glass","progress","search","typing","watched","timeIcon" -> null
        "palette","accent","trackInk","colour" -> Icons.Rounded.Palette
        "MeeVision" -> Icons.Rounded.Tune
        "studioSystemFont" -> Icons.Rounded.TextFields
        "black" -> Icons.Rounded.DarkMode
        "material","navStyle" -> Icons.Rounded.Layers
        "liveGlass","blur","spread","falloff" -> Icons.Rounded.BlurOn
        "labels","titles","words" -> Icons.Rounded.TextFields
        "fixed","fixedTop" -> Icons.Rounded.PushPin
        "weather" -> Icons.Rounded.AutoAwesome
        "where" -> Icons.Rounded.Home
        "density","particles","sparkle" -> Icons.Rounded.Grain
        "drift","wind" -> Icons.Rounded.Air
        "haptic","touch" -> Icons.Rounded.Vibration
        "sound" -> Icons.Rounded.Refresh
        "cards" -> Icons.Rounded.ViewModule
        "radius","outlines","corners","buttonShape" -> Icons.Rounded.CropFree
        "ratings","badges","years" -> Icons.Rounded.Star
        "checkAudio","Pinned audio language","audioFirst" -> Icons.Rounded.GraphicEq
        "Pinned caption language","subsFirst","alwaysCaption" -> Icons.Rounded.ClosedCaption
        "showUnchecked","Pinned server","sourceFirst" -> Icons.Rounded.Dns
        "qualityFirst","precision" -> Icons.Rounded.HighQuality
        "tuningFirst","tempo","smooth" -> Icons.Rounded.Speed
        "episodesFirst" -> Icons.Rounded.VideoLibrary
        "castFirst" -> Icons.Rounded.Cast
        "externalFirst" -> Icons.Rounded.OpenInNew
        "pipFirst" -> Icons.Rounded.PictureInPicture
        "infoFirst","tips" -> Icons.Rounded.Info
        "pill","offset","clock","hide" -> Icons.Rounded.AccessTime
        "seekTap","thumb","buttonSize" -> Icons.Rounded.TouchApp
        "gradient","redTrack","weight","buffer" -> Icons.Rounded.Gradient
        "edges","left","right","brightness","strength","bloom" -> Icons.Rounded.LightMode
        "cuts" -> Icons.Rounded.Movie
        "seek" -> Icons.Rounded.FastForward
        "refresh","performance","adaptive" -> Icons.Rounded.Bolt
        else -> Icons.Rounded.Animation
    }
    val graphic = if (symbol == null) Modifier.size(46.dp,34.dp).clip(chip)
        .background(Color(0xff19191c)).border(1.dp,Color.White.copy(.08f),chip)
        else Modifier.size(26.dp,32.dp)
    Box(graphic,contentAlignment=Alignment.Center) {
        val ink = if (symbol != null) tint else if (enabled) Color.White else mutedInk
        if (symbol != null) Icon(symbol,null,Modifier.size(23.dp),tint=ink)
        else Spacer(Modifier.fillMaxSize().drawWithCache {
            val w=size.width
            val h=size.height
            val r=CornerRadius(h*.115f)
            val end=Offset(.61f*w,h*.5f)
            val glow=Brush.radialGradient(listOf(ink,Color.Transparent),end,h*.34f)
            val gradient=Brush.linearGradient(if (enabled) spectral else listOf(mutedInk,mutedInk))
            onDrawBehind {
                when (id) {
                    "glass" -> {
                        for (i in 0..2) drawRoundRect(if (enabled) spectral[i+2] else mutedInk,Offset(w*(.05f+i*.307f),h*.1f),
                            Size(w*.282f,h*.58f),r)
                        drawRoundRect(Color.Black.copy(.5f),Offset(0f,h*.51f),Size(w,h*.49f))
                        drawCircle(Color.White.copy(.2f),h*.2f,Offset(w*.33f,h*.7f))
                        drawCircle(Color.White,h*.2f,Offset(w*.33f,h*.7f),style=Stroke(1.dp.toPx()))
                    }
                    "progress" -> {
                        drawLine(mutedInk,Offset(w*.12f,center.y),Offset(w*.88f,center.y),h*.048f,StrokeCap.Round)
                        drawLine(ink,Offset(w*.12f,center.y),end,h*.06f,StrokeCap.Round)
                        if (enabled) drawCircle(glow,h*.34f,end)
                        drawCircle(ink,h*.101f,end)
                        drawCircle(Color.White,h*.049f,end)
                    }
                    "typing","search" -> {
                        val pos=Offset(w*.1f,h*.2f)
                        val extent=Size(w*.8f,h*.6f)
                        drawRoundRect(Color.White.copy(.1f),pos,extent,CornerRadius(h*.18f))
                        if (id=="search") drawRoundRect(gradient,pos,extent,CornerRadius(h*.18f),style=Stroke(1.8.dp.toPx()))
                        drawCircle(Color.White,h*.066f,Offset(w*.25f,h*.476f),style=Stroke(h*.04f))
                        drawLine(Color.White,Offset(w*.286f,h*.526f),Offset(w*.331f,h*.59f),h*.039f,StrokeCap.Round)
                        if(id=="typing") drawLine(gradient,Offset(w*.43f,center.y),Offset(w*.72f,center.y),h*.09f,StrokeCap.Round)
                        drawLine(Color.White,Offset(w*.8f,h*.39f),Offset(w*.8f,h*.6f),h*.025f)
                    }
                    "watched","timeIcon" -> {
                        drawRoundRect(Color(0xff403950),Offset(w*.08f,h*.12f),Size(w*.84f,h*.76f),r)
                        drawCircle(gold,h*.102f,Offset(w*.69f,h*.345f))
                        drawLine(Color(0xff665977),Offset(w*.26f,h*.68f),Offset(w*.42f,h*.49f),h*.19f,StrokeCap.Round)
                        drawLine(Color(0xff665977),Offset(w*.42f,h*.49f),Offset(w*.64f,h*.73f),h*.19f,StrokeCap.Round)
                        if (id=="watched") drawLine(ink,Offset(w*.1f,h*.84f),Offset(w*.64f,h*.84f),h*.062f,StrokeCap.Round)
                        else {
                            drawRoundRect(Color.Black.copy(.7f),Offset(w*.42f,h*.56f),Size(w*.46f,h*.25f),r)
                            drawCircle(ink,h*.065f,Offset(w*.53f,h*.68f))
                            drawLine(Color.White,Offset(w*.63f,h*.68f),Offset(w*.79f,h*.68f),h*.034f)
                        }
                    }
                }
            }
        })
    }
}
