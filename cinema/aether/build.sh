#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../build/aether"
bash gradlew --no-configuration-cache --max-workers=2 -Dorg.gradle.jvmargs=-Xmx6g \
    -Pkotlin.compiler.execution.strategy=in-process \
    :app:assembleRelease :core:data:assembleRelease :core:designsystem:assembleRelease :player:assembleRelease \
    :ytmusic:jar :core:model:jar :core:lyrics:jar :core:transfer:jar :core:automix:jar \
    :sources:youtube:jar :sources:local:assembleRelease :sources:addon:jar :sources:apple:jar :sources:canvas:jar "$@"
mkdir -p ../aether-libs
for name in app core/data core/designsystem player sources/local; do
    cp "$name"/build/outputs/aar/*-release.aar ../aether-libs/
done
for name in ytmusic core/model core/lyrics core/transfer core/automix sources/youtube sources/addon sources/apple sources/canvas; do
    cp "$name"/build/libs/*.jar ../aether-libs/
done
