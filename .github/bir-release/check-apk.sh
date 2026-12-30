#!/usr/bin/env bash
# Runs only on a disposable Android emulator with a synthetic, loopback account.
set -eu
pkg=com.profitloop.blueauto
component="$pkg/.MainActivity"
apk=release/BIR-0.0.1-vc71.apk
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$BIR_API"
printf '%s  %s\n' 'ad02411f0760be3f2eae2368ffc2a4f6e2bd44a2ee5176f547a5277d3641d31b' "$apk" | sha256sum -c -
adb wait-for-device
for turn in $(seq 1 40); do
  adb shell pm path android 2>/dev/null | grep -q 'package:' && break
  sleep 3
done
adb install --no-streaming "$apk" | grep 'Success'
adb shell dumpsys package "$pkg" > /tmp/bir-package
grep 'versionCode=71' /tmp/bir-package
grep 'versionName=0.0.1' /tmp/bir-package
adb root >/dev/null
adb wait-for-device
appuser=$(adb shell stat -c %u "/data/data/$pkg" | tr -d '\r')
[[ "$appuser" =~ ^[0-9]+$ ]]
prefs="/data/data/$pkg/shared_prefs/blue_magic_native_v2.xml"
cat >/tmp/bir-check.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <string name="active_profile_id_v3">ci-dae</string>
  <string name="profiles_v3">[{"id":"ci-dae","api_url":"https://127.0.0.1/api","device_token":"local-emulator-only","node_code":"OU3","official_node_code":"OU3","phone_number":"690000000","parent_node_code":"","official_parent_node_code":"","role":"DAE","device_mode":"REMOTE","sim_slot":0}]</string>
  <string name="upgrade_marker">BIR_DATA_PRESERVED</string>
</map>
XML
adb push /tmp/bir-check.xml /data/local/tmp/bir-check.xml >/dev/null
adb shell "mkdir -p /data/data/$pkg/shared_prefs && cp /data/local/tmp/bir-check.xml $prefs && chown -R $appuser:$appuser /data/data/$pkg/shared_prefs && restorecon -R /data/data/$pkg/shared_prefs"
adb logcat -c
open_app() {
  adb shell am start -W -n "$component" > /tmp/bir-start
  grep -E 'Status: ok|Complete' /tmp/bir-start >/dev/null
  for turn in $(seq 1 10); do
    adb shell dumpsys activity activities | grep -E 'mResumedActivity|ResumedActivity|topResumedActivity|topActivity' | grep -F "$pkg" >/dev/null && return
    sleep 2
  done
  echo "MainActivity did not resume"
  exit 1
}
open_app
sleep 7
adb exec-out screencap -p >/tmp/bir-counter.png
test "$(wc -c </tmp/bir-counter.png)" -gt 10000
adb shell am force-stop "$pkg"
adb install -r --no-streaming "$apk" | grep 'Success'
test "$(adb shell stat -c %u "/data/data/$pkg" | tr -d '\r')" = "$appuser"
adb shell cat "$prefs" | grep -F BIR_DATA_PRESERVED >/dev/null
open_app
sleep 4
for cycle in $(seq 1 3); do
  adb shell input keyevent KEYCODE_HOME
  open_app
done
adb shell input keyevent KEYCODE_SLEEP
sleep 2
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
open_app
sleep 4
adb shell dumpsys activity activities | grep -E 'mResumedActivity|ResumedActivity|topResumedActivity|topActivity' | grep -F "$pkg" >/dev/null
adb logcat -d >/tmp/bir-check.log
if grep -Eq "Process: com\.profitloop\.blueauto, PID:|ANR in com\.profitloop\.blueauto|Render process.*gone|BIR counter initialization failed" /tmp/bir-check.log; then
 echo 'BIR crash or render failure'
 exit 1
fi
echo "BIR API $BIR_API clean install, retention on reinstall, resume and wake passed"
