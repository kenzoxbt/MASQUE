#!/bin/bash
set -o errexit
set -o pipefail
set -o nounset

__dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
AETHER_SRC="${AETHER_SRC:-$__dir/../aether-src}"
BUILD_SCRIPT="$AETHER_SRC/psiphon-build.sh"

if ! command -v go >/dev/null 2>&1; then
  echo "Go: go not found. install the Go toolchain" >&2
  exit 1
fi

if [[ ! -f "$BUILD_SCRIPT" ]]; then
  echo "Aether Psiphon build script not found: $BUILD_SCRIPT" >&2
  exit 1
fi

ABIS="armeabi-v7a arm64-v8a x86 x86_64"

goarch_for() {
  case "$1" in
    armeabi-v7a) echo "arm" ;;
    arm64-v8a) echo "arm64" ;;
    x86) echo "386" ;;
    x86_64) echo "amd64" ;;
    *) echo "unsupported ABI: $1" >&2; exit 1 ;;
  esac
}

goarm_for() {
  case "$1" in
    armeabi-v7a) echo "7" ;;
    *) echo "" ;;
  esac
}

OUT_DIR="$__dir/../libs-psiphon"
mkdir -p "$OUT_DIR"

for abi in $ABIS; do
  goarch="$(goarch_for "$abi")"
  goarm="$(goarm_for "$abi")"
  stage="$(mktemp -d)"
  trap 'rm -rf "$stage"' EXIT

  echo "[psiphon] building for $abi (linux/$goarch${goarm:+ v$goarm})"
  bash "$BUILD_SCRIPT" linux "$goarch" "$stage" "$goarm"

  produced="$stage/psiphon-tunnel-core"
  if [[ ! -f "$produced" ]]; then
    echo "Psiphon client missing for $abi: $produced" >&2
    exit 1
  fi

  mkdir -p "$OUT_DIR/$abi"
  install -m 0755 "$produced" "$OUT_DIR/$abi/libpsiphon-tunnel-core.so"
  rm -rf "$stage"
  trap - EXIT
done

echo "[psiphon] staged:"
for abi in $ABIS; do
  ls -la "$OUT_DIR/$abi/libpsiphon-tunnel-core.so"
done
