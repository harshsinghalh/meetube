package com.euthopiar

import android.os.Bundle

/** The embedded player and preview use the same typed options. No host profile keys. */
internal data class Option(
    val id: String, val title: String, val initial: Any, val values: List<String> = emptyList(),
    val hint: String = ""
) {
    fun checked(value: Any?): Any = when {
        initial is Boolean && value is Boolean -> value
        initial is Int && value is Int && value in values.indices -> value
        else -> initial
    }
}

internal object StudioCatalog {
    private fun toggle(id: String, title: String, initial: Boolean = true, hint: String = "") =
        Option(id,title,initial,hint = hint)
    private fun pick(id: String, title: String, initial: Int, vararg labels: String) =
        Option(id,title,initial,labels.toList())

    val sections = linkedMapOf(
        "Appearance" to listOf(
            pick("studioTheme","Editor theme",0,"AMOLED","Midnight","Sky"),
            toggle("studioSystemFont","Use system font in editor",false),
            pick("palette","Color theme",0,"Euthopiar","Graphite","Midnight","Plum","Forest","Espresso"),
            toggle("black","Pure black background",false),
            pick("accent","Accent color",0,"Coral","Sky","Mint","Orchid","Amber","Rose","Ice"),
            pick("material","Sheet style",0,"Glass","AMOLED","Mist"),
            toggle("blur","Allow background blur"),
            toggle("adaptive","Optimize glass during transitions"),
            pick("navStyle","Navigation bar",0,"Euthopiar","Floating","Docked"),
            toggle("labels","Show tab labels",false),
            toggle("fixed","Keep navigation visible",false),
            toggle("fixedTop","Keep Home header expanded",false),
            toggle("tabMotion","Animate tab changes"),
            pick("bloom","Tab glow",1,"Off","White","Accent","Per tab")
        ),
        "Effects" to listOf(
            pick("weather","Home animation",0,"Off","Snow","Sakura","Stars"),
            pick("where","Show animation on",0,"Home only","All browsing screens"),
            pick("density","Particle density",1,"Light","Normal","Full"),
            pick("drift","Drift speed",1,"Slow","Natural","Fast"),
            toggle("glass","Liquid glass"),
            toggle("progress","Progress glow"),
            toggle("search","Search glow"),
            toggle("typing","Typing glow"),
            toggle("watched","Watched line on thumbnails"),
            toggle("timeIcon","Icons on time pills"),
            toggle("sound","Refresh sound"),
            toggle("haptic","Haptics"),
            pick("touch","Haptic strength",1,"Light","System","Firm")
        ),
        "Posters" to listOf(
            pick("cards","Card size",0,"Euthopiar","Compact","Balanced","Large"),
            pick("radius","Poster corners",0,"Euthopiar","Square","8 dp","16 dp","24 dp"),
            toggle("outlines","Poster borders"),
            toggle("titles","Titles below posters"),
            toggle("ratings","Ratings below posters"),
            toggle("badges","Release badges"),
            toggle("years","Year badge",false)
        ),
        "Player" to listOf(
            toggle("stemShortcut","StemFusion button",true,"Show the audio mixer on player controls."),
            toggle("alwaysCaption","Always show caption button",false,"Keep a CC shortcut on screen when playback controls hide. Hidden while locked or in picture-in-picture."),
            pick("hide","Hide controls after",0,"3.5 seconds","2 seconds","5 seconds","8 seconds","Manual"),
            pick("buttonSize","Glass button size",1,"Compact","Standard","Large"),
            pick("buttonShape","Glass button shape",0,"Circle","Rounded","Soft square"),
            toggle("tips","Long-press tooltips"),
            toggle("clock","Elapsed time and duration"),
            toggle("liveGlass","Live video blur behind controls",false,
                "Re-samples video behind the glass on supported devices. Leave off for smoother controls."),
            toggle("showUnchecked","Show unchecked sources",false,
                "Include sources that cannot be checked in advance, such as private or peer-to-peer streams. Failed sources stay hidden."),
            toggle("checkAudio","Check streaming audio on details pages",true,
                "Checks stream metadata from your enabled providers. Uses extra data while browsing."),
            toggle("transport","Animate play and pause"),
            toggle("refresh","High refresh rate"),
            toggle("audioFirst","Audio in main row"),
            toggle("subsFirst","Captions in main row"),
            toggle("qualityFirst","Quality in main row"),
            toggle("sourceFirst","Sources in main row"),
            toggle("episodesFirst","Episodes in main row"),
            toggle("tuningFirst","Speed and settings in main row"),
            toggle("pipFirst","Picture in picture in main row",false),
            toggle("castFirst","Cast in main row",false),
            toggle("externalFirst","External player in main row",false),
            toggle("infoFirst","Information in main row",false)
        ),
        "Timeline" to listOf(
            toggle("redTrack","Use a colored timeline"),
            pick("trackInk","Timeline color",0,"Red","Accent","Sky","Gold","Mint","Pink"),
            pick("weight","Line thickness",1,"Fine","Standard","Bold"),
            pick("thumb","Playhead size",1,"Small","Standard","Large"),
            toggle("buffer","Show buffered range"),
            toggle("seekTap","Tap to seek"),
            toggle("pill","Scrub time bubble"),
            toggle("offset","Time difference in bubble"),
            toggle("timeline","Animate timeline while dragging"),
            toggle("motion","Sakuga motion"),
            pick("tempo","Animation tempo",1,"Relaxed","Normal","Quick"),
            toggle("wind","Wind particles"),
            toggle("seek","Seek effects"),
            toggle("particles","Sakuga particles"),
            toggle("words","Comic lettering")
        ),
        "Lighting" to listOf(
            toggle("edges","Side lighting",true,"Use Fit in landscape with space on either side."),
            toggle("left","Left side"),toggle("right","Right side"),
            toggle("gradient","Continuous color gradients"),
            pick("spread","Light spread",0,"Focused","Soft","Diffuse"),
            pick("precision","Color precision",0,"Automatic","Standard"),
            toggle("brightness","Auto brightness"),toggle("cuts","Detect scene cuts"),
            toggle("corners","Corner diffusion"),toggle("sparkle","Sparkles",false),
            pick("strength","Intensity",3,"25%","50%","75%","100%"),
            pick("colour","Color response",2,"Muted","Natural","Rich","Vivid"),
            pick("smooth","Response time",1,"Quick","Balanced","Soft"),
            pick("falloff","Falloff",2,"Flat","Gentle","Medium","Deep"),
            pick("performance","Sampling",0,"Adaptive","Eco","12 Hz","30 Hz","60 Hz")
        )
    )
    val all = sections.values.flatten().associateBy { it.id }
    fun normalize(map: Map<String,*>) = all.mapValues { (key, option) -> option.checked(map[key]) }

    @JvmStatic fun filter(bundle: Bundle): Bundle {
        val result = Bundle()
        for (id in bundle.keySet()) {
            val option = all[id] ?: continue
            val v = bundle.get(id)
            if (v != option.checked(v)) continue
            if (v is Boolean) result.putBoolean(id,v)
            if (v is Int) result.putInt(id,v)
        }
        return result
    }
}
