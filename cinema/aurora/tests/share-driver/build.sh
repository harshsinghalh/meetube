#!/usr/bin/env bash
# Test-only separate caller for an offline emulator. Never use release signing credentials.
set -euo pipefail
src="$(cd "$(dirname "$0")" && pwd)"
dest="${1:?Supply an output path for the test driver APK}"
tools="${ANDROID_HOME:?}/build-tools/36.0.0"
lib="$ANDROID_HOME/platforms/android-37.0/android.jar"
work="$(mktemp -d)"
trap 'python3 -c "import shutil,sys;shutil.rmtree(sys.argv[1])" "$work"' EXIT
"$tools/aapt2" link -o "$work/driver.apk" -I "$lib" --manifest "$src/AndroidManifest.xml"
javac --release 17 -proc:none -classpath "$lib" -d "$work" "$src/Send.java"
"$tools/d8" --lib "$lib" --min-api 29 --output "$work" "$work/org/aurora/testshare/Send.class"
jar uf "$work/driver.apk" -C "$work" classes.dex
export DRIVER_TEST_PASSWORD="$(openssl rand -hex 24)"
keytool -genkeypair -alias ephemeral -keyalg RSA -keysize 2048 -validity 2 -dname CN=LocalTest \
    -keystore "$work/fixture.p12" -storepass:env DRIVER_TEST_PASSWORD >/dev/null
"$tools/apksigner" sign --ks "$work/fixture.p12" --ks-pass env:DRIVER_TEST_PASSWORD \
    --v4-signing-enabled false --out "$dest" "$work/driver.apk"
"$tools/apksigner" verify "$dest"
