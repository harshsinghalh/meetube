#!/usr/bin/env bash
# A reproducible reviewed-advisory snapshot. Supply a local copy as argument 1 for offline CI.
set -euo pipefail
cd "$(dirname "$0")/../.."
snapshot=b12e9d146fd7e54c43f7fb40f54206300a477992
digest=2c5ccc4f08372b7f5c6a3f73a7ae1b9f6a7259659fc42403a0bc2ebd562b155b
work="$(mktemp -d)"
cleanup_scan() {
    if [[ -f "$work/github.tar.gz" ]]; then unlink "$work/github.tar.gz"; fi
    rmdir "$work"
}
trap cleanup_scan EXIT
archive="${1:-$work/github.tar.gz}"
if [[ $# -eq 0 ]]; then
    curl --fail --proto '=https' --silent --show-error --location --max-time 240 \
        "https://codeload.github.com/github/advisory-database/tar.gz/$snapshot" -o "$archive"
fi
printf '%s  %s\n' "$digest" "$archive" | sha256sum --check --status
echo "GitHub reviewed snapshot $snapshot"
python3 -B cinema/aurora/advisories.py "$archive" | python3 -B cinema/aurora/assess_ranges.py
