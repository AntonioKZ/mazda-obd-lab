#!/usr/bin/env bash
# Run from project root after :app:assembleRelease. Keep signing material outside Git.
set -euo pipefail
: "${ANDROID_HOME:?}" "${RC_KEYSTORE:?}" "${RC_PASSWORD_FILE:?}"
tools="$ANDROID_HOME/build-tools/35.0.0"
input=app/build/outputs/apk/release/app-release-unsigned.apk
output=${1:?Specify the destination APK}
"$tools/zipalign" -c 4 "$input"
"$tools/apksigner" sign --ks "$RC_KEYSTORE" --ks-pass "file:$RC_PASSWORD_FILE" --out "$output" "$input"
"$tools/apksigner" verify --verbose --print-certs "$output"
"$tools/aapt" dump badging "$output" > "$output.info"
grep -E '^(package:|sdkVersion:|targetSdkVersion:|uses-permission:|launchable-activity:)' "$output.info"
if grep -Eq 'android.permission.INTERNET|application-debuggable' "$output.info"; then
    echo "Unexpected network permission or debuggable build" >&2
    exit 1
fi
sha256sum "$output"
