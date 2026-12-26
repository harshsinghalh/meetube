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
            if name==".update.UpdateInstallReceiver":
                app.remove(node)
                continue
            if name.startswith("."): node.set(ns+"name","app.aether"+name)
            node.set(ns+"process",":aether")
            node.set(ns+"exported","false")
            if node.tag=="activity":
                node.set(ns+"theme","@style/Theme.Aether")
                for child in node.findall("intent-filter"): node.remove(child)
                if name==".MainActivity": node.set(ns+"launchMode","singleTop")
            if node.tag=="provider":
                node.set(ns+"name","com.newtube.mobile.aether.ArtProvider")
                node.set(ns+"authorities","${applicationId}.aether.card")
        manifest.write(file,encoding="unicode")
    app=root/"app/src/main/kotlin/app/aether"
    change(root/"player/src/main/kotlin/app/aether/player/PlaybackConnection.kt","    fun toggle() = with { c ->",
           "    fun pauseForLighting() = with { it.pause() }\n\n    fun toggle() = with { c ->")
    change(app/"ui/settings/Settings.kt", '                Way("Sound",', '''                Way("MeeTune", "Pause AETHER and return to your music in Lighting.", "Switch") {
                    container.playback.pauseForLighting()
                    context.startActivity(android.content.Intent().setClassName(context,
                        "com.newtube.mobile.ui.meetune.MeeTuneActivity").addFlags(
                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    (context as? android.app.Activity)?.finish()
                }
                Way("Lighting updates", "Check for a signed release of the complete app.", "Check") {
                    context.startActivity(android.content.Intent().setClassName(context,
                        "com.newtube.mobile.ott.UpdateActivity"))
                }
                Way("Sound",''')
    change(app/"ui/profile/MemberCard.kt",'${context.packageName}.fileprovider','${context.packageName}.aether.card')
    change(app/"AetherApp.kt","        CrashNote.keep(this)",'''        android.webkit.WebView.setDataDirectorySuffix("aether")
        CrashNote.keep(this)''')
    change(app/"MainActivity.kt","        super.onCreate(savedInstanceState)",'''        super.onCreate(savedInstanceState)
        if (getSharedPreferences("aether_host",0).getBoolean("fast",true)) {
            val display = getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val power = getSystemService(android.os.PowerManager::class.java)
            if (display != null && !power.isPowerSaveMode) {
                val mode = display.mode
                window.attributes = window.attributes.apply {
                    preferredRefreshRate = display.supportedModes.filter { it.physicalWidth == mode.physicalWidth &&
                        it.physicalHeight == mode.physicalHeight }.maxOfOrNull { it.refreshRate } ?: 0f
                }
            }
        }''')
    change(app/"MainActivity.kt","val coldStart = savedInstanceState == null && !booted",
           'val coldStart = savedInstanceState == null && !booted && getSharedPreferences("aether_host",0).getBoolean("intro",true)')
    change(app/"MainActivity.kt","        enableEdgeToEdge(",'''        val host = getSharedPreferences("aether_host",0)
        if (intent.hasExtra("lighting.intro")) host.edit()
            .putBoolean("intro",intent.getBooleanExtra("lighting.intro",true))
            .putBoolean("fast",intent.getBooleanExtra("lighting.fast",true))
            .putBoolean("reduce",intent.getBooleanExtra("lighting.reduce",false)).apply()
        enableEdgeToEdge(''')
    change(app/"MainActivity.kt","val systemReducesMotion = SystemSettings.","val systemReducesMotion = host.getBoolean(\"reduce\",false) || SystemSettings.")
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
