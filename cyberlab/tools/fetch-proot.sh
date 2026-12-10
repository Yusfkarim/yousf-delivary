#!/usr/bin/env bash
#
# Installs an Android build of `proot` into the app as a native library.
#
# Why: Android 10+ forbids executing binaries that live in writable app storage,
# but it happily executes files inside the APK's native library directory. So we
# ship proot as jniLibs/<abi>/libproot.so and exec it from nativeLibraryDir.
#
# Requirements on the build machine:
#   sudo apt install curl binutils xz-utils patchelf
#
# Usage:
#   ./tools/fetch-proot.sh              # arm64-v8a (default, 99% of phones)
#   ./tools/fetch-proot.sh armeabi-v7a  # older 32-bit devices
#
# Override the package URLs if Termux rotates their layout:
#   PROOT_DEB_URL=… TALLOC_DEB_URL=… ./tools/fetch-proot.sh
#
set -euo pipefail

ABI="${1:-arm64-v8a}"
case "$ABI" in
  arm64-v8a)   ARCH="aarch64" ;;
  armeabi-v7a) ARCH="arm" ;;
  *) echo "unsupported abi: $ABI (use arm64-v8a or armeabi-v7a)" >&2; exit 1 ;;
esac

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT_DIR/app/src/main/jniLibs/$ABI"
BASE="https://packages.termux.dev/apt/termux-main/pool/main"

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "missing '$1' — install it ($2)" >&2; exit 1; }
}
need curl curl
need ar binutils
need patchelf patchelf

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

latest_deb() {
  # $1 = pool folder, $2 = package prefix
  curl -fsSL "$BASE/$1/" \
    | grep -oE "${2}_[^\"']*_${ARCH}\.deb" \
    | sort -u \
    | tail -n 1
}

PROOT_DEB="${PROOT_DEB_URL:-$BASE/p/proot/$(latest_deb p/proot proot)}"
TALLOC_DEB="${TALLOC_DEB_URL:-$BASE/libtalloc/$(latest_deb libtalloc libtalloc)}"

echo "› proot : $PROOT_DEB"
echo "› talloc: $TALLOC_DEB"

fetch_and_unpack() {
  local url="$1" name="$2"
  curl -fsSL --retry 3 -o "$WORK/$name.deb" "$url"
  mkdir -p "$WORK/$name"
  ( cd "$WORK/$name" && ar x "../$name.deb" )
  local data
  data="$(ls "$WORK/$name"/data.tar.* | head -n 1)"
  tar -xf "$data" -C "$WORK/$name"
}

fetch_and_unpack "$PROOT_DEB" proot
fetch_and_unpack "$TALLOC_DEB" talloc

mkdir -p "$DEST"

cp "$WORK/proot/usr/bin/proot" "$DEST/libproot.so"
TALLOC_SRC="$(find "$WORK/talloc" -name 'libtalloc.so*' -type f | head -n 1)"
cp "$TALLOC_SRC" "$DEST/libtalloc.so"

# The Termux build links against libtalloc.so.2; the APK can only ship lib*.so.
patchelf --replace-needed libtalloc.so.2 libtalloc.so "$DEST/libproot.so" || true
chmod 755 "$DEST/libproot.so" "$DEST/libtalloc.so"

echo
echo "✓ installed:"
ls -l "$DEST"
echo
echo "sha256:"
sha256sum "$DEST/libproot.so" "$DEST/libtalloc.so"
echo
echo "Now build:  ./gradlew assembleDebug"
