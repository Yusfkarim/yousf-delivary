#!/usr/bin/env bash
#
# Installs an Android build of `proot` (+ its shared libs) into the app as native
# libraries.
#
# Why: Android 10+ forbids executing binaries that live in writable app storage,
# but it happily executes files inside the APK's native library directory. So we
# ship proot as jniLibs/<abi>/libproot.so and exec it from nativeLibraryDir.
#
# Requirements on the build machine / runner:
#   curl ar patchelf xz tar   (Debian/Ubuntu: sudo apt install curl binutils patchelf xz-utils)
#
# Usage:
#   ./tools/fetch-proot.sh              # arm64-v8a (default, 99% of phones)
#   ./tools/fetch-proot.sh armeabi-v7a  # older 32-bit devices
#
# Overrides if Termux ever rotates the pool layout:
#   TERMUX_REPO=… TERMUX_DIST=… PROOT_DEB_URL=… TALLOC_DEB_URL=… ./tools/fetch-proot.sh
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
REPO="${TERMUX_REPO:-https://packages.termux.dev/apt/termux-main}"
DIST="${TERMUX_DIST:-stable}"
INDEX="$REPO/dists/$DIST/main/binary-$ARCH/Packages.xz"

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "missing '$1' — install it ($2)" >&2; exit 1; }
}
need curl curl
need ar binutils
need patchelf patchelf
need xz xz-utils
need tar tar

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# Deb path inside the repo, taken from the signed package index (robust), with a
# fallback to the pool directory listing (works when the index is unreachable).
pool_path() {
  local pkg="$1" path
  path="$(curl -fsSL --retry 2 --max-time 60 "$INDEX" 2>/dev/null | xz -dc 2>/dev/null | awk -v want="$pkg" '
    /^Package:[[:space:]]/ { cur = $2 }
    cur == want && /^Filename:[[:space:]]/ { print $2; exit }' || true)"
  if [ -z "$path" ]; then
    echo "  (index lookup failed for $pkg — falling back to the pool listing)" >&2
    path="$(curl -fsSL --retry 2 --max-time 60 "$REPO/pool/main/${pkg:0:1}/$pkg/" 2>/dev/null \
      | grep -oE "${pkg}_[^\"']*_${ARCH}\.deb" | sort -u | tail -n 1 || true)"
    [ -n "$path" ] && path="pool/main/${pkg:0:1}/$pkg/$path"
  fi
  printf '%s' "$path"
}

fetch_and_unpack() {
  local url="$1" name="$2"
  echo "› $name: $url"
  curl -fsSL --retry 3 -o "$WORK/$name.deb" "$url"
  mkdir -p "$WORK/$name"
  ( cd "$WORK/$name" && ar x "../$name.deb" )
  local data
  data="$(ls "$WORK/$name"/data.tar.* 2>/dev/null | head -n 1 || true)"
  [ -n "$data" ] || { echo "no data.tar.* inside $name.deb" >&2; exit 1; }
  tar -xf "$data" -C "$WORK/$name"
}

url_for() {
  case "$1" in
    http*) printf '%s' "$1" ;;
    *)     printf '%s/%s' "$REPO" "$1" ;;
  esac
}

PROOT_SRC="${PROOT_DEB_URL:-$(pool_path proot)}"
TALLOC_SRC="${TALLOC_DEB_URL:-$(pool_path libtalloc)}"
SHMEM_SRC="${SHMEM_DEB_URL:-$(pool_path libandroid-shmem)}"

[ -n "$PROOT_SRC" ] || { echo "could not locate the proot package" >&2; exit 1; }
[ -n "$TALLOC_SRC" ] || { echo "could not locate libtalloc" >&2; exit 1; }

fetch_and_unpack "$(url_for "$PROOT_SRC")" proot
fetch_and_unpack "$(url_for "$TALLOC_SRC")" talloc
if [ -n "$SHMEM_SRC" ]; then
  fetch_and_unpack "$(url_for "$SHMEM_SRC")" shmem || true
fi

mkdir -p "$DEST"

PROOT_BIN="$(find "$WORK/proot" -type f -path '*bin/proot' | head -n 1)"
[ -n "$PROOT_BIN" ] || { echo "proot binary not found inside the deb" >&2; exit 1; }
cp "$PROOT_BIN" "$DEST/libproot.so"

copy_lib() { # $1 = pattern, $2 = destination name
  local src
  src="$(find "$WORK" -name "$1" -type f | head -n 1 || true)"
  if [ -n "$src" ]; then cp "$src" "$DEST/$2"; echo "› $2 ← $(basename "$src")"; fi
}
copy_lib 'libtalloc.so*' libtalloc.so
copy_lib 'libandroid-shmem.so*' libandroid-shmem.so

# The APK can only ship files named lib*.so, so rewrite every "libX.so.N" NEEDED
# entry of proot to the shipped "libX.so".
echo "› proot NEEDED before: $(patchelf --print-needed "$DEST/libproot.so" | tr '\n' ' ')"
while read -r needed; do
  [ -n "$needed" ] || continue
  base="$(printf '%s' "$needed" | sed -E 's/\.so(\.[0-9]+)+$/.so/')"
  if [ "$base" != "$needed" ] && [ -f "$DEST/$base" ]; then
    patchelf --replace-needed "$needed" "$base" "$DEST/libproot.so"
    echo "  rewired $needed → $base"
  fi
done < <(patchelf --print-needed "$DEST/libproot.so")
echo "› proot NEEDED after:  $(patchelf --print-needed "$DEST/libproot.so" | tr '\n' ' ')"

chmod 755 "$DEST"/lib*.so

echo
echo "✓ installed into app/src/main/jniLibs/$ABI:"
ls -l "$DEST"
echo
echo "sha256:"
sha256sum "$DEST"/lib*.so
echo
echo "Now build:  ./gradlew assembleDebug"
