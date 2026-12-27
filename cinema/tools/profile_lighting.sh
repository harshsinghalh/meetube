#!/usr/bin/env bash
# Sample a running playback/navigation session on one explicitly selected Android device.
# Output stays local. Never infer physical refresh or presented FPS from gfxinfo.
set -eu
: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the device to measure}"
app=io.github.harshsinghalh.meetube.lighting
dest="${1:?Specify a new results folder}"
seconds="${2:-45}"
scope="${3:-both}"
capture="${4:-hwui}"
[[ $seconds =~ ^[1-9][0-9]*$ ]] && (( seconds <= 600 )) || exit 2
case "$capture" in
    hwui|timeline) ;;
    *) echo 'Use hwui or timeline' >&2; exit 2 ;;
esac
case "$scope" in
    music|hable) processes=("$app") ;;
    myott|hable-myott) processes=("$app:myott") ;;
    both) processes=("$app" "$app:myott") ;;
    *) echo 'Use music, myott, hable, hable-myott or both' >&2; exit 2 ;;
esac
umask 077
mkdir -- "$dest"
tool=$(cd "$(dirname "$0")" && pwd)
adb get-state |grep -qx device
adb shell dumpsys package "$app" |grep -E 'versionCode=|versionName=' > "$dest/version.txt"
adb shell getprop ro.kernel.qemu > "$dest/emulator.txt"
adb shell getprop ro.build.version.sdk > "$dest/sdk.txt"
if [[ $scope = hable* ]]; then
    case "${HABLE_MODE:-}" in
        hidden|idle|active|reduced) ;;
        *) echo 'Set HABLE_MODE to the test condition (hidden, idle, active or reduced)' >&2; exit 2 ;;
    esac
    printf 'scope=%s\noperator_reported_mode=%s\n' "$scope" "$HABLE_MODE" > "$dest/condition.txt"
fi
if [[ $capture = timeline ]]; then
    sdk=$(tr -d '[:space:]' < "$dest/sdk.txt")
    if ! [[ $sdk =~ ^[0-9]+$ ]] || (( sdk < 31 )); then
        echo 'FrameTimeline requires Android 12 or newer' >&2
        exit 2
    fi
    if ! adb shell perfetto --query | grep -F 'android.surfaceflinger.frametimeline' >/dev/null; then
        echo 'FrameTimeline data source unavailable' >&2
        exit 2
    fi
fi

thermal_info() {
    adb shell dumpsys thermalservice |grep -Ei 'Thermal Status|mStatus=|mName=(battery|skin)' \
        > "$dest/thermal-$1.txt" || true
}

display_info() {
    adb shell dumpsys display |grep -E 'mActiveMode|mActiveSfDisplayMode|mBaseDisplayInfo=|mDisplayInfo=|mModeId=|renderFrameRate' >> "$dest/modes.txt" || true
}
sample() {
    for process in "${processes[@]}"; do
        adb shell dumpsys gfxinfo "$process" framestats >> "$dest/frames.txt"
    done
}
display_info
thermal_info start
adb shell dumpsys meminfo "${processes[0]}" > "$dest/memory-start.txt"
for process in "${processes[@]}"; do
    adb shell dumpsys gfxinfo "$process" reset > /dev/null
done
if [[ $capture = timeline ]]; then
    # The trace may contain system-wide layer names. Keep it local. No audio,
    # screenshots, app logging, input events or network tracing are requested.
    cat > "$dest/config.pbtxt" <<EOF
buffers { size_kb: 32768 fill_policy: RING_BUFFER }
duration_ms: $((seconds * 1000))
data_sources { config { name: "android.surfaceflinger.frametimeline" } }
data_sources { config { name: "linux.process_stats" process_stats_config { scan_all_processes_on_start: true } } }
EOF
    adb shell -T perfetto --txt -c - -o - < "$dest/config.pbtxt" \
        > "$dest/session.perfetto-trace" 2> "$dest/perfetto.log" &
    trace_pid=$!
fi
echo "Exercise $scope now. Capturing for $seconds seconds."
start=$SECONDS
while (( SECONDS-start < seconds )); do
    sample
    sleep .6
done
sample
if [[ $capture = timeline ]]; then
    if ! wait "$trace_pid" || [[ ! -s $dest/session.perfetto-trace ]]; then
        echo 'FrameTimeline capture failed. See perfetto.log.' >&2
        exit 1
    fi
    echo 'Inspect session.perfetto-trace locally and confirm that the target process produced frame records.'
fi
thermal_info end
adb shell dumpsys meminfo "${processes[0]}" > "$dest/memory-end.txt"
adb shell dumpsys cpuinfo | grep -F "$app" > "$dest/cpu.txt" || true
display_info
python3 "$tool/frame_stats.py" --hz 60 90 120 < "$dest/frames.txt" > "$dest/budgets.json"
cat "$dest/budgets.json"
echo 'Rolling HWUI samples only. Confirm refresh and actual presentation with a physical FrameTimeline capture.'
