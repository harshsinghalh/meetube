#!/usr/bin/env bash
# Runs against the checked-in host. Release signing and deployment are separate opt-in operations.
set -euo pipefail
cd "$(dirname "$0")/../.."
python3 -B cinema/aurora/verify.py
python3 -B cinema/aurora/test_assess.py
(cd cinema/aurora/backend && python3 -B -m unittest test_backend)
export JOI_CAPTURES="$PWD/mobile/build/reports/aurora/captures"
mkdir -p "$JOI_CAPTURES"
./gradlew --max-workers=3 --continue -I cinema/aurora/inventory.gradle \
  :mobile:auroraInventory :mobile:assembleStmobileDebug :mobile:testStmobileDebugUnitTest \
  --tests '*meesave.*' --tests '*ui.aurora.*' --tests '*AuroraPlaybackTest' \
  --tests '*AppIconSwitchTest' --tests '*MediaWorkloadTest' --tests '*ProfileArtworkTest'
sha256sum mobile/build/outputs/apk/stmobile/debug/*.apk > mobile/build/reports/aurora/SHA256SUMS
git rev-parse HEAD > mobile/build/reports/aurora/source.txt
git submodule status --recursive >> mobile/build/reports/aurora/source.txt
