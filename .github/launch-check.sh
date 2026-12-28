#!/usr/bin/env bash
# Installs an APK on the running emulator, opens the app and fails if it crashes or closes.
# R8 can break code in ways that build cleanly and only show up when the app runs.
set -euo pipefail

apk=$1
package=com.example.ftmstreadmill

adb install -r "$apk"
adb logcat -b all -c || true
adb shell am start -W -n "$package/.MainActivity"
sleep 15

crashes=$(adb logcat -b crash -d | tr -d '\r')
pid=$(adb shell pidof "$package" | tr -d '\r' || true)
resumed=$(adb shell dumpsys activity activities | grep -E 'ResumedActivity.*'"$package" || true)

if grep -q "$package" <<<"$crashes" || [[ -z $pid || -z $resumed ]]; then
  echo "::error::The app crashed or closed after opening."
  echo "$crashes"
  exit 1
fi
echo "The app opened and stayed open."
