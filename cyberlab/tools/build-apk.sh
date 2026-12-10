#!/usr/bin/env bash
#
# One-shot local build for «یوسف سایبەر / Yousf Cyber».
#
#   ./tools/build-apk.sh                 # arm64-v8a (default)
#   ./tools/build-apk.sh armeabi-v7a
#   SKIP_VERIFY=1 ./tools/build-apk.sh   # skip the static gate
#
# What it does, in order:
#   1. python3 tools/verify.py            static / i18n / safety gate
#   2. tools/fetch-proot.sh               libproot.so + libtalloc.so → jniLibs/<abi>
#   3. gradle wrapper                     only if ./gradlew is missing
#   4. ./gradlew assembleDebug
#   5. apk-out/YousfCyber-v<name>.apk + .sha256, ready to upload / adb install
#
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

ABI="${1:-arm64-v8a}"
GREEN='\033[0;32m'; RED='\033[0;31m'; DIM='\033[2m'; NC='\033[0m'
say() { printf "${GREEN}›${NC} %s\n" "$*"; }
die() { printf "${RED}✗${NC} %s\n" "$*" >&2; exit 1; }

# ---------------------------------------------------------------- 0. toolchain
command -v java >/dev/null 2>&1 || die "java not found — install JDK 17 (sudo apt install openjdk-17-jdk)"
JAVA_MAJOR="$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/')"
say "java ${JAVA_MAJOR}"

if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ] && [ ! -f local.properties ]; then
  die "no Android SDK: export ANDROID_HOME=/path/to/Sdk or write sdk.dir=… into local.properties"
fi

# ------------------------------------------------------------- 1. static gate
if [ "${SKIP_VERIFY:-0}" != "1" ]; then
  command -v python3 >/dev/null 2>&1 || die "python3 not found (needed for tools/verify.py)"
  say "verifying sources"
  python3 tools/verify.py | tail -3
fi

# ------------------------------------------------------------------- 2. proot
if [ ! -f "app/src/main/jniLibs/$ABI/libproot.so" ]; then
  say "proot missing for $ABI — fetching"
  ./tools/fetch-proot.sh "$ABI"
else
  say "proot present for $ABI"
fi

# ------------------------------------------------------------- 3. wrapper
if [ ! -x ./gradlew ]; then
  command -v gradle >/dev/null 2>&1 || die "no ./gradlew and no gradle — install Gradle 8.7 (sdkman / apt)"
  say "generating the Gradle wrapper"
  gradle wrapper --gradle-version 8.7
fi

# --------------------------------------------------------------- 4. compile
say "assembleDebug"
./gradlew assembleDebug --console=plain

# ----------------------------------------------------------------- 5. collect
SRC="app/build/outputs/apk/debug/app-debug.apk"
[ -f "$SRC" ] || die "build finished but $SRC is missing"

VERSION="$(grep -m1 'versionName = ' app/build.gradle.kts | sed 's/.*versionName = "\(.*\)".*/\1/')"
VCODE="$(grep -m1 'versionCode = ' app/build.gradle.kts | sed 's/.*versionCode = \(.*\)/\1/')"
OUT="apk-out"
mkdir -p "$OUT"
DEST="$OUT/YousfCyber-v${VERSION}.apk"
cp "$SRC" "$DEST"
SHA="$(sha256sum "$DEST" | cut -d' ' -f1)"
printf '%s  %s\n' "$SHA" "YousfCyber-v${VERSION}.apk" > "$DEST.sha256"

printf "\n${GREEN}✓${NC} built v%s (%s)\n" "$VERSION" "$VCODE"
ls -lh "$DEST" "$DEST.sha256" | awk '{print "   " $5 "\t" $9}'
printf "${DIM}   sha256 %s${NC}\n\n" "$SHA"
echo "install :  adb install -r \"$(pwd)/$DEST\""
echo "release :  gh release create cyberlab-v${VERSION} \"$DEST\" \"$DEST.sha256\" --title \"یوسف سایبەر ${VERSION}\""
