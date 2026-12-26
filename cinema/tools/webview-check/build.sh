#!/usr/bin/env bash
set -eu
src="$(cd "$(dirname "$0")" && pwd)"
out="${1:?Supply a fresh working directory}"
apk="$(realpath "${2:?Supply the Lighting APK to check}")"
mkdir -p "$out"
cd "$out"
mkdir classes dex
tools="$ANDROID_HOME/build-tools/36.0.0"
android="$ANDROID_HOME/platforms/android-37.0/android.jar"
unzip -q "$apk" 'assets/sakuga/*'
javac --release 17 -cp "$android" -d classes "$src/Effects.java"
"$tools/d8" --min-api 29 --lib "$android" --output dex classes/check/sakuga/*.class
"$tools/aapt2" link -I "$android" --manifest "$src/AndroidManifest.xml" -A assets -o container.apk
(cd dex && zip -q ../container.apk classes.dex)
"$tools/zipalign" -f 4 container.apk tests-unsigned.apk
