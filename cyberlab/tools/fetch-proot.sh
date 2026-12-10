#!/usr/bin/env bash
#
# Installs an Android build of `proot` (+ its shared libraries) into the app as
# native libraries.
#
# Why: Android 10+ forbids executing binaries that live in writable app storage,
# but it happily executes files inside the APK's native library directory. So we
# ship proot as jniLibs/<abi>/libproot.so and exec it from nativeLibraryDir.
#
# Requirements: curl ar patchelf xz tar gzip
#   sudo apt install curl binutils patchelf xz-utils
#
# Usage:
#   ./tools/fetch-proot.sh              # arm64-v8a (default, 99% of phones)
#   ./tools/fetch-proot.sh armeabi-v7a  # older 32-bit devices
#
# Overrides:
#   TERMUX_BASE=https://…/termux-main      # repository root (tried first)
#   PROOT_DEB_URL=… TALLOC_DEB_URL=…       # exact .deb URLs, skip discovery
#
# Every probe prints its HTTP status, so a failing CI log says exactly which host
# and which index file were unavailable.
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
DIST="${TERMUX_DIST:-stable}"

BASES=()
[ -n "${TERMUX_BASE:-}" ] && BASES+=("$TERMUX_BASE")
BASES+=(
  "https://packages-cf.termux.dev/apt/termux-main"
  "https://packages.termux.dev/apt/termux-main"
  "https://mirror.mwt.me/termux/main"
)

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

http_code() { curl -sS -o /dev/null -w '%{http_code}' --max-time 30 "$1" 2>/dev/null || echo 000; }

# ---------------------------------------------------------------------------
# 1. Grab a package index (whichever host/compression answers first)
# ---------------------------------------------------------------------------
INDEX_FILE="$WORK/Packages"
BASE_USED=""

fetch_index() {
  local base dist file url code
  for base in "${BASES[@]}"; do
    for dist in "$DIST" stable; do
      for file in Packages.xz Packages.gz Packages; do
        url="$base/dists/$dist/main/binary-$ARCH/$file"
        code="$(http_code "$url")"
        echo "  · index probe [$code] $url"
        if [ "$code" = "200" ]; then
          case "$file" in
            *.xz) curl -fsSL --max-time 120 "$url" | xz -dc > "$INDEX_FILE" || true ;;
            *.gz) curl -fsSL --max-time 120 "$url" | gzip -dc > "$INDEX_FILE" || true ;;
            *)    curl -fsSL --max-time 120 "$url" > "$INDEX_FILE" || true ;;
          esac
          if [ -s "$INDEX_FILE" ]; then
            BASE_USED="$base"
            echo "  ✓ index: $base ($file, $(wc -c < "$INDEX_FILE") bytes)"
            return 0
          fi
        fi
      done
    done
  done
  return 1
}

# Filename (repo-relative) of a package from the index
index_path() {
  awk -v want="$1" '
    /^Package:[[:space:]]/ { cur = $2 }
    cur == want && /^Filename:[[:space:]]/ { print $2; exit }
  ' "$INDEX_FILE" 2>/dev/null
}

# Last-resort: guess from the pool directory listing
pool_path() {
  local base pkg="$1" letter="${1:0:1}" found
  for base in "${BASES[@]}"; do
    found="$(curl -fsSL --max-time 30 "$base/pool/main/$letter/$pkg/" 2>/dev/null \
      | grep -oE "${pkg}_[^\"'<>]*_${ARCH}\.deb" | sort -u | tail -n 1 || true)"
    if [ -n "$found" ]; then
      printf '%s/%s' "$base" "pool/main/$letter/$pkg/$found"
      return 0
    fi
  done
  return 1
}

HAVE_INDEX=0
if fetch_index; then HAVE_INDEX=1; fi

resolve() { # $1 = package → prints a full URL
  local pkg="$1" rel
  if [ "$HAVE_INDEX" = "1" ]; then
    rel="$(index_path "$pkg")"
    if [ -n "$rel" ]; then printf '%s/%s' "$BASE_USED" "$rel"; return 0; fi
  fi
  pool_path "$pkg"
}

fetch_and_unpack() {
  local url="$1" name="$2"
  echo "› $name: $url"
  curl -fsSL --retry 3 --max-time 300 -o "$WORK/$name.deb" "$url"
  mkdir -p "$WORK/$name"
  ( cd "$WORK/$name" && ar x "../$name.deb" )
  local data
  data="$(ls "$WORK/$name"/data.tar.* 2>/dev/null | head -n 1 || true)"
  [ -n "$data" ] || { echo "no data.tar.* inside $name.deb" >&2; exit 1; }
  tar -xf "$data" -C "$WORK/$name"
}

PROOT_URL="${PROOT_DEB_URL:-$(resolve proot || true)}"
TALLOC_URL="${TALLOC_DEB_URL:-$(resolve libtalloc || true)}"
SHMEM_URL="${SHMEM_DEB_URL:-$(resolve libandroid-shmem || true)}"

if [ -z "$PROOT_URL" ] || [ -z "$TALLOC_URL" ]; then
  cat >&2 <<'EOF'
✗ could not locate the proot / libtalloc packages on any Termux mirror.

  Fix without touching the script — pass the exact .deb URLs:

    PROOT_DEB_URL=https://…/proot_5.1.107-1_aarch64.deb \
    TALLOC_DEB_URL=https://…/libtalloc_2.4.2_aarch64.deb \
    ./tools/fetch-proot.sh arm64-v8a

  Where to get them: open the mirror in a browser, follow
  pool/main/p/proot/ and pool/main/libtalloc/, copy the *_arm64.deb link.
  Or set TERMUX_BASE=https://<mirror>/apt/termux-main to try a different mirror.
EOF
  exit 1
fi

fetch_and_unpack "$PROOT_URL" proot
fetch_and_unpack "$TALLOC_URL" talloc
if [ -n "$SHMEM_URL" ]; then fetch_and_unpack "$SHMEM_URL" shmem || true; fi

mkdir -p "$DEST"

PROOT_BIN="$(find "$WORK/proot" -type f -path '*bin/proot' | head -n 1)"
[ -n "$PROOT_BIN" ] || { echo "proot binary not found inside the deb" >&2; exit 1; }
cp "$PROOT_BIN" "$DEST/libproot.so"

copy_lib() { # $1 = glob, $2 = destination name
  local src
  src="$(find "$WORK" -name "$1" -type f | head -n 1 || true)"
  if [ -n "$src" ]; then cp "$src" "$DEST/$2"; echo "› $2 ← $(basename "$src")"; fi
}
copy_lib 'libtalloc.so*' libtalloc.so
copy_lib 'libandroid-shmem.so*' libandroid-shmem.so

# Android only ships lib*.so, so rewrite every "libX.so.N" NEEDED entry of proot.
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
sha256sum "$DEST"/lib*.so
echo
echo "Now build:  ./gradlew assembleDebug"
