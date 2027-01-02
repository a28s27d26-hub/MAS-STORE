#!/usr/bin/env bash
# The download and install flow, on its own emulator so a device death cannot take the other
# screenshots with it. Everything here is done the way the user does it on his phone.
set -uo pipefail
mkdir -p shots
ADB_BIN=$(command -v adb || echo adb)
adb() { timeout 120 "$ADB_BIN" "$@"; }
alive() { adb devices > /tmp/devs.txt 2>/dev/null; grep -q "emulator-5554" /tmp/devs.txt; }
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }

adb wait-for-device
for i in $(seq 1 120); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true
adb shell settings put global heads_up_notifications_enabled 1 >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 10

adb install -r dist/MAS-STORE-1.0.0.apk
echo "installed: $(adb shell dumpsys package com.mas.store | grep -m1 versionName)"
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

APP_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&published=eq.true&limit=1" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
echo "app id: $APP_ID"

# 1. the install permission is asked once, up front
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES deny >/dev/null 2>&1 || true
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 8
adb shell input tap 540 2280 >/dev/null 2>&1
sleep 4
shot 15a-install-permission-asked
echo "state after tap: $(adb shell "dumpsys notification --noredact | grep -c mas_store")"

# 2. grant it once, come back, and it must carry on by itself
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
echo "appops now: $(adb shell appops get com.mas.store REQUEST_INSTALL_PACKAGES)"
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 3
shot 15b-install-continues
sleep 2
shot 15b2-downloading
echo "=== MasDl log ==="
adb logcat -d -s MasDl | tail -20
# and tapping install again: if the permission is really seen as granted this starts the download
adb shell input tap 540 2280 >/dev/null 2>&1
sleep 4
shot 15b3-tap-again

# 3. swipe the store out of recents while it downloads
adb shell input keyevent KEYCODE_APP_SWITCH >/dev/null 2>&1; sleep 2
adb shell input swipe 540 1300 540 150 120 >/dev/null 2>&1; sleep 2
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
shot 15c-home-while-downloading
echo "=== notification while downloading ==="
adb shell "dumpsys notification --noredact | grep -A 12 mas_downloads" | head -24
adb logcat -d -s MasDl | tail -20
echo "appops: $(adb shell appops get com.mas.store REQUEST_INSTALL_PACKAGES)"
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 3
shot 15d-notification-progress
adb shell cmd statusbar collapse >/dev/null 2>&1 || true

# 4. when it finishes the installer must come up over the home screen
for i in 1 2 3 4 5 6; do
  sleep 5
  shot "15e-$i-installer"
  if adb shell "dumpsys activity activities | grep -m1 -i 'topResumedActivity'" 2>/dev/null | grep -qi packageinstaller; then
    echo "installer is on top at step $i"
    break
  fi
done
echo "installed now: $(adb shell pm list packages | grep -c mas.alsalah)"
sleep 6
shot 15f-after-install
adb shell "dumpsys activity activities | grep -m2 -i 'topResumedActivity'" || true

# 5. the store must show it as installed when he comes back
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 8
shot 15g-installed-live
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 5
shot 15h-detail-installed
adb logcat -d -s AndroidRuntime:E | tail -20
adb logcat -d -s MasNotify | tail -10
ls -l shots
