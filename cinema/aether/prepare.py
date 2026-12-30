"""Build the pinned Android and JVM modules with AETHER's own Gradle toolchain."""
from pathlib import Path
import argparse, hashlib, re, subprocess, shutil, tarfile, tempfile, urllib.request, zipfile
import xml.etree.ElementTree as ET

PIN = "5294b7e55a9c2df32bde2f5a671a8cff11730401"
SOURCE = "https://github.com/GHOSTxASR/AETHER"
NATIVE_SHA = "47db04c96bcf6eceecba830ef7f5b75c2cbd4cfe8795bf9060b4bcb3af0b0542"
root = Path(__file__).resolve().parents[1] / "build" / "aether"
ns = "{http://schemas.android.com/apk/res/android}"
ET.register_namespace("android",ns[1:-1])

def change(path, old, new):
    s = path.read_text()
    if s.count(old) != 1: raise ValueError((path, old))
    path.write_text(s.replace(old,new))

def install_lyrics(here, app):
    lyrics = app/"ui/lyrics"
    shutil.copyfile(here/"LightingLyrics.kt", lyrics/"LightingLyrics.kt")
    change(app/"ui/settings/Settings.kt", '                Choice(\n                    title = "How lyrics are drawn",',
        """                Way("Lyrics studio", "Preview the three lyric animations and share the look with MeeTune.", "Edit") {
                    app.aether.LightingPane.command("lyrics")
                }
                Choice(
                    title = "How lyrics are drawn",""")
    sky = lyrics/"Constellations.kt"
    change(sky, "private fun Constellations(", "internal fun Constellations(")
    change(sky, "lines.drop(i + 1).firstOrNull()?.startMs", "lines.getOrNull(i + 1)?.startMs")
    change(sky, "    Box(Modifier.fillMaxSize().background(Ink.Black)) {",
        "    LightingLyrics.SharedLook {\n    Box(Modifier.fillMaxSize().background(Ink.Black)) {")
    change(sky, "}\n\n@Composable\nprivate fun Quiet(", "    }\n}\n\n@Composable\nprivate fun Quiet(")
    verse = lyrics/"Verse.kt"
    change(verse, "val glowing = !reduce &&", "val glowing = LocalLyricLook.current.bloom && !reduce &&")
    change(verse, "val style = Lead.copy(textAlign = if (alignEnd)",
        "val style = Lead.copy(textAlign = if (!duet && LocalLyricLook.current.center) TextAlign.Center else if (alignEnd)")
    change(verse, "    if (line.isWordSynced) {\n        // Every timed",
        "    val ink = LocalLyricLook.current.ink\n    if (line.isWordSynced) {\n        // Every timed")
    change(verse, "    Box(modifier, contentAlignment = if (alignEnd)",
        "    val ink = LocalLyricLook.current.ink\n    Box(modifier, contentAlignment = if (alignEnd)")
    change(verse, "color = { Ink.White.copy(alpha = lit) }", "color = { ink.copy(alpha = lit) }")
    change(verse, "color = { Ink.White.copy(alpha = dimAlpha()) }", "color = { ink.copy(alpha = dimAlpha()) }")
    if verse.read_text().count("color = { Ink.White }") != 2: raise ValueError("Verse colours changed upstream")
    verse.write_text(verse.read_text().replace("color = { Ink.White }", "color = { ink }"))

def prepare(repo, apk):
    root.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        if not repo:
            repo=Path(td)/"git"
            subprocess.run(["git","clone","--no-checkout","--filter=blob:none",SOURCE,repo],check=True)
        with tempfile.TemporaryFile() as fp:
            subprocess.run(["git","-C",repo,"archive",PIN],stdout=fp,check=True)
            fp.seek(0)
            with tarfile.open(fileobj=fp) as archive:
                archive.extractall(root,filter="data")
        if not apk:
            apk=Path(td)/"native.apk"
            urllib.request.urlretrieve(SOURCE+"/releases/download/v3.2.0/AETHER.v3.2.apk",apk)
        if hashlib.sha256(apk.read_bytes()).hexdigest() != NATIVE_SHA: raise ValueError("Wrong AETHER release")
        # Only use the two matching C++ libraries from the signed upstream release.
        # The Android code, resources and all other modules are built from source.
        with zipfile.ZipFile(apk) as z:
            for abi in ("arm64-v8a","armeabi-v7a","x86_64"):
                path=root/"player/src/main/jniLibs"/abi
                path.mkdir(parents=True,exist_ok=True)
                for lib in ("libaether_analysis.so","libaether_loopmix.so"):
                    (path/lib).write_bytes(z.read("lib/"+abi+"/"+lib))
    build=root/"player/build.gradle.kts"
    s=build.read_text()
    build.write_text(s[:s.index("    // Automix's analyser")]+s[s.index("    // The models"):])
    build=root/"app/build.gradle.kts"
    s=build.read_text().replace("android.application","android.library")
    s=s[:s.index("// Release signing:")]+s[s.index("android {"):]
    s=s[:s.index('        applicationId =')]+'''        minSdk = 29
        resValue("string", "aether_cast_receiver", "CC1AD845")
    }
'''+s[s.index("    compileOptions {"):]
    build.write_text(s)
    for module in ("app","player"):
        file=root/module/"src/main/AndroidManifest.xml"
        manifest=ET.parse(file)
        app=manifest.find("application")
        app.attrib.clear()
        for node in list(app):
            if node.tag=="meta-data": continue
            name=node.get(ns+"name")
            if name in (".MainActivity", ".update.UpdateInstallReceiver"):
                app.remove(node)
                continue
            if name.startswith("."): node.set(ns+"name","app.aether"+name)
            node.set(ns+"exported","false")
            if node.tag=="activity":
                node.set(ns+"theme","@style/Theme.Aether")
                for child in node.findall("intent-filter"): node.remove(child)
            if node.tag=="provider":
                node.set(ns+"name","com.newtube.mobile.aether.ArtProvider")
                node.set(ns+"authorities","${applicationId}.aether.card")
        manifest.write(file,encoding="unicode")
    app=root/"app/src/main/kotlin/app/aether"
    player=root/"player/src/main/kotlin/app/aether/player"
    here=Path(__file__).resolve().parent
    (app/"MainActivity.kt").unlink()
    shutil.copyfile(here/"LightingPane.kt",app/"LightingPane.kt")
    install_lyrics(here, app)
    shutil.copyfile(here/"LightingWelcome.kt",app/"LightingWelcome.kt")
    change(app/"ui/onboarding/Onboarding.kt", "private fun Water(modifier: Modifier) {",
        """private fun Water(modifier: Modifier) {
    app.aether.LightingWelcome(modifier, LocalReduceMotion.current) { MovingWater(modifier) }
}

@Composable
private fun MovingWater(modifier: Modifier) {""")
    test=root/"player/src/test/kotlin/app/aether/player/PlaybackHostTest.kt"
    test.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(here/"PlaybackHostTest.kt",test)
    shell=app/"ui/Shell.kt"
    shell.write_text(shell.read_text().replace("app.aether.MainActivity.NowPlayingAsked","app.aether.LightingPane.NowPlayingAsked"))
    for path, context in [(app/"AetherApp.kt","this"),(app/"widget/MediaWidget.kt","context")]:
        s=path.read_text().replace("import app.aether.MainActivity\n","")
        s=s.replace(f"Intent({context}, MainActivity::class.java)",
            f'Intent().setClassName({context}, "com.newtube.mobile.ui.meetune.MeeTuneActivity")')
        s=s.replace("Intent.FLAG_ACTIVITY_SINGLE_TOP","Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT")
        path.write_text(s.replace("MainActivity.EXTRA_NOW_PLAYING", '"lighting.now"'))
    runtime=app/"AetherApp.kt"
    change(runtime, "class AetherApp : Application(),", """class AetherApp private constructor(private val host: Application) :
    android.content.ContextWrapper(host),""")
    s=runtime.read_text()
    runtime.write_text(s[:s.index("    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi")] + """
    companion object {
        @Volatile var existing: AetherApp? = null
            private set
        @JvmStatic @Synchronized fun of(context: Context): AetherApp {
            existing?.let { return it }
            val runtime = AetherApp(context.applicationContext as Application)
            existing = runtime // Downloads can ask for the environment while building its data sources.
            try { runtime.start() } catch (failure: Throwable) {
                existing = null
                throw failure
            }
            return runtime
        }
    }

    private fun start() {
        container = Container(host)
        coil3.SingletonImageLoader.setSafe(this)
""" + s[s.index("        keepCoversOffline()"):])
    change(runtime, "fun of(context: Context)", "fun of(context: android.content.Context)")
    change(runtime,"maxSizePercent(context, 0.33)","maxSizePercent(context, 0.15)")
    change(app/"ui/account/SignInActivity.kt", "(application as AetherApp)", "AetherApp.of(application)")
    change(app/"update/UpdateInstaller.kt", "(context.applicationContext as? AetherApp)", "AetherApp.existing")
    service=player/"PlaybackService.kt"
    change(service, "application as PlaybackEnvironment","lightingEnvironment(application)")
    with service.open("a") as dest:
        dest.write("""
internal fun lightingEnvironment(context: android.content.Context) =
    Class.forName("app.aether.AetherApp").getMethod("of", android.content.Context::class.java)
        .invoke(null, context) as PlaybackEnvironment
""")
    downloads=player/"Downloads.kt"
    downloads.write_text(downloads.read_text().replace("context.applicationContext as PlaybackEnvironment", "lightingEnvironment(context)"))
    conn=player/"PlaybackConnection.kt"
    change(conn, "    fun connect() {", (here/"PlaybackHost.inc").read_text()+"\n    fun connect() {")
    change(conn, "if (controller != null) return", "if (controller != null || connecting) return\n        connecting = true")
    change(conn, "}.getOrNull() ?: return@launch", "}.getOrNull()\n            connecting = false\n            if (c == null) { pending.clear(); return@launch }")
    change(conn, "    fun release() {", "    fun release() {\n        detachInherited()")
    change(conn, "private var route: Bundle = Bundle.EMPTY", "private var route: Bundle = Bundle()")
    change(conn, "        seeking = true", "        seeking = !inherited")
    change(conn, "fun positionNow(): Long = controller?", "fun positionNow(): Long = (host ?: controller)?")
    change(conn, "        if (tracks.isEmpty()) return@with", """        if (tracks.isEmpty()) return@with
        val old = host
        detachInherited()
        old?.pause()""")
    for command in ("toggle()", "next()", "previous()", "seekTo(positionMs: Long)", "cycleRepeat()",
                    "setShuffle(on: Boolean)", "setRepeat(mode: app.aether.core.model.RepeatMode)"):
        change(conn, "fun "+command+" = with { c ->", "fun "+command+" = transport { c ->")
    for cmd in ("next","previous"):
        call = f"c.seekTo{cmd.capitalize()}()"
        change(conn, call, f'if (c === host) hostCommand?.accept("{cmd}") else {call}')
    for cmd in ("move","remove","clearUpcoming","playNext","addToQueue","skipTo"):
        s=conn.read_text()
        start=s.index(" = with { c ->", s.index("    fun "+cmd+"("))
        conn.write_text(s[:start]+s[start:].replace(" = with { c ->", " = editQueue { c ->",1))
    change(conn,"    // --- Commands ---", """    private fun editQueue(edit: (MediaController) -> Unit) {
        takeQueue()
        with(edit)
    }

    // --- Commands ---""")
    s=conn.read_text().replace("return@with play(tracks)","return@editQueue play(tracks)")
    for fn in ("extend","mend"):
        start=s.index(" = with { c ->",s.index("    fun "+fn+"("))
        s=s[:start]+s[start:].replace(" = with { c ->"," = if (inherited) Unit else with { c ->",1)
    start=s.index("    private fun publish()")
    end=s.index("    private fun describe(", start)
    p=s[start:end].replace("val c = controller ?: return", """val c = host ?: controller ?: return
        val tracks = if (inherited) hostTracks else queue
        val index = if (inherited) 0 else c.currentMediaItemIndex""")
    p=p.replace("empty = c.mediaItemCount == 0","empty = tracks.isEmpty()").replace("queue = queue","queue = tracks")
    p=p.replace("if (c.mediaItemCount == 0) -1 else c.currentMediaItemIndex","if (tracks.isEmpty()) -1 else index")
    p=p.replace("queue.getOrNull(c.currentMediaItemIndex)", "tracks.getOrNull(index)")
    p=p.replace("seeking = seeking","seeking = !inherited && seeking").replace("ensureTicker(c: MediaController)","ensureTicker(c: Player)")
    p=p.replace("controller?.isPlaying == true", "c.isPlaying").replace("val cc = controller ?: break", "val cc = host ?: controller ?: break")
    p=p.replace("route.getBundle", "(if (inherited) null else route)?.getBundle").replace("outputDevice = route", "outputDevice = if (inherited) null else route").replace("bitPerfect = route","bitPerfect = !inherited && route")
    conn.write_text(s[:start]+p+s[end:])
    change(app/"ui/settings/Settings.kt", '                Way("Sound",', '''                Way("MeeTune", "Return to your previous page and keep listening.", "Switch") {
                    app.aether.LightingPane.command("back")
                }
                Way("MeeTune customizations", "Music style, effects and mixing.", "Edit") {
                    app.aether.LightingPane.command("settings")
                }
                Way("Lighting updates", "Check for a signed release of the complete app.", "Check") {
                    context.startActivity(android.content.Intent().setClassName(context,
                        "com.newtube.mobile.ott.UpdateActivity"))
                }
                Way("Sound",''')
    change(app/"ui/profile/MemberCard.kt",'${context.packageName}.fileprovider','${context.packageName}.aether.card')
    change(app/"update/Updates.kt","val release = app.packageName == RELEASE_PACKAGE","val release = false")
    change(app/"update/Updates.kt","current = Version.of(name)","current = Version.of(\"3.2.0\")")
    change(root/"core/data/src/main/kotlin/app/aether/core/data/Account.kt",'getSharedPreferences("account",','getSharedPreferences("aether_account",')
    # Keep the vendor app's launcher artwork out of the host icon namespace.
    for d in (root/"app/src/main/res").glob("mipmap*"):
        for item in d.glob("ic_launcher*"): item.unlink()
    print("Prepared AETHER", PIN)

if __name__=="__main__":
    args=argparse.ArgumentParser()
    args.add_argument("--repo",type=Path)
    args.add_argument("--apk",type=Path)
    opt=args.parse_args()
    prepare(opt.repo,opt.apk)
