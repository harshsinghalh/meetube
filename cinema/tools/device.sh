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
adb -s "$serial" shell input keyevent 82
./gradlew --max-workers=4 -PemulatorAbi :mobile:connectedStmobileDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.newtube.mobile.cinema.CinemaDeviceTest
