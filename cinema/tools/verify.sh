#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
python3 cinema/tools/check.py "$@"
python3 cinema/tools/sync_test.py
python3 cinema/tools/release.py
python3 cinema/tools/release_test.py
python3 cinema/tools/fx_test.py
export NEWTUBE_BENCH_DIR="$PWD/cinema/build/bench"
mkdir -p "$NEWTUBE_BENCH_DIR"
cp MediaServiceCore/youtubeapi/src/test/resources/video_info/player_2026_09/*.json "$NEWTUBE_BENCH_DIR/"
./gradlew --max-workers=4 :mobile:testStmobileDebugUnitTest :common:testDebugUnitTest \
  :sabr-media3:testDebugUnitTest :mobile:assembleStmobileDebug :mobile:assembleStmobileRelease
