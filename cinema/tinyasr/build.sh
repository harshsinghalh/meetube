#!/usr/bin/env bash
# Linux x86_64, Rust 1.101.0, NDK r28c, no network or Android SDK required after setup.
set -euo pipefail
cd "$(dirname "$0")"
ROOT=$(cd ../.. && pwd)
out="${HABBLE_JNI_DIR:-$ROOT/mobile/build/generated/habbleJni}"
export CARGO_TARGET_DIR="${CARGO_TARGET_DIR:-$ROOT/mobile/build/habble-rust}"
export CARGO_BUILD_JOBS="${CARGO_BUILD_JOBS:-2}"
# Pin the header together with the source. Models are verified by the app separately.
sha256sum --check --quiet UPSTREAM.sha256
[[ "$(rustc --version)" == "rustc 1.101.0 "* ]] || { echo 'Use Rust 1.101.0' >&2; exit 1; }
[[ "$(cargo --version)" == "cargo 1.101.0 "* ]] || { echo 'Use Cargo 1.101.0' >&2; exit 1; }
common=(-std=gnu11 -O2 -Wall -Wextra -Werror -Wno-unused-parameter -fPIC -fvisibility=hidden
        -fstack-protector-strong -ffunction-sections -fdata-sections -shared -Iupstream/include
        -Wl,--version-script=export.map,--gc-sections,-z,defs,-z,now,-z,relro)
build_rust() {
    cargo build --offline --manifest-path upstream/Cargo.toml --features c-api --release --target "$1"
}
if [[ "${1:-}" == --host ]]; then
    : "${JAVA_HOME:?Set JAVA_HOME to the host JDK}"
    target=x86_64-unknown-linux-gnu
    build_rust "$target"
    mkdir -p "$CARGO_TARGET_DIR/host"
    gcc "${common[@]}" -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" bridge.c \
        "$CARGO_TARGET_DIR/$target/release/libtinyasr.a" -lm -ldl -lpthread \
        -o "$CARGO_TARGET_DIR/host/libhabble_asr.so"
    exit
fi

ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:-}/ndk/28.2.13676358}"
grep -qx 'Pkg.Revision = 28.2.13676358' "$ndk/source.properties" ||
    { echo 'Set ANDROID_NDK_HOME to Android NDK 28.2.13676358' >&2; exit 1; }
tool="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
build_android() {
    local abi=$1 target=$2 driver=$3
    local compiler="$tool/${driver}29-clang"
    local destination="$out/$abi/libhabble_asr.so"
    local prefix=${target//-/_}
    local -a arch_flags=()
    if [[ "$abi" == armeabi-v7a ]]; then
        # TinyASR contains handwritten ARMv7 NEON kernels. Keep the JNI entry at baseline
        # ARMv7 so it can check HWCAP before calling any NEON-enabled Rust.
        export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_RUSTFLAGS="-C target-feature=+neon"
        arch_flags=(-mfpu=vfpv3-d16)
    fi
    export "CARGO_TARGET_${prefix^^}_LINKER=$compiler"
    build_rust "$target"
    mkdir -p "$out/$abi"
    local linked="$CARGO_TARGET_DIR/$target/release/libhabble_asr.so"
    "$compiler" "${common[@]}" "${arch_flags[@]}" -Wl,-z,max-page-size=16384 \
        -Wl,-soname,libhabble_asr.so -Wl,--build-id=sha1 bridge.c \
        "$CARGO_TARGET_DIR/$target/release/libtinyasr.a" -lm -ldl -llog -landroid -o "$linked"
    "$tool/llvm-strip" --strip-unneeded "$linked" -o "$linked.stripped"
    test "$("$tool/llvm-nm" -D --defined-only "$linked.stripped" | awk '{print $3}')" = JNI_OnLoad
    "$tool/llvm-readelf" -lW "$linked.stripped" |
        awk '$1 == "LOAD" {n++; if ($NF != "0x4000" && $NF != "0x10000") bad=1} END {exit (!n || bad)}'
    install -m 644 "$linked.stripped" "$destination"
    sha256sum "$destination"
}
build_android arm64-v8a aarch64-linux-android aarch64-linux-android
build_android armeabi-v7a armv7-linux-androideabi armv7a-linux-androideabi
build_android x86_64 x86_64-linux-android x86_64-linux-android
