#!/bin/sh
set -eu

app_id="${FORPROMPT_APP_ID:-com.aistudio.forgestudio.kvrpzx}"
debug_apk="${FORPROMPT_DEBUG_APK:-app/build/outputs/apk/debug/app-debug.apk}"

if ! command -v adb >/dev/null 2>&1; then
  echo "adb is required to verify the Android application package." >&2
  exit 127
fi

is_app_installed() {
  adb shell pm path "$app_id" 2>/dev/null | grep -q '^package:'
}

if ! is_app_installed; then
  if [ ! -f "$debug_apk" ]; then
    echo "Debug APK not found at $debug_apk; cannot install $app_id." >&2
    exit 1
  fi
  adb install -r "$debug_apk"
fi

if ! is_app_installed; then
  echo "Application package $app_id is not installed after the guarded install." >&2
  exit 1
fi
