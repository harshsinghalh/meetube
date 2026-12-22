#!/usr/bin/env bash
# Run only against a disposable x86_64 AVD with an extra-wide landscape display.
set -euo pipefail
cd "$(dirname "$0")/../.."
serial=${1:?Pass the serial of a clean test emulator}
[[ "$serial" == emulator-* ]]
export ANDROID_SERIAL=$serial
test "$(adb -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r')" = 1
adb -s "$serial" shell wm size 540x1200
adb -s "$serial" shell wm density 240
adb -s "$serial" shell settings put secure immersive_mode_confirmations confirmed
adb -s "$serial" shell settings put system accelerometer_rotation 0
adb -s "$serial" shell settings put system user_rotation 1
adb -s "$serial" shell input keyevent 82
adb -s "$serial" logcat -c
./gradlew --max-workers=4 -PemulatorAbi :mobile:connectedStmobileDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.newtube.mobile.cinema.CinemaDeviceTest,com.newtube.mobile.cinema.LightingDeviceTest,com.newtube.mobile.cinema.WatchLightingTest

# A working decoder can hide a crashed JavaScript animation loop.
if adb -s "$serial" logcat -d | grep -E 'Uncaught .*android_asset/sakuga/'; then
    echo 'Sakuga WebView exception during playback' >&2
    exit 1
fi
