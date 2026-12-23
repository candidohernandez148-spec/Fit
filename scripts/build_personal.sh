#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ $# -ne 1 ]]; then echo "Usage: bash scripts/build_personal.sh /absolute/path/to/Fere_fit_V_5.6.74.apk_Decompiler.com.zip" >&2; exit 2; fi
ZIP="$(realpath "$1")"
test -f "$ZIP"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -n "$SDK" || { echo "Set ANDROID_HOME to your Android SDK" >&2; exit 2; }
export ANDROID_NDK_HOME="$SDK/ndk/27.2.12479018"
test -d "$ANDROID_NDK_HOME"
command -v gradle >/dev/null
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo test --manifest-path native/Cargo.toml
(cd native && cargo ndk -t arm64-v8a -t armeabi-v7a -o ../app/src/main/jniLibs build --release)
gradle :app:verifyPersonalApk "-PpersonalJieliZip=$ZIP" --stacktrace
echo "APK: dist/Fit-WAT101-personal.apk"
