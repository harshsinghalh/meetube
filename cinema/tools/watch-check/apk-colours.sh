#!/usr/bin/env bash
# Run the release colour classes in ART, without installing or launching the app.
# Use a disposable Android 11 emulator and the matching release checkout.
set -euo pipefail
apk="${1:?Supply the signed Lighting APK}"
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
root="$(cd "$(dirname "$0")/../../.." && pwd)"
mkdir -p "$root/cinema/build"
out=$(mktemp -d "$root/cinema/build/apk-check.XXXXXX")
classes="$root/mobile/build/intermediates/javac/stmobileRelease/compileStmobileReleaseJavaWithJavac/classes"
tools="$ANDROID_HOME/build-tools/36.0.0"
"$tools/apksigner" verify "$apk"
javac --release 17 -proc:none -cp "$classes" -d "$out" "$root/cinema/tools/watch-check/ApkColourTest.java"
# Keep the reference implementation off the device classpath.
"$tools/d8" --lib "$ANDROID_HOME/platforms/android-37.0/android.jar" --min-api 30 \
    --output "$out" "$out/com/newtube/mobile/cinema/ApkColourTest.class"
remote=$(adb shell mktemp -d /data/local/tmp/colour.XXXXXX | tr -d '\r')
adb push "$out/classes.dex" "$remote/colour.dex"
adb push "$apk" "$remote/lighting.apk"
adb shell "cd '$remote' && /system/bin/dalvikvm -Xint -cp colour.dex:lighting.apk com.newtube.mobile.cinema.ApkColourTest"
