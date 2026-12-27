#!/bin/bash
# Builds hev-socks5-tunnel as the JNI library libhev-socks5-tunnel.so for every ABI the app ships.
# The JNI class path is fixed at build time: it must name kenzo.xbt.masque.core.TProxyService.
set -o errexit
set -o pipefail
set -o nounset

__dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
HEV_SRC="${HEV_SRC:-$__dir/../hev-src}"
OUT_DIR="$__dir/../libs-hev"

if [[ ! -d "${NDK_HOME:-}" ]]; then
  echo "Android NDK: NDK_HOME not found. please set env \$NDK_HOME"
  exit 1
fi
if [[ ! -f "$HEV_SRC/Android.mk" ]]; then
  echo "hev-socks5-tunnel sources not found at $HEV_SRC"
  echo "set HEV_SRC to a recursive checkout of heiher/hev-socks5-tunnel"
  exit 1
fi

TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT

mkdir -p "$TMPDIR/jni"
ln -s "$(cd "$HEV_SRC" && pwd)" "$TMPDIR/jni/hev-socks5-tunnel"
echo 'include $(call all-subdir-makefiles)' > "$TMPDIR/jni/Android.mk"

pushd "$TMPDIR" >/dev/null
"$NDK_HOME/ndk-build" \
  NDK_PROJECT_PATH=. \
  APP_BUILD_SCRIPT=jni/Android.mk \
  "APP_ABI=armeabi-v7a arm64-v8a x86 x86_64" \
  APP_PLATFORM=android-29 \
  NDK_LIBS_OUT="$TMPDIR/libs" \
  NDK_OUT="$TMPDIR/obj" \
  "APP_CFLAGS=-O3 -DPKGNAME=kenzo/xbt/masque/core -DCLSNAME=TProxyService" \
  "APP_LDFLAGS=-Wl,--build-id=none -Wl,--hash-style=gnu -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384"
popd >/dev/null

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"
cp -r "$TMPDIR/libs/." "$OUT_DIR/"
echo "[hev] staged:"
ls -la "$OUT_DIR"/*/libhev-socks5-tunnel.so
