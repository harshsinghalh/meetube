"""Review gates for the integrated Lighting variant. Run after release assembly."""
import json
from pathlib import Path
import sys
from xml.etree import ElementTree
from zipfile import ZipFile

root = Path(__file__).resolve().parents[2]
mobile = root / "mobile/build"
schema = root / "cinema/ott/app/build/schemas/com.euthopiar.data.local.AppDatabase/8.json"
manifest = mobile / "intermediates/merged_manifest/stmobileRelease/processStmobileReleaseMainManifest/AndroidManifest.xml"


def require(test, message):
    if not test:
        raise SystemExit(message)


def verify_manifest():
    data = ElementTree.parse(manifest)
    ns = "{http://schemas.android.com/apk/res/android}"
    require(data.getroot().get("package") == "io.github.harshsinghalh.meetube.lighting", "Wrong host package")
    app = data.find("application")
    require(app.get(ns + "name") == "com.newtube.mobile.MobileMainApplication", "Wrong Application")
    embedded = {n.get(ns+"name"): n for n in app if n.get(ns+"name", "").startswith("com.euthopiar.")}
    require(set(embedded) == {"com.euthopiar.MainActivity", "com.euthopiar.download.EuthopiarDownloadService",
                              "com.euthopiar.download.EuthopiarDownloadJobService"}, "Review new components")
    for node in embedded.values():
        require(node.get(ns+"process") == ":myott" and node.get(ns+"exported") == "false", "Unsafe component")
        require(not node.findall(".//data"), "Review links shared with the host")
    require(not embedded["com.euthopiar.MainActivity"].findall("intent-filter"), "Extra launcher or URL handler")


def verify_database():
    db = json.loads(schema.read_text())["database"]
    require(db["version"] == 8 and db["identityHash"] == "05d95d5ec411e58942b2891295424783",
            "Review database changes and migration tests before upgrading")
    tables = {row["tableName"]: row["primaryKey"]["columnNames"] for row in db["entities"]}
    require(tables["watchlist"] == ["mediaId", "profileId"], "Watchlist lost profile boundaries")


def verify_apk(path):
    with ZipFile(path) as apk:
        names = apk.namelist()
        # Check the resolved version in the host. The standalone library has an older transitive edge.
        version = apk.read("META-INF/androidx.fragment_fragment.version").decode().strip()
        require(tuple(map(int, version.split(".")[:2])) >= (1, 3), "Fragment too old for activity results")
        for abi in ["arm64-v8a", "armeabi-v7a"]:
            for library in ["quickjs", "nuvio_engine", "ffmpegJNI", "j2v8"]:
                name = f"lib/{abi}/lib{library}.so"
                require(names.count(name) == 1, "Missing or duplicated " + name)
        seen = set()
        expected = {"com/euthopiar/MainActivity", "com/euthopiar/data/local/AppDatabase_Impl",
                    "com/euthopiar/ui/navigation/AppNavHostKt", "com/euthopiar/ui/player/PlayerScreenKt",
                    "com/newtube/mobile/ott/EmbeddedOtt", "com/newtube/mobile/ott/LightingRelease",
                    "com/euthopiar/OttEffectsKt", "com/newtube/mobile/ott/OttControls",
                    "com/newtube/mobile/cinema/SakugaTimeline", "com/newtube/mobile/ui/meetune/JoiCutIn",
                    "com/newtube/mobile/ui/meetune/JoiRail", "com/newtube/mobile/ui/meetune/JoiStripLoop", "com/newtube/mobile/cinema/LightStrip"}
        for name in names:
            if name.startswith("classes") and name.endswith(".dex"):
                data = apk.read(name)
                seen.update(c for c in expected if ("L"+c+";").encode() in data)
                require(b"Lcheck/JoiProbe;" not in data and b"JOI_CAPTURES" not in data, "Test code in release")
        require(seen == expected, f"Missing components: {expected - seen}")


if __name__ == "__main__":
    verify_manifest()
    verify_database()
    verify_apk(Path(sys.argv[1]) if len(sys.argv) > 1 else mobile /
               "outputs/apk/stmobile/release/mobile-stmobile-universal-release-unsigned.apk")
    print("Lighting manifest, My OTT schema, native libraries and APK classes checked.")
