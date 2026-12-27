#!/usr/bin/env bash
set -euo pipefail

APP_ID="com.leonidshutov.purga.app"
MAIN_ACTIVITY="${APP_ID}/com.leonidshutov.purga.MainActivity"

echo "0. Install debug APK and grant notification permission"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant "${APP_ID}" android.permission.POST_NOTIFICATIONS || true

echo "1. Verify zero INTERNET permission in installed package"
if adb shell dumpsys package "${APP_ID}" | grep -q "android.permission.INTERNET"; then
  echo "ERROR: android.permission.INTERNET found!"
  exit 1
fi
echo "OK: no INTERNET permission"

echo "2. Run instrumentation tests"
./gradlew --no-daemon connectedDebugAndroidTest --stacktrace

echo "3. Re-install debug APK (in case instrumentation uninstalled it) and launch app"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant "${APP_ID}" android.permission.POST_NOTIFICATIONS || true
adb shell am start -W -n "${MAIN_ACTIVITY}"
sleep 5

# Tap the "Random mix" button right at the top of MainScreen to start 2-3 real Opus sounds
adb shell uiautomator dump /sdcard/window_dump.xml
adb pull /sdcard/window_dump.xml /tmp/window_dump.xml
COORDS="$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
root = ET.parse("/tmp/window_dump.xml").getroot()
for node in root.iter("node"):
    if node.attrib.get("content-desc") == "Random mix":
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print(f"{(x1+x2)//2} {(y1+y2)//2}")
            break
PY
)"
if [[ -z "${COORDS}" ]]; then
  echo "ERROR: Could not find 'Random mix' button in UI dump:"
  cat /tmp/window_dump.xml
  exit 1
fi
echo "Tapping 'Random mix' at ${COORDS}"
adb shell input tap ${COORDS}
sleep 4

adb shell dumpsys activity services "${APP_ID}" | tee /tmp/svc_after_play.txt
grep -q "isForeground=true" /tmp/svc_after_play.txt

adb shell input keyevent KEYCODE_HOME
sleep 2

# Pause via media button and wait 75s (>68-72s OS idle kill threshold)
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 3
adb shell dumpsys activity services "${APP_ID}" | tee /tmp/svc_after_pause.txt
grep -q "isForeground=true" /tmp/svc_after_pause.txt

echo "Waiting 75s in background to verify paused FGS grace period..."
sleep 75

adb shell dumpsys notification --noredact | grep -A 5 "${APP_ID}" | tee /tmp/notif_after_75s.txt
grep -q "${APP_ID}" /tmp/notif_after_75s.txt

echo "Sending KEYCODE_MEDIA_PLAY to resume..."
adb shell input keyevent KEYCODE_MEDIA_PLAY
sleep 4
adb shell dumpsys activity services "${APP_ID}" | tee /tmp/svc_after_resume.txt
grep -q "isForeground=true" /tmp/svc_after_resume.txt
echo "SUCCESS: Emulator smoke test passed!"
