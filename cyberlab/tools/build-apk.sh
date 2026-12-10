#!/usr/bin/env bash
# One-shot build: fetch proot, compile, print the APK path.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

ABI="${1:-arm64-v8a}"

if [ ! -f "app/src/main/jniLibs/$ABI/libproot.so" ]; then
  echo "› proot not present for $ABI — fetching"
  ./tools/fetch-proot.sh "$ABI"
fi

if [ ! -f "gradlew" ]; then
  echo "› generating the Gradle wrapper"
  gradle wrapper --gradle-version 8.7
fi

./gradlew assembleDebug

APK="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
echo
if [ -f "$APK" ]; then
  echo "✓ APK: $APK"
  ls -lh "$APK"
  echo
  echo "install with:  adb install -r \"$APK\""
else
  echo "✗ build finished but no APK was produced — check the Gradle output above" >&2
  exit 1
fi
