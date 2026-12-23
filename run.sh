#!/usr/bin/env bash
# On a fresh emulator, exercise the signed APK before and after a real upgrade.
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
mkdir -p results
adb shell wm size 540x1200
adb shell wm density 240
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell wm user-rotation lock 1
adb shell wm fixed-to-user-rotation enabled
adb shell input keyevent 82
app=io.github.harshsinghalh.meetube.lighting
probe() {
    local phase=$1
    adb shell am force-stop "$app"
    adb logcat -c
    timeout 110 adb shell am instrument -w -r -e phase "$phase" "$app.check/check.WatchProbe" > "results/$phase.txt" 2>&1 || true
    cat "results/$phase.txt"
    adb logcat -d -s LightingCheck:I AndroidRuntime:E | tee "results/$phase.log"
    adb exec-out screencap -p > "results/$phase.png"
    grep -q "outcome=PASS $phase" "results/$phase.txt"
}
adb install old.apk
adb install -t tests.apk
sleep 4
status=0
probe before || status=1
adb install -r new.apk
adb shell dumpsys package "$app" | grep versionCode
sleep 3
probe upgrade || status=1
probe motion || status=1
adb pull /sdcard/Pictures/Lighting results/ || true
exit "$status"
