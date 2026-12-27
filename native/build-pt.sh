#!/usr/bin/env bash
set -euo pipefail

__dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
AETHER_SRC="${AETHER_SRC:-$__dir/../aether-src}"
BUILD_SCRIPT="$AETHER_SRC/pt-build.sh"
OUT_DIR="$__dir/../libs-pt"
ABIS="${AETHER_ABIS:-armeabi-v7a arm64-v8a x86 x86_64}"
API_LEVEL="${ANDROID_API_LEVEL:-29}"

: "${NDK_HOME:?NDK_HOME is required}"
command -v go >/dev/null 2>&1 || { echo "Go is required" >&2; exit 1; }
[[ -f "$BUILD_SCRIPT" ]] || { echo "Aether PT build script not found: $BUILD_SCRIPT" >&2; exit 1; }

case "$(uname -s)" in
  Darwin) HOST_TAG_CANDIDATES="darwin-arm64 darwin-x86_64" ;;
  *) HOST_TAG_CANDIDATES="linux-x86_64 linux-arm64" ;;
esac

TOOLCHAIN=""
for candidate in $HOST_TAG_CANDIDATES; do
  if [[ -d "$NDK_HOME/toolchains/llvm/prebuilt/$candidate/bin" ]]; then
    TOOLCHAIN="$NDK_HOME/toolchains/llvm/prebuilt/$candidate/bin"
    break
  fi
done
[[ -n "$TOOLCHAIN" ]] || { echo "No NDK LLVM toolchain found under $NDK_HOME" >&2; exit 1; }

goarch_for() {
  case "$1" in
    armeabi-v7a) echo "arm" ;;
    arm64-v8a) echo "arm64" ;;
    x86) echo "386" ;;
    x86_64) echo "amd64" ;;
    *) echo "Unsupported ABI: $1" >&2; exit 1 ;;
  esac
}

goarm_for() {
  case "$1" in
    armeabi-v7a) echo "7" ;;
    *) echo "" ;;
  esac
}

clang_for() {
  case "$1" in
    armeabi-v7a) echo "armv7a-linux-androideabi$API_LEVEL" ;;
    arm64-v8a) echo "aarch64-linux-android$API_LEVEL" ;;
    x86) echo "i686-linux-android$API_LEVEL" ;;
    x86_64) echo "x86_64-linux-android$API_LEVEL" ;;
    *) echo "Unsupported ABI: $1" >&2; exit 1 ;;
  esac
}

expected_machine() {
  case "$1" in
    armeabi-v7a) echo "ARM" ;;
    arm64-v8a) echo "aarch64" ;;
    x86) echo "i386" ;;
    x86_64) echo "x86-64" ;;
  esac
}

validate_binary() {
  local abi="$1" binary="$OUT_DIR/$abi/liblyrebird.so" description
  [[ -s "$binary" ]] || return 1
  description="$(file -b "$binary")"
  grep -Fi "$(expected_machine "$abi")" <<< "$description" >/dev/null
}

mkdir -p "$OUT_DIR"
for abi in $ABIS; do
  if validate_binary "$abi"; then
    echo "[pt] cache output valid for $abi; skipping"
    continue
  fi

  goarch="$(goarch_for "$abi")"
  goarm="$(goarm_for "$abi")"
  clang_target="$(clang_for "$abi")"
  compiler="$TOOLCHAIN/$clang_target-clang"
  [[ -x "$compiler" ]] || { echo "NDK compiler not found: $compiler" >&2; exit 1; }

  stage="$(mktemp -d)"
  trap 'rm -rf "$stage"' EXIT
  echo "[pt] building Android Lyrebird for $abi (GOARCH=$goarch, API=$API_LEVEL)"
  if [[ "$goarch" == "386" ]]; then
    CC="$compiler" GO386=sse2 bash "$BUILD_SCRIPT" android "$goarch" "$stage" "$goarm"
  else
    CC="$compiler" bash "$BUILD_SCRIPT" android "$goarch" "$stage" "$goarm"
  fi

  produced="$stage/lyrebird"
  [[ -s "$produced" ]] || { echo "Lyrebird output missing for $abi" >&2; exit 1; }
  description="$(file -b "$produced")"
  grep -Fi "$(expected_machine "$abi")" <<< "$description" >/dev/null || {
    echo "Unexpected Lyrebird architecture for $abi: $description" >&2
    exit 1
  }
  mkdir -p "$OUT_DIR/$abi"
  install -m 0755 "$produced" "$OUT_DIR/$abi/liblyrebird.so"
  rm -rf "$stage"
  trap - EXIT
done

for abi in $ABIS; do
  validate_binary "$abi" || { echo "Invalid Lyrebird binary for $abi" >&2; exit 1; }
  ls -lh "$OUT_DIR/$abi/liblyrebird.so"
done
