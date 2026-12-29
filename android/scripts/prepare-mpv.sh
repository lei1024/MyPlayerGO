#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
version=2026-09-17
asset=app-default-arm64-v8a-release.apk
cache="${MPG_DEP_DIR:-$HOME/.cache/myplayergo-android}"
mkdir -p "$cache" app/src/main/jniLibs/arm64-v8a
if [[ ! -s "$cache/$asset" ]]; then
  gh release download "$version" -R mpv-android/mpv-android -p "$asset" -D "$cache"
fi
echo "0b0e0a534dd6b8d2b117f06952e0600064ad97702e48bff02543e3e32107803d  $cache/$asset" | shasum -a 256 -c -
unzip -jo "$cache/$asset" 'lib/arm64-v8a/*.so' -d app/src/main/jniLibs/arm64-v8a

mkdir -p app/src/main/assets
unzip -p "$cache/$asset" assets/cacert.pem > app/src/main/assets/cacert.pem
