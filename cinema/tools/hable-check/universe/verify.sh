#!/usr/bin/env bash
# From the repository root, Linux x86_64 with JDK 21, Mesa EGL and libGL.
# Supply JNA_JAR if not using Gradle's local JNA 5.17.0.
set -euo pipefail
dest=${1:?Pass an output directory}
host=cinema/tools/hable-check/universe
src=mobile/src/stmobile/java/com/newtube/mobile/ui/hable
jars=("${GRADLE_USER_HOME:-$HOME/.gradle}"/wrapper/dists/gradle-*-bin/*/gradle-*/lib/plugins/jna-5.17.0.jar)
jar=${JNA_JAR:-${jars[0]}}
[[ -f "$jar" ]] || { echo 'Set JNA_JAR to a local JNA jar' >&2;exit 2; }
mkdir -p "$dest/classes"
javac -cp "$jar" -d "$dest/classes" "$src"/Universe{Particles,Renderer,Budget}.java "$host"/{GLES20,UniverseSmoke}.java
export EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 MESA_GLES_VERSION_OVERRIDE=2.0
java -Djava.awt.headless=true -cp "$dest/classes:$jar" com.newtube.mobile.ui.hable.UniverseSmoke "$dest"
