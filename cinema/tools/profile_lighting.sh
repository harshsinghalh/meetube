#!/usr/bin/env bash
# Sample a running playback/navigation session on one explicitly selected Android device.
# Output stays local. Never infer physical refresh or presented FPS from gfxinfo.
set -eu
: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the device to measure}"
app=io.github.harshsinghalh.meetube.lighting
dest="${1:?Specify a new results folder}"
seconds="${2:-45}"
scope="${3:-both}"
[[ $seconds =~ ^[1-9][0-9]*$ ]] && (( seconds <= 600 )) || exit 2
case "$scope" in
    music) processes=("$app") ;;
    myott) processes=("$app:myott") ;;
    both) processes=("$app" "$app:myott") ;;
    *) echo 'Use music, myott or both' >&2; exit 2 ;;
esac
mkdir -- "$dest"
tool=$(cd "$(dirname "$0")" && pwd)
adb get-state |grep -qx device
adb shell dumpsys package "$app" |grep -E 'versionCode=|versionName=' > "$dest/version.txt"
adb shell getprop ro.kernel.qemu > "$dest/emulator.txt"
adb shell getprop ro.build.version.sdk > "$dest/sdk.txt"

display_info() {
    adb shell dumpsys display |grep -E 'mActiveMode|mActiveSfDisplayMode|mBaseDisplayInfo=|mDisplayInfo=|mModeId=|renderFrameRate' >> "$dest/modes.txt" || true
}
sample() {
    for process in "${processes[@]}"; do
        adb shell dumpsys gfxinfo "$process" framestats >> "$dest/frames.txt"
    done
}
display_info
adb shell dumpsys meminfo "$app" > "$dest/memory-start.txt"
for process in "${processes[@]}"; do
    adb shell dumpsys gfxinfo "$process" reset > /dev/null
done
echo "Exercise $scope now. Capturing for $seconds seconds."
start=$SECONDS
while (( SECONDS-start < seconds )); do
    sample
    sleep .6
done
sample
adb shell dumpsys meminfo "$app" > "$dest/memory-end.txt"
adb shell dumpsys cpuinfo | grep -F "$app" > "$dest/cpu.txt" || true
display_info
python3 "$tool/frame_stats.py" --hz 60 90 120 < "$dest/frames.txt" > "$dest/budgets.json"
cat "$dest/budgets.json"
echo 'Rolling HWUI samples only. Confirm refresh and actual presentation with a physical FrameTimeline capture.'
