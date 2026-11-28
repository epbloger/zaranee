#!/usr/bin/env bash
set -euo pipefail
api="${1:?API level required}"
out="app/build/reports/device-diagnostics/api-$api"
mkdir -p "$out"
actual="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
printf 'Requested API: %s\nActual API: %s\n' "$api" "$actual" > "$out/device.txt"
test "$actual" = "$api"
adb shell wm size >> "$out/device.txt"
adb shell wm density >> "$out/device.txt"
adb shell settings get system font_scale >> "$out/device.txt"
set +e
./gradlew --no-daemon :app:connectedDebugAndroidTest
status=$?
set -e
if [[ -d app/build/outputs/androidTest-results/connected ]]; then
  cp -a app/build/outputs/androidTest-results/connected "$out/test-results"
fi
if [[ -d app/build/reports/androidTests/connected ]]; then
  cp -a app/build/reports/androidTests/connected "$out/test-report"
fi
adb logcat -d -t 5000 > "$out/logcat.txt" || true
if [[ "$status" -ne 0 ]]; then
  adb exec-out screencap -p > "$out/failure-screen.png" || true
  exit "$status"
fi
# Smoke launch the actual app, not just the Compose test host.
adb shell am force-stop ru.epbloger.zaranee
adb shell am start -W -n ru.epbloger.zaranee/.MainActivity > "$out/launch.txt"
grep -q 'Status: ok' "$out/launch.txt"
adb shell pidof ru.epbloger.zaranee > "$out/pid.txt"
adb exec-out screencap -p > "$out/launch-screen.png"
test -s "$out/launch-screen.png"
