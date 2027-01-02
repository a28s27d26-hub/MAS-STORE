#!/usr/bin/env bash
# The download and install flow, on its own emulator so a device death cannot take the other
# screenshots with it. Everything is done the way the user does it on his phone.
set -uo pipefail
mkdir -p shots
ADB_BIN=$(command -v adb || echo adb)
adb() { timeout 120 "$ADB_BIN" "$@"; }
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }
dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null || true
}
# tap the first node whose text or content description contains $1
tap_text() {
  dump_ui
  COORD=$(python3 - "$1" <<'PYX'
import re,sys
want=sys.argv[1]
try: x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
except Exception: print(''); raise SystemExit
for m in re.finditer(r'<node[^>]*>',x):
    tag=m.group(0)
    t=re.search(r'text="([^"]*)"',tag)
    d=re.search(r'content-desc="([^"]*)"',tag)
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',tag)
    if not b: continue
    val=(t.group(1) if t else '')+'|'+(d.group(1) if d else '')
    if want in val:
        a,bb,c,dd=map(int,b.groups()); print((a+c)//2,(bb+dd)//2); raise SystemExit
print('')
PYX
)
  echo "text '$1' at: $COORD"
  [ -n "$COORD" ] || return 1
  adb shell input tap $COORD
}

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

APP_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&published=eq.true&limit=1" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
echo "app id: $APP_ID"

# 1. first launch asks for the install permission, once
adb shell pm clear com.mas.store >/dev/null 2>&1 || true
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES deny >/dev/null 2>&1 || true
adb shell am start -n com.mas.store/.MainActivity >/dev/null 2>&1
sleep 8
shot 15a-first-launch-install-permission
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
sleep 2

# 2. he taps install while the permission is still off: the store asks for it and remembers the app
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 6
tap_text "تثبيت" || tap_text "Install" || adb shell input tap 540 2280 >/dev/null 2>&1
sleep 4
shot 15b-install-needs-permission
echo "=== MasDl log ==="
adb logcat -d -s MasDl | tail -10

# 3. he grants it once and comes back: the download must start by itself
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
echo "appops now: $(adb shell appops get com.mas.store REQUEST_INSTALL_PACKAGES)"
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 4
shot 15c-continues-by-itself
adb logcat -d -s MasDl | tail -6

# 4. swipe the store out of recents while it downloads
adb shell input keyevent KEYCODE_APP_SWITCH >/dev/null 2>&1; sleep 2
adb shell input swipe 540 1300 540 150 120 >/dev/null 2>&1; sleep 2
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
shot 15d-home-while-downloading
echo "=== notification while downloading ==="
adb shell "dumpsys notification --noredact | grep -A 3 'id=4200'" | head -6
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 3
shot 15e-notification-progress
adb shell cmd statusbar collapse >/dev/null 2>&1 || true

# 5. when it finishes: the installer must be reachable over whatever app he is in
for i in 1 2 3 4 5 6 7 8; do
  sleep 5
  shot "15f-$i-when-done"
  if adb shell "dumpsys notification --noredact | grep -q 'id=4311'"; then
    echo "install-ready notification is up at step $i"
    break
  fi
done
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 3
shot 15g-install-ready-notification
tap_text "اضغط لتثبيت" || adb shell input tap 540 300
sleep 6
shot 15h-system-installer
adb shell cmd statusbar collapse >/dev/null 2>&1 || true

# 6. install it with the system button, then it must open by itself
tap_text "تثبيت" || tap_text "تحديث" || adb shell input tap 890 2260
sleep 8
shot 15i-install-dialog
tap_text "فتح" || tap_text "تم" || adb shell input keyevent KEYCODE_BACK
sleep 6
shot 15j-after-install
echo "installed now: $(adb shell pm list packages | grep -c mas.alsalah)"
adb shell "dumpsys activity activities | grep -m2 -i 'topResumedActivity'" || true

# 7. back in the store: it must show the app as installed, not as something to download
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 8
shot 15k-store-shows-installed
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 5
shot 15l-detail-installed
adb logcat -d -s AndroidRuntime:E | tail -20
adb logcat -d -s MasNotify | tail -10
ls -l shots
