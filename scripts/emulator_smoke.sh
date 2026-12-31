#!/usr/bin/env bash
set -euo pipefail

APP_ID="com.leonidshutov.purga.app"
MAIN_ACTIVITY="${APP_ID}/com.leonidshutov.purga.MainActivity"
TILE_COMPONENT="${APP_ID}/com.leonidshutov.purga.PurgaTileService"

dump_diagnostics_on_error() {
  local rc=$?
  if [[ "${rc}" -ne 0 ]]; then
    echo "=== FAILURE DIAGNOSTICS (rc=${rc}) ==="
    adb shell dumpsys activity services "${APP_ID}" > /tmp/svc_on_fail.txt 2>&1 || true
    adb shell dumpsys media_session > /tmp/media_session_on_fail.txt 2>&1 || true
    adb shell dumpsys notification --noredact > /tmp/notif_on_fail.txt 2>&1 || true
    adb logcat -d -v time | grep -iE "purga|ForegroundService|SoundManager|MediaButton|TileStart|ExoPlayer|AndroidRuntime|mAllowStartForeground|ForegroundServiceStartNotAllowed" | tail -n 150 > /tmp/logcat_smoke.txt 2>&1 || true
    echo "--- Tail of filtered logcat ---"
    tail -n 60 /tmp/logcat_smoke.txt || true
  fi
}
trap dump_diagnostics_on_error EXIT

find_node_center() {
  local xml_path="$1"
  local mode="$2"
  local target="$3"
  python3 - "$xml_path" "$mode" "$target" <<'PY'
import re, sys, xml.etree.ElementTree as ET
xml_path, mode, target = sys.argv[1], sys.argv[2], sys.argv[3]
root = ET.parse(xml_path).getroot()
for node in root.iter("node"):
    val = node.attrib.get(mode, "")
    matched = (val == target) if mode == "content-desc" else (target.lower() in val.lower())
    if matched:
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print(f"{(x1+x2)//2} {(y1+y2)//2}")
            break
PY
}

get_media_state() {
  adb shell dumpsys media_session | awk '
    /PurgaMediaSession/ { found=1 }
    found && /state=PlaybackState/ { print; exit }
  '
}

dump_and_check_fgs() {
  local label="$1"
  local out="/tmp/svc_${label}.txt"
  adb shell dumpsys activity services "${APP_ID}" | tee "${out}"
  grep -q "isForeground=true" "${out}"
}

echo "0. Install debug APK and grant notification permission"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant "${APP_ID}" android.permission.POST_NOTIFICATIONS || true

echo "1. Verify zero INTERNET and ACCESS_NETWORK_STATE permissions in installed package"
if adb shell dumpsys package "${APP_ID}" | grep -q "android.permission.INTERNET"; then
  echo "ERROR: android.permission.INTERNET found!"
  exit 1
fi
if adb shell dumpsys package "${APP_ID}" | grep -q "android.permission.ACCESS_NETWORK_STATE"; then
  echo "ERROR: android.permission.ACCESS_NETWORK_STATE found!"
  exit 1
fi
echo "OK: no INTERNET or ACCESS_NETWORK_STATE permission"

echo "2. Run instrumentation tests (all 48 raw tracks + real ExoPlayer/StereoPan/FGS)"
if ! ./gradlew --no-daemon connectedDebugAndroidTest --stacktrace; then
  echo "=== Instrumentation test XML results ==="
  cat app/build/outputs/androidTest-results/connected/debug/*.xml 2>/dev/null || true
  exit 1
fi

echo "3. Re-install debug APK (in case instrumentation uninstalled it) and launch app"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant "${APP_ID}" android.permission.POST_NOTIFICATIONS || true
adb shell am start -W -n "${MAIN_ACTIVITY}"
sleep 5

COORDS=""
for attempt in 1 2 3 4; do
  adb shell uiautomator dump /sdcard/window_dump.xml
  adb pull /sdcard/window_dump.xml /tmp/window_dump.xml
  COORDS="$(find_node_center /tmp/window_dump.xml content-desc "Random mix")"
  if [[ -n "${COORDS}" ]]; then
    break
  fi
  ANR_CLOSE="$(find_node_center /tmp/window_dump.xml resource-id "android:id/aerr_close")"
  if [[ -n "${ANR_CLOSE}" ]]; then
    echo "Dismissing system ANR dialog at ${ANR_CLOSE} (attempt ${attempt})..."
    adb shell input tap ${ANR_CLOSE}
    sleep 3
    adb shell am start -W -n "${MAIN_ACTIVITY}" || true
    sleep 3
  else
    sleep 3
  fi
done
if [[ -z "${COORDS}" ]]; then
  echo "ERROR: Could not find 'Random mix' button in UI dump:"
  cat /tmp/window_dump.xml
  exit 1
fi
echo "Tapping 'Random mix' at ${COORDS}"
adb shell input tap ${COORDS}
sleep 4

dump_and_check_fgs "after_play"
PLAY_STATE="$(get_media_state)"
echo "MediaSession after play: ${PLAY_STATE}"
echo "${PLAY_STATE}" | grep -Eq "state=(PLAYING|3\b)"

adb shell input keyevent KEYCODE_HOME
sleep 2

echo "4. Pause via media key, wait 75s (>68-72s OS idle kill), verify notification & MEDIA_PLAY resume"
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 3
dump_and_check_fgs "after_pause"
PAUSE_STATE="$(get_media_state)"
echo "MediaSession after pause: ${PAUSE_STATE}"
echo "${PAUSE_STATE}" | grep -Eq "state=(PAUSED|2\b)"

echo "Waiting 75s in background to verify paused FGS grace period..."
sleep 75
adb shell dumpsys notification --noredact | grep -A 5 "${APP_ID}" | tee /tmp/notif_after_75s.txt
grep -q "${APP_ID}" /tmp/notif_after_75s.txt

echo "Sending KEYCODE_MEDIA_PLAY to resume..."
adb shell input keyevent KEYCODE_MEDIA_PLAY
sleep 4
dump_and_check_fgs "after_resume"
RESUME_STATE="$(get_media_state)"
echo "MediaSession after resume: ${RESUME_STATE}"
echo "${RESUME_STATE}" | grep -Eq "state=(PLAYING|3\b)"

echo "5. Incoming phone call while playing (real Android Telecom + AudioFocus)"
adb emu gsm call 5551234567
sleep 3
adb emu gsm accept 5551234567
sleep 4
CALL_STATE="$(get_media_state)"
echo "MediaSession during active call: ${CALL_STATE}"
echo "${CALL_STATE}" | grep -Eq "state=(PAUSED|2\b)"

adb emu gsm cancel 5551234567
sleep 5
POST_CALL_STATE="$(get_media_state)"
echo "MediaSession after call ended: ${POST_CALL_STATE}"
echo "${POST_CALL_STATE}" | grep -Eq "state=(PLAYING|3\b)"
dump_and_check_fgs "after_call"

echo "6. Quick Settings tile cold-start FGS test (verifies TileStartActivity bypasses mAllowStartForeground false)"
adb shell am force-stop "${APP_ID}"
sleep 3
adb logcat -c
adb shell cmd statusbar add-tile "${TILE_COMPONENT}"
sleep 2
adb shell cmd statusbar expand-settings
sleep 3

TILE_COORDS=""
for page in 1 2 3; do
  adb shell uiautomator dump /sdcard/qs_dump.xml
  adb pull /sdcard/qs_dump.xml /tmp/qs_dump.xml
  TILE_COORDS="$(find_node_center /tmp/qs_dump.xml text "Purga")"
  if [[ -z "${TILE_COORDS}" ]]; then
    TILE_COORDS="$(find_node_center /tmp/qs_dump.xml content-desc "Purga")"
  fi
  if [[ -n "${TILE_COORDS}" ]]; then
    break
  fi
  if [[ "${page}" -lt 3 ]]; then
    echo "Purga tile not visible on QS page ${page}; swiping left..."
    adb shell input swipe 950 700 150 700 300
    sleep 2
  fi
done
if [[ -z "${TILE_COORDS}" ]]; then
  echo "ERROR: Could not find 'Purga' Quick Settings tile in UI dump:"
  cat /tmp/qs_dump.xml
  adb shell cmd statusbar collapse || true
  exit 1
fi
echo "Tapping 'Purga' QS tile at ${TILE_COORDS}"
adb shell input tap ${TILE_COORDS}
sleep 5
adb shell cmd statusbar collapse || true

dump_and_check_fgs "after_tile_start"
TILE_STATE="$(get_media_state)"
echo "MediaSession after tile start: ${TILE_STATE}"
echo "${TILE_STATE}" | grep -Eq "state=(PLAYING|3\b)"

echo "Waiting 25s to confirm OS does not freeze tile-started playback..."
sleep 25
dump_and_check_fgs "after_tile_25s"
TILE_STATE_25S="$(get_media_state)"
echo "MediaSession 25s after tile start: ${TILE_STATE_25S}"
echo "${TILE_STATE_25S}" | grep -Eq "state=(PLAYING|3\b)"

if adb logcat -d | grep -E "mAllowStartForeground|ForegroundServiceStartNotAllowedException" | tee /tmp/fgs_errors.txt | grep -q "${APP_ID}\|mAllowStartForeground"; then
  echo "ERROR: ForegroundService start restriction hit!"
  cat /tmp/fgs_errors.txt
  exit 1
fi

echo "SUCCESS: All API 35 emulator smoke tests passed!"
