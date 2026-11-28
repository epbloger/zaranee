#!/usr/bin/env bash
set -euo pipefail
api="${1:?API level required}"
out="app/build/reports/device-diagnostics/api-$api"
mkdir -p "$out"
stage=device
trap 'status=$?; if ((status != 0)); then echo "::error::API $api failed at $stage (exit $status)"; adb logcat -d -t 5000 > "$out/failure-logcat.txt" || true; adb exec-out screencap -p > "$out/failure-screen.png" || true; fi' EXIT
actual="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
printf 'Requested API: %s\nActual API: %s\n' "$api" "$actual" > "$out/device.txt"
test "$actual" = "$api"
adb shell wm size >> "$out/device.txt"
adb shell wm density >> "$out/device.txt"
adb shell settings get system font_scale >> "$out/device.txt"
stage=instrumentation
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
if [[ -d app/build/outputs/connected_android_test_additional_output ]]; then
  cp -a app/build/outputs/connected_android_test_additional_output "$out/additional-test-output"
fi
adb logcat -d -t 5000 > "$out/logcat.txt" || true
if [[ "$status" -ne 0 ]]; then exit "$status"; fi
# Connected tests can uninstall the tested APK. Reinstall the exact build before launch.
package=ru.epbloger.zaranee
apk=app/build/outputs/apk/debug/app-debug.apk
stage=install
test -s "$apk"
sha256sum "$apk" | tee "$out/apk-sha256.txt"
adb install -r "$apk" 2>&1 | tee "$out/install.txt"
grep -qx 'Success' <(tr -d '\r' < "$out/install.txt")
adb shell pm path "$package" | tee "$out/package.txt"
grep -q '^package:' "$out/package.txt"
stage=launch
# Fresh emulator state only, after all database/instrumentation tests have completed.
if (( api >= 33 )); then
  adb shell pm clear "$package" | tr -d '\r' | grep -qx Success
fi
adb shell am force-stop "$package"
adb shell am start -W -n "$package/.MainActivity" 2>&1 | tee "$out/launch.txt"
grep -q '^Status: ok' "$out/launch.txt"
if grep -qiE 'Error:|Exception|Error type' "$out/launch.txt"; then exit 1; fi
if (( api >= 33 )); then
  stage=first-notification-permission
  coords=""
  for attempt in $(seq 1 12); do
    if adb shell uiautomator dump /sdcard/zaranee-permission.xml >/dev/null 2>&1 && adb exec-out cat /sdcard/zaranee-permission.xml > "$out/permission-window.xml"; then
      if coords="$(python3 - "$out/permission-window.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    if node.attrib.get("resource-id","").endswith("/permission_allow_button"):
        x1,y1,x2,y2=map(int,re.findall(r"\d+",node.attrib["bounds"]))
        print((x1+x2)//2,(y1+y2)//2)
        sys.exit(0)
sys.exit(1)
PY
)"; then break; fi
    fi
    sleep 1
  done
  test -n "$coords"
  adb exec-out screencap -p > "$out/permission-screen.png"
  read -r x y <<< "$coords"
  adb shell input tap "$x" "$y"
  for attempt in $(seq 1 10); do
    adb shell dumpsys package "$package" > "$out/notification-permission.txt"
    if grep -q 'android.permission.POST_NOTIFICATIONS: granted=true' "$out/notification-permission.txt"; then break; fi
    sleep 1
  done
  grep -q 'android.permission.POST_NOTIFICATIONS: granted=true' "$out/notification-permission.txt"
fi
stage=stability
adb shell pidof "$package" | tr -d '\r' > "$out/pid.txt"
test -s "$out/pid.txt"
sleep 3
adb shell pidof "$package" | tr -d '\r' > "$out/pid-after.txt"
cmp "$out/pid.txt" "$out/pid-after.txt"
stage=screenshot
adb exec-out screencap -p > "$out/launch-screen.png"
python3 - "$out/launch-screen.png" <<'PY'
import struct, sys, zlib
with open(sys.argv[1], 'rb') as f:
    data = f.read()
assert data[:8] == b'\x89PNG\r\n\x1a\n', 'Invalid PNG signature'
pos = 8
seen = []
while pos + 12 <= len(data):
    size, kind = struct.unpack_from('>I4s', data, pos)
    end = pos + 12 + size
    assert end <= len(data), 'Truncated PNG'
    assert zlib.crc32(data[pos+4:end-4]) == struct.unpack_from('>I', data, end-4)[0], 'Invalid PNG CRC'
    if kind == b'IHDR':
        assert size == 13 and all(struct.unpack_from('>II', data, pos+8)), 'Invalid image dimensions'
    seen.append(kind)
    pos = end
    if kind == b'IEND': break
assert seen and seen[0] == b'IHDR' and b'IDAT' in seen and seen[-1] == b'IEND' and pos == len(data), 'Incomplete PNG'
PY
printf 'API %s: instrumentation, install, launch and screenshot passed\n' "$api"
