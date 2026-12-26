#!/usr/bin/env bash
set -eu
src="$(cd "$(dirname "$0")" && pwd)"
out="${1:?Supply an empty working directory}"
mkdir -p "$out"
cd "$out"
mkdir -p assets classes dex
tools="$ANDROID_HOME/build-tools/36.0.0"
android="$ANDROID_HOME/platforms/android-37.0/android.jar"
ffmpeg -loglevel error -y -f lavfi -i 'sine=frequency=392:duration=600:sample_rate=24000' -af volume=0.05 assets/Chime.wav
ffmpeg -loglevel error -y -f lavfi -i 'gradients=s=720x900:c0=0x162798:c1=0x18aff4:c2=0x991388:n=3:seed=5' -frames:v 1 -threads 1 assets/Dusk.png
javac --release 17 -cp "$android" -d classes "$src/JoiProbe.java"
"$tools/d8" --min-api 29 --lib "$android" --output dex classes/check/*.class
"$tools/aapt2" link -I "$android" --manifest "$src/AndroidManifest.xml" -A assets -o container.apk
(cd dex && zip -q ../container.apk classes.dex)
"$tools/zipalign" -f 4 container.apk tests-unsigned.apk
