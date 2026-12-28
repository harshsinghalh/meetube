#!/usr/bin/env bash
# Run on a disposable emulator with an empty library and no accounts.
set -euo pipefail
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
app=io.github.harshsinghalh.meetube.lighting
mkdir -p results
tools=$(cd "$(dirname "$0")" && pwd)
measure_glass() {
    local phase=$1
    adb shell dumpsys display >"results/$phase-display.txt"
    adb shell dumpsys SurfaceFlinger --latency >"results/$phase-vsync.txt"
    timeout 900 adb shell am instrument -w -r -e stage glass "$app.joitest/check.JoiProbe" >"results/$phase.txt"
    python3 "$tools/frames.py" "results/$phase.txt" --csv "results/$phase.csv" | tee "results/$phase-summary.txt"
}
adb shell wm size 810x1752
adb shell wm density 320
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb shell input keyevent 82
adb install old.apk
adb install -t tests.apk
# Opt into the paired benchmark on a disposable AVD with two signed versions.
# Use a 1.0.16 baseline or newer exposing the MeeVision comparison control.
if [[ ${MEASURE_GLASS:-0} = 1 ]]; then measure_glass before; fi
adb install -r new.apk
if [[ $(adb shell getprop ro.build.version.sdk | tr -d '\r') -ge 33 ]]; then
    adb shell pm grant "$app" android.permission.POST_NOTIFICATIONS
fi
adb shell dumpsys package "$app" | grep 'versionCode=10017'
if [[ ${MEASURE_GLASS:-0} = 1 ]]; then measure_glass after; fi
adb logcat -c
timeout 600 adb shell am instrument -w -r "$app.joitest/check.JoiProbe" > results/test.txt 2>&1 || true
cat results/test.txt
adb logcat -d -s JoiCheck:I AndroidRuntime:E | tee results/test.log
adb exec-out screencap -p > results/final.png
adb pull /sdcard/Pictures/Check results/ || true
grep -q 'outcome=PASS Joi playback' results/test.txt

# Resolve Euthopiar's external-player contract against the installed release. Never consent
# to the example stream. The activity must ask first, and exit cleanly on cancellation.
for kind in 'video/mp4' 'application/x-mpegURL' 'application/dash+xml'; do
    adb shell am start -W -a android.intent.action.VIEW -t "$kind" -d https://example.org/fixture -p "$app" |
        tee results/receiver.txt
    grep -q 'com.newtube.mobile.ott.StreamReceiver' results/receiver.txt
    adb shell uiautomator dump /sdcard/myott-check.xml
    adb exec-out cat /sdcard/myott-check.xml | grep -F 'Play in My OTT?' >/dev/null
    adb shell input keyevent 4
done
if adb shell am start -W -a android.intent.action.VIEW -t video/mp4 -d content://example.org/private \
        -n "$app/com.newtube.mobile.ott.OttPlayer" 2>&1 | grep -q 'Status: ok'; then
    echo "Private document player is externally reachable"
    exit 1
fi
