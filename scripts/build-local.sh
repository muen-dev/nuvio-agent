#!/usr/bin/env bash
# Build Nuvio Agent and (optionally) install it over adb.
#
#   scripts/build-local.sh                 release APKs (arm64-v8a, armeabi-v7a, universal)
#   scripts/build-local.sh fast            same APKs, skips the release lint check (for quick iteration)
#   scripts/build-local.sh install SERIAL  build, then install the right APK on that device
#                                          e.g. emulator-5554, or 192.168.x.y:5555 for a TV
#
# Requirements: JDK 17, Android SDK 36 + NDK 29.0.14206865 + CMake 3.22.1, Go on PATH
# (the build pins Go 1.27.3 through GOTOOLCHAIN and downloads it if needed).
#
# The native VPN code (CMake/OpenVPN) cannot build from a path that contains a space.
# If this checkout lives under one, the script copies the tree to a space-free folder
# ($BUILD_DIR, default ~/nuvio-build) and builds there.
set -euo pipefail

SRC="$(cd "$(dirname "$0")/.." && pwd)"
MODE="${1:-release}"
SERIAL="${2:-}"

if [[ "$SRC" == *" "* ]]; then
  BUILD="${BUILD_DIR:-$HOME/nuvio-build}"
  echo "checkout path has a space; building in $BUILD"
  mkdir -p "$BUILD"
  rsync -a --delete \
    --exclude '.gradle/' --exclude 'build/' --exclude '.cxx/' --exclude '.idea/' \
    "$SRC/" "$BUILD/"
else
  BUILD="$SRC"
fi

[ -f "$BUILD/local.properties" ] || {
  echo "no local.properties: copy local.example.properties to local.properties and set sdk.dir"; exit 1; }

FLAGS=(-PagentNoMinify=true)
[ "$MODE" = "fast" ] && FLAGS+=(-x lintVitalFullRelease --configuration-cache)

cd "$BUILD"
./gradlew :app:assembleFullRelease "${FLAGS[@]}"
OUT="$BUILD/app/build/outputs/apk/full/release"
ls -1 "$OUT"/*.apk

if [ "$MODE" = "install" ]; then
  [ -n "$SERIAL" ] || { echo "usage: $0 install SERIAL"; exit 1; }
  ABI="$(adb -s "$SERIAL" shell getprop ro.product.cpu.abi | tr -d '\r')"
  case "$ABI" in
    arm64-v8a)   APK="$OUT/app-full-arm64-v8a-release.apk" ;;
    armeabi-v7a) APK="$OUT/app-full-armeabi-v7a-release.apk" ;;
    *)           APK="$OUT/app-full-universal-release.apk" ;;
  esac
  echo "device ABI $ABI -> $(basename "$APK")"
  adb -s "$SERIAL" install -r "$APK"
fi
