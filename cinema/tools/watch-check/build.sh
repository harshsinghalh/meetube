#!/usr/bin/env bash
# Build an emulator-only instrumentation APK. Sign it separately with the same
# certificate as the release APK under test. No release code is repackaged.
set -eu
src="$(cd "$(dirname "$0")" && pwd)"
out="${1:?Pass an empty output directory}"
mkdir -p "$out"
cd "$out"
mkdir -p assets classes dex
tools="$ANDROID_HOME/build-tools/36.0.0"
android="$ANDROID_HOME/platforms/android-37.0/android.jar"
# Two opposite edges, thin yellow and blue accents, hard red/blue cut at mid-height.
ffmpeg -loglevel error -y -f lavfi -i color=c=0xc42523:s=640x360:r=24:d=30 \
  -vf 'drawbox=320:0:320:180:0x1359fc:t=fill,drawbox=0:180:320:180:0x1359fc:t=fill,drawbox=0:14:640:20:0xffd500:t=fill,drawbox=0:34:640:12:0x516481:t=fill,drawbox=0:46:640:12:0xffcc00:t=fill,drawbox=0:278:640:10:0xffcd00:t=fill' \
  -c:v libx264 -threads 2 -g 24 -pix_fmt yuv420p assets/pattern.mp4
javac --release 17 -cp "$android" -d classes "$src/WatchProbe.java"
"$tools/d8" --min-api 30 --lib "$android" --output dex classes/check/*.class
"$tools/aapt2" link -I "$android" --manifest "$src/AndroidManifest.xml" -A assets -o container.apk
(cd dex && zip -q ../container.apk classes.dex)
"$tools/zipalign" -f 4 container.apk tests-unsigned.apk
