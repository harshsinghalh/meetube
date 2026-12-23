#!/usr/bin/env bash
# Reproduce the fixed-frame comparison against the previous standalone APK's
# renderer. Both sides receive the exact same source frame and preferences.
set -euo pipefail
cd "$(dirname "$0")/../../.."
base=373de5e4213e0946319e42052d655d774906af77
tools=cinema/tools/watch-check
src=cinema/src/main/java/com/newtube/mobile/cinema
export LIGHTING_COMPARISON="$PWD/cinema/build/contrast"
out="$LIGHTING_COMPARISON"
mkdir -p "$out/comparison"
git show "$base:$src/LightStrip.java" | sed 's/LightStrip/OldLightStrip/g;s/Cinema.LED_SEGMENTS/"individual_leds"/g;s/EdgeGradient/OldEdgeGradient/g' > "$out/comparison/OldLightStrip.java"
git show "$base:$src/EdgeGradient.java" | sed 's/EdgeGradient/OldEdgeGradient/g' > "$out/comparison/OldEdgeGradient.java"
cp "$tools/ContrastTest.java" "$tools/MotionTest.java" "$out/comparison/"
bash "$tools/build.sh" "$out/probe"
ffmpeg -y -loglevel error -i "$out/probe/assets/pattern.mp4" -vf scale=32:64:flags=bilinear -frames:v 1 -f rawvideo -pix_fmt rgb24 "$out/pattern.rgb"
clip=cinema/src/main/res/raw/tide.mp4
if [[ -n ${LIGHTING_APK:-} ]]; then
    unzip -p "$LIGHTING_APK" 'res/*.mp4' > "$out/packaged.mp4"
    cmp "$clip" "$out/packaged.mp4"
    clip="$out/packaged.mp4"
fi
ffmpeg -y -loglevel error -i "$clip" -vf scale=32:64:flags=bilinear -f rawvideo -pix_fmt rgb24 "$out/clip.rgb"
./gradlew --max-workers=4 -I "$tools/comparison.init.gradle" "$@" :mobile:testStmobileDebugUnitTest --tests 'com.newtube.mobile.cinema.*'
grep 'Height ' mobile/build/test-results/testStmobileDebugUnitTest/TEST-com.newtube.mobile.cinema.ContrastTest.xml
grep 'Motion SDK ' mobile/build/test-results/testStmobileDebugUnitTest/TEST-com.newtube.mobile.cinema.MotionTest.xml
