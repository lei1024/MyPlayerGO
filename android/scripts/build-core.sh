#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
ndk="${ANDROID_NDK_HOME:-$sdk/ndk/28.2.13676358}"
host=darwin-x86_64
[[ "$(uname -s)" == Linux ]] && host=linux-x86_64
export GOOS=android GOARCH=arm64 CGO_ENABLED=1
export CC="$ndk/toolchains/llvm/prebuilt/$host/bin/aarch64-linux-android26-clang"
mkdir -p app/src/main/jniLibs/arm64-v8a
cd backend
go build -trimpath -ldflags="-s -w -extldflags=-Wl,-z,max-page-size=16384" -buildmode=c-shared -o ../app/src/main/jniLibs/arm64-v8a/libmpgcore.so .
rm -f ../app/src/main/jniLibs/arm64-v8a/libmpgcore.h
