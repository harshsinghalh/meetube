#!/usr/bin/env bash
# Run on a disposable emulator with an empty library and no accounts.
set -euo pipefail
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
app=io.github.harshsinghalh.meetube.lighting
mkdir -p results
adb shell wm size 810x1752
adb shell wm density 320
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb shell input keyevent 82
adb install old.apk
adb install -r new.apk
adb install -t tests.apk
adb shell dumpsys package "$app" | grep 'versionCode=10006'
adb logcat -c
timeout 125 adb shell am instrument -w -r "$app.joitest/check.JoiProbe" > results/test.txt 2>&1 || true
cat results/test.txt
adb logcat -d -s JoiCheck:I AndroidRuntime:E | tee results/test.log
adb exec-out screencap -p > results/final.png
adb pull /sdcard/Pictures/Check results/ || true
grep -q 'outcome=PASS Joi playback' results/test.txt
