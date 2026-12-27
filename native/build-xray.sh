#!/usr/bin/env bash
set -euo pipefail

: "${ANDROID_HOME:?ANDROID_HOME is required}"
: "${NDK_HOME:?NDK_HOME is required}"
: "${GOMOBILE_VERSION:?GOMOBILE_VERSION is required}"

export PATH="$(go env GOPATH)/bin:$PATH"
go install "golang.org/x/mobile/cmd/gomobile@${GOMOBILE_VERSION}"
gomobile init

mkdir -p libs-xray
(
  cd xray-src
  gomobile bind -v -androidapi 29 -trimpath \
    -ldflags='-s -w -buildid= -checklinkname=0' \
    -o "$GITHUB_WORKSPACE/libs-xray/libv2ray.aar" ./
)
test -s libs-xray/libv2ray.aar
unzip -t libs-xray/libv2ray.aar >/dev/null
for abi in armeabi-v7a arm64-v8a x86 x86_64; do
  unzip -Z1 libs-xray/libv2ray.aar | grep -E "^jni/$abi/libgojni.so$" >/dev/null || {
    echo "::error::Xray AAR does not contain libgojni.so for $abi"
    exit 1
  }
done
