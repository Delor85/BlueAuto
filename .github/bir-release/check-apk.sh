#!/usr/bin/env bash
# Runs only on a disposable Android emulator with a synthetic, loopback account.
set -Eeu
trap 'echo "API $BIR_API failure at check line $LINENO"' ERR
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
appuser=$(adb shell stat -c %u "/data/user/0/$pkg" | tr -d '\r')
if ! [[ "$appuser" =~ ^[0-9]+$ ]]; then
  appuser=$(sed -n 's/.*userId=\([0-9]*\).*/\1/p' /tmp/bir-package | head -n1)
fi
[[ "$appuser" =~ ^[0-9]+$ ]]
prefs="/data/user/0/$pkg/shared_prefs/blue_magic_native_v2.xml"
cat >/tmp/bir-check.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <string name="active_profile_id_v3">ci-dae</string>
  <string name="profiles_v3">[{"id":"ci-dae","api_url":"https://127.0.0.1/api","device_token":"local-emulator-only","node_code":"OU3","official_node_code":"OU3","phone_number":"690000000","parent_node_code":"","official_parent_node_code":"","role":"DAE","device_mode":"REMOTE","sim_slot":0}]</string>
  <string name="upgrade_marker">BIR_DATA_PRESERVED</string>
</map>
XML
adb push /tmp/bir-check.xml /data/local/tmp/bir-check.xml >/dev/null
adb shell "mkdir -p /data/user/0/$pkg/shared_prefs && cp /data/local/tmp/bir-check.xml $prefs && chown -R $appuser:$appuser /data/user/0/$pkg/shared_prefs"
adb shell "restorecon -R /data/user/0/$pkg/shared_prefs" || echo 'Checking app access through the local profile'
adb shell cat "$prefs" | grep -F BIR_DATA_PRESERVED >/dev/null
echo 'Synthetic preferences installed'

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
# FLAG_SECURE is intentional. Verify the activity tree, never capture the screen.
mounted=0
for turn in $(seq 1 6); do
  adb shell dumpsys activity top >/tmp/bir-top
  adb shell dumpsys activity "$pkg" >>/tmp/bir-top || true
  if grep -qF 'android.webkit.WebView' /tmp/bir-top; then mounted=1; break; fi
  adb shell uiautomator dump /data/local/tmp/bir-view.xml >/dev/null 2>&1 || true
  if adb shell cat /data/local/tmp/bir-view.xml 2>/dev/null | grep -qE 'android.webkit.WebView|Crédit Blue|Blue balance'; then mounted=1; break; fi
  sleep 4
done
if [ "$mounted" != 1 ]; then
  grep -E 'MainActivity|WebView|android.widget|Permission Denial' /tmp/bir-top | cut -c1-110 | tail -10
  adb logcat -d | grep -Ei 'webview|chromium|Process: com.profitloop.blueauto|ANR in com.profitloop.blueauto' | tail -10
  exit 1
fi
echo 'BIR account WebView mounted'
adb shell am force-stop "$pkg"
adb install -r --no-streaming "$apk" | grep 'Success'
test "$(adb shell stat -c %u "/data/user/0/$pkg" | tr -d '\r')" = "$appuser"
adb shell cat "$prefs" | grep -F BIR_DATA_PRESERVED >/dev/null
echo "Opening updated APK"
open_app
sleep 4
for cycle in $(seq 1 3); do
  echo "Home and resume $cycle"
  adb shell input keyevent KEYCODE_HOME
  if [ "$BIR_API" = 37 ]; then
    # Android 17 handles Home asynchronously. Check the launcher before relaunching.
    home_ready=0
    for tick in $(seq 1 15); do
      if adb shell dumpsys activity activities | grep -E 'topResumedActivity=.*[Ll]auncher' >/dev/null; then
        home_ready=1
        break
      fi
      sleep 1
    done
    test "$home_ready" = 1
    sleep 2
  fi
  open_app
done
echo "Sleep and wake"
adb shell input keyevent KEYCODE_SLEEP
sleep 2
adb shell input keyevent KEYCODE_WAKEUP
adb shell input keyevent KEYCODE_MENU
if [ "$BIR_API" = 37 ]; then sleep 2; fi
open_app
sleep 4
adb shell dumpsys activity activities | grep -E 'mResumedActivity|ResumedActivity|topResumedActivity|topActivity' | grep -F "$pkg" >/dev/null
adb logcat -d >/tmp/bir-check.log
if grep -Eq "Process: com\.profitloop\.blueauto, PID:|ANR in com\.profitloop\.blueauto|Render process.*gone|BIR counter initialization failed" /tmp/bir-check.log; then
 echo 'BIR crash or render failure'
 exit 1
fi
echo "BIR API $BIR_API clean install, retention on reinstall, resume and wake passed"
