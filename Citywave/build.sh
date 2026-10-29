#!/bin/sh
# Reproducible build for Citywave.
# Usage: ANDROID_HOME=/path/to/sdk GRADLE=/path/to/gradle ./build.sh [assembleDebug|assembleRelease]
set -e
TASK="${1:-assembleRelease}"
: "${ANDROID_HOME:?set ANDROID_HOME to your Android SDK}"
GRADLE="${GRADLE:-gradle}"
cd "$(dirname "$0")"
ANDROID_SDK_ROOT="$ANDROID_HOME" "$GRADLE" --no-daemon "$TASK"
