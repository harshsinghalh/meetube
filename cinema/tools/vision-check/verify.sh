#!/usr/bin/env bash
# Run after Gradle has resolved the Media3 effect and common artifacts.
set -euo pipefail
cd "$(dirname "$0")/../../.."
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
src=mobile/src/stmobile/java/com/newtube/mobile/ui/vision
javac -d "$work" "$src/Cube.java" "$src/Scene.java" "$src/Look.java" cinema/tools/vision-check/SampleLook.java
java -cp "$work" com.newtube.mobile.ui.vision.SampleLook "$work/Evening.cube"
python3 cinema/tools/vision-check/check.py
python3 cinema/tools/vision-check/check.py cinema/docs/lighting-1.0.16/Evening.cube
# Compile the disposable instrumentation package without production credentials.
bash cinema/tools/joi-check/build.sh "$work/probe"
test -s "$work/probe/tests-unsigned.apk"
