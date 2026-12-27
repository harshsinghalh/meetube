"""Reproduce the Java to GLES comparison after resolving Media3 with Gradle."""
import os
import sys
from pathlib import Path
import subprocess
import tempfile
import zipfile

tool = Path(__file__).resolve().parent
root = tool.parents[2]
src = root / "mobile/src/stmobile/java/com/newtube/mobile/ui/vision"
sdk = Path(os.environ["ANDROID_HOME"]) / "platforms"
cache = Path(os.getenv("GRADLE_USER_HOME",Path.home()/".gradle")) / "caches/modules-2/files-2.1"
version = "1.11.1"

def aar(module):
    key = "media3-" + module
    files = list((cache/"androidx.media3"/key/version).glob("*/"+key+"-"+version+".aar"))
    if os.getenv("MAVEN_LOCAL_REPO"):
        files += list((Path(os.environ["MAVEN_LOCAL_REPO"])/"androidx/media3"/key/version).glob(key+"-"+version+".aar"))
    if not files:
        raise SystemExit("Resolve "+key+" "+version+" first")
    return files[0]

with tempfile.TemporaryDirectory() as tmp:
    work = Path(tmp)
    jars = [next(sdk.glob("android-37*/android.jar"))]
    for mod in ["common","effect"]:
        with zipfile.ZipFile(aar(mod)) as package:
            path = work / (mod+".jar")
            path.write_bytes(package.read("classes.jar"))
            jars.append(path)
    jars += sorted((cache/"com.google.guava/guava").glob("*/*/*android.jar"))
    cp = os.pathsep.join(map(str,jars+[work]))
    sources = [src/(name+".java") for name in ["Cube","Look","Scene","VisionEffect"]]
    subprocess.run(["javac","-proc:none","-Xmaxwarns","1","-cp",cp,"-d",work,*sources,tool/"Vectors.java"],check=True)
    if len(sys.argv)>2:
        raise SystemExit("Usage: check.py [path-to-3d.cube]")
    subprocess.run(["java","-cp",cp,"com.newtube.mobile.ui.vision.Vectors",work,*sys.argv[1:]],check=True)
    subprocess.run(["python3",tool/"parity.py",work],check=True,
                   env={**os.environ,"LP_NUM_THREADS":"1","OPENBLAS_NUM_THREADS":"1"})
