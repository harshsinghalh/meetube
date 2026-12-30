"""Audit the resolved artifact as well as the source adapter."""
import hashlib
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[2]
BUILD = ROOT / "mobile/build"
ANDROID = "{http://schemas.android.com/apk/res/android}"
MANIFEST = BUILD / "intermediates/merged_manifest/stmobileRelease/processStmobileReleaseMainManifest/AndroidManifest.xml"
MODELS = {"beat_this_final0_q8.onnx": "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
          "vocals_umxhq_int8.onnx": "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb"}
EXPECTED = {"app.aether.ui.account.SignInActivity", "app.aether.player.PlaybackService",
            "app.aether.player.KeepService", "app.aether.widget.WidgetActions", "app.aether.widget.MediaWidgetWide",
            "app.aether.widget.MediaWidgetSquare", "com.newtube.mobile.aether.ArtProvider"}


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def manifest():
    root = ET.parse(MANIFEST).getroot()
    require(root.find("uses-sdk").get(ANDROID+"minSdkVersion") == "29", "Review platform compatibility")
    app = root.find("application")
    require(app.get(ANDROID+"appComponentFactory") != "com.newtube.mobile.aether.LightingFactory",
            "Wrong application factory")
    found = set()
    for child in app:
        name = child.get(ANDROID+"name", "")
        if not (name.startswith("app.aether.") or name in EXPECTED or child.get(ANDROID+"process") == ":aether"):
            continue
        found.add(name)
        require(child.get(ANDROID+"process") is None and child.get(ANDROID+"exported") == "false",
                "Review AETHER component " + name)
        if child.tag == "activity":
            require(not child.findall("intent-filter"), "Additional entry point")
        if child.tag == "provider":
            require(child.get(ANDROID+"authorities") == root.get("package")+".aether.card", "Wrong card authority")
    require(found == EXPECTED, "Review component changes " + str(found ^ EXPECTED))


def verify(apk):
    with zipfile.ZipFile(apk) as z:
        abis = {n.split('/')[1] for n in z.namelist() if n.startswith('lib/') and n.endswith('.so')}
        require("arm64-v8a" in abis or "x86_64" in abis or "armeabi-v7a" in abis, "No compatible ABI")
        for abi in abis - {"x86"}:
            for lib in ("aether_loopmix", "aether_analysis", "sqliteJni"):
                require(f"lib/{abi}/lib{lib}.so" in z.namelist(), f"Missing {lib} for {abi}")
            if abi.startswith('arm'):
                require(f"lib/{abi}/libonnxruntime.so" in z.namelist(), "No ARM model runtime")
        for model,digest in MODELS.items():
            if "phone" in apk.name and "assets/"+model not in z.namelist():
                continue
            require(hashlib.sha256(z.read("assets/"+model)).hexdigest()==digest, "Unexpected Automix model")
        need = {s.encode() for s in ("Lapp/aether/AetherApp;", "Lapp/aether/LightingPane;", "Lapp/aether/LightingWelcomeKt;",
                "Lapp/aether/ui/lyrics/LightingLyrics;", "Lapp/aether/ui/lyrics/VerseKt;",
                "Lapp/aether/ui/lyrics/ConstellationsKt;", "Lapp/aether/ui/lyrics/line/ContinuousLineKt;",
                "Lcom/newtube/mobile/ui/playback/LyricStage;", "Lcom/newtube/mobile/ui/meetune/LyricsStudio;",
                "Lapp/aether/player/PlaybackService;", "Lcom/newtube/mobile/ui/meetune/AetherMode;", "Lcom/euthopiar/PlaybackPins;",
                "Lcom/newtube/mobile/ui/meetune/JoiEditor;", "Lcom/newtube/mobile/ott/UpdateActivity;",
                "Lcom/euthopiar/StudioActivity;", "Lcom/newtube/mobile/ui/playback/LockPanel;")}
        for entry in z.namelist():
            if entry.startswith("classes") and entry.endswith(".dex"):
                data=z.read(entry)
                need={s for s in need if s not in data}
                require(b"Landroidx/media3/extractor/DummyTrackOutput;" not in data,
                        "Outdated Media3 extractor in streaming module")
                require(b"Lapp/aether/MainActivity;" not in data, "Standalone AETHER entry point")
                require(b"Lcheck/JoiProbe;" not in data,"Instrumented build")
        require(not need, "Missing runtime descriptors " + str(need))


if __name__ == "__main__":
    manifest()
    verify(Path(sys.argv[1]) if len(sys.argv)>1 else BUILD / "outputs/apk/stmobile/release/mobile-stmobile-universal-release-unsigned.apk")
    print("MeeTune pane, private components, native modules and player assets verified")
