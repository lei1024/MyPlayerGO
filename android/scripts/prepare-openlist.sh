#!/usr/bin/env bash
# Unmodified official OpenList Android executable, packaged as a native library
# so Android extracts it to the app's read-only, executable nativeLibraryDir.
set -euo pipefail
cd "$(dirname "$0")/.."
version=v4.2.10
asset=openlist-android-arm64.tar.gz
checksum=6ffd22d4628f1f85aab09586dac83a57c905e95407e0f552207b48c5cd5126e7
cache="${MPG_OPENLIST_CACHE:-$HOME/.cache/myplayergo-openlist}"
mkdir -p "$cache" app/src/main/jniLibs/arm64-v8a app/src/main/assets
if [[ ! -s "$cache/$asset" ]]; then
  gh release download "$version" -R OpenListTeam/OpenList -p "$asset" -D "$cache"
fi
echo "$checksum  $cache/$asset" | shasum -a 256 -c -
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
tar -xzf "$cache/$asset" -C "$tmp" openlist
install -m 755 "$tmp/openlist" app/src/main/jniLibs/arm64-v8a/libopenlist.so
curl -fsSL "https://raw.githubusercontent.com/OpenListTeam/OpenList/$version/LICENSE" -o app/src/main/assets/OPENLIST-LICENSE
