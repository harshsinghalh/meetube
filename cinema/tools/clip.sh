#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p cinema/build
g++ -O3 cinema/tools/tide.cpp -o cinema/build/tide
cinema/build/tide | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s 960x540 -r 30 -i - -an -pix_fmt yuv420p -c:v libx264 -threads 2 -crf 20 -preset fast -movflags +faststart cinema/src/main/res/raw/tide.mp4
