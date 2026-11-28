#!/usr/bin/env bash
# Build the signed Google Play bundle (.aab) with your upload key.
# Usage: scripts/build-play-bundle.sh [versionName] [versionCode]     e.g. 1.0.1 11
# Reads the key from ~/PocketNotch-signing/ (made once; back it up, never commit it).
set -euo pipefail
cd "$(dirname "$0")/.."
NAME="${1:-1.0.0}"
CODE="${2:-10}"
KEYDIR="${POCKETNOTCH_KEYDIR:-$HOME/PocketNotch-signing}"
PW="$(grep '^Password' "$KEYDIR/KEEP-THIS-SAFE.txt" | awk '{print $3}')"
export POCKETNOTCH_KEYSTORE="$KEYDIR/upload-key.jks"
export POCKETNOTCH_KEYSTORE_PASSWORD="$PW" POCKETNOTCH_KEY_PASSWORD="$PW" POCKETNOTCH_KEY_ALIAS=upload
export POCKETNOTCH_VERSION_NAME="$NAME" POCKETNOTCH_VERSION_CODE="$CODE"
./gradlew bundleRelease --no-configuration-cache
mkdir -p release
cp app/build/outputs/bundle/release/app-release.aab "release/PocketNotch-$NAME.aab"
echo "Built release/PocketNotch-$NAME.aab (version $NAME, code $CODE)"
