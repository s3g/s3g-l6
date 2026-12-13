#!/bin/zsh
set -euo pipefail

APP_DIR="${0:A:h:h}"
APK="$APP_DIR/build/s3g-l6-controller.apk"
if [[ ! -f "$APK" ]]; then
    print -u2 "Build the APK first: ./scripts/build.sh"
    exit 1
fi

args=(install --no-streaming -r "$APK")
if [[ -n "${ANDROID_SERIAL:-}" ]]; then
    args=(-s "$ANDROID_SERIAL" "${args[@]}")
fi
adb "${args[@]}"
