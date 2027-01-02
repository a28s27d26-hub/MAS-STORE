#!/usr/bin/env bash
set -uo pipefail
mkdir -p shots
ADB_BIN=$(command -v adb || echo adb)
adb() { timeout 150 "$ADB_BIN" "$@"; }
device_alive() { adb devices > /tmp/devs.txt 2>/dev/null; grep -q "emulator-5554" /tmp/devs.txt; }
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }
# tap a text field by asking the device where it is; falls back to the caller's coordinates
tap_edit() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null || true
  COORD=$(python3 - "$1" <<'PYX'
import re,sys
try:
    x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
except Exception:
    print(''); raise SystemExit
n=int(sys.argv[1])
m=re.findall(r'class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
if len(m)<=n:
    m=re.findall(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*class="android\.widget\.EditText"',x)
if len(m)>n:
    a,b,c,d=map(int,m[n]); print((a+c)//2,(b+d)//2)
else:
    print('')
PYX
)
  echo "edit $1 at: $COORD"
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
adb shell settings put global heads_up_notifications_enabled 0 >/dev/null 2>&1 || true
# the emulator has a hardware keyboard, which hides the soft keyboard: show it anyway so the
# screenshots prove the device keyboard opens when he taps a field
adb shell settings put secure show_ime_with_hard_keyboard 1 >/dev/null 2>&1 || true
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 12
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
sleep 2

# the shipped artefact for the store, so the screenshots come from the real release APK
adb install -r dist/MAS-STORE-1.0.0.apk
adb install -r dist/debug/MAS-ADMIN-debug.apk
echo "installed store: $(adb shell dumpsys package com.mas.store | grep -m1 -E 'versionName|versionCode')"
echo "installed admin: $(adb shell dumpsys package com.mas.store.admin | grep -m1 -E 'versionName|versionCode')"
echo "grant store: $(adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS 2>&1)"
# the install permission is granted here so the app opens straight into the store for the shots
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
echo "grant admin: $(adb shell pm grant com.mas.store.admin android.permission.POST_NOTIFICATIONS 2>&1)"
adb shell pm list packages > /tmp/pkgs.txt 2>/dev/null || true
if ! grep -q "package:com.mas.store" /tmp/pkgs.txt; then
  echo "store app is not installed on the device, aborting the screenshot run"
  exit 1
fi
echo "notif enabled: $(adb shell dumpsys notification --noredact | grep -m1 'com.mas.store' || echo none)"

APP_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&published=eq.true&limit=1" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
echo "app id: $APP_ID"

adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 12
shot 01-store-home

# --- first launch: the permissions are asked once, in order; and the preparing state ---
adb shell pm clear com.mas.store >/dev/null 2>&1 || true
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES deny >/dev/null 2>&1 || true
adb shell am start -n com.mas.store/.MainActivity >/dev/null 2>&1
sleep 9
shot 17a-first-launch-install-permission
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
shot 17b-after-permission-back
adb shell am force-stop com.mas.store >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
adb shell pm clear com.mas.store >/dev/null 2>&1 || true
echo "start2: $(adb shell am start -W -n com.mas.store/.MainActivity 2>&1 | tr '\n' ' ')"
sleep 8
shot 17c-first-launch-notification-ask
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1
adb shell am force-stop com.mas.store >/dev/null 2>&1 || true
sleep 1
adb shell am start -n com.mas.store/.MainActivity --es open preparing >/dev/null 2>&1
sleep 4
shot 00-preparing
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 8

adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 6
shot 03-app-detail
for i in 1 2 3 4; do
  adb shell input swipe 540 1800 540 1100 300 >/dev/null 2>&1
  sleep 2
  shot "03s-$i"
done
adb shell am start -n com.mas.store/.MainActivity --es open viewer --es app "$APP_ID" >/dev/null 2>&1
sleep 6
shot 03c-viewer
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
sleep 3
shot 03d-viewer-closed
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 5
shot 10-account
# the same row with notifications switched off
adb shell am force-stop com.mas.store >/dev/null 2>&1 || true
adb shell pm revoke com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
sleep 2
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 6
shot 10b-account-notif-off
adb shell input tap 540 1434 >/dev/null 2>&1
sleep 3
shot 10c-account-notif-denied
adb shell am force-stop com.mas.store >/dev/null 2>&1 || true
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
sleep 1
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 4

adb shell am start -n com.mas.store/.MainActivity --es open updates >/dev/null 2>&1
sleep 5
shot 05-updates
adb shell am start -n com.mas.store/.MainActivity --es open search >/dev/null 2>&1
sleep 5
shot 06-search
# typing in the search field
adb shell input tap 540 318 >/dev/null 2>&1
sleep 2
adb shell input text "mas" >/dev/null 2>&1
sleep 2
echo "keyboard after typing in search: $(adb shell dumpsys input_method | grep -m1 -o 'mInputShown=[a-z]*')"
shot 06b-search-typed
adb shell am start -n com.mas.store/.MainActivity --es open developers >/dev/null 2>&1
sleep 5
shot 07-developers
adb shell am start -n com.mas.store/.MainActivity --es open downloads >/dev/null 2>&1
sleep 5
shot 08-downloads
adb shell am start -n com.mas.store/.MainActivity --es open notifications >/dev/null 2>&1
sleep 5
shot 09-notifications
# the admin login screen, with something typed so the visible field shows
adb shell pm clear com.mas.store.admin >/dev/null 2>&1 || true
adb shell am start -n com.mas.store.admin/com.mas.store.MainActivity >/dev/null 2>&1
sleep 6
adb shell input tap 540 1434 >/dev/null 2>&1 || true
sleep 3
shot 14-admin-login
# type into the key field the way he does: tap it, then real keystrokes
tap_edit 0 || adb shell input tap 540 660 >/dev/null 2>&1
sleep 2
adb shell input text "mas2027" >/dev/null 2>&1
sleep 2
echo "keyboard after typing in the key field: $(adb shell dumpsys input_method | grep -m1 -o 'mInputShown=[a-z]*')"
shot 14b-admin-login-typed
adb shell input tap 202 674 >/dev/null 2>&1
sleep 2
shot 14c-admin-login-eye
# and the new-key screen has to take typing too: «نسيت المفتاح؟»
adb shell input tap 540 953 >/dev/null 2>&1
sleep 4
shot 14d-admin-forgot
tap_edit 0 || adb shell input tap 540 660 >/dev/null 2>&1
sleep 2
adb shell input text "RECOV123456" >/dev/null 2>&1
sleep 2
shot 14e-admin-forgot-recovery-typed
tap_edit 1 || adb shell input tap 540 830 >/dev/null 2>&1
sleep 2
adb shell input text "NEWKEY2027" >/dev/null 2>&1
sleep 2
shot 14f-admin-forgot-newkey-typed

# the admin key may have been cleared after the last delivery; recreate it before logging in
curl -sS -X POST "$SUPABASE_URL/rest/v1/rpc/admin_bootstrap" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" -H "Content-Type: application/json" \
  -d "{\"p_key\":\"$ADMIN_KEY\",\"p_recovery\":\"ci-recovery-code-123456\"}" > /dev/null
TOKEN=$(curl -sS -X POST "$SUPABASE_URL/rest/v1/rpc/admin_login" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" -H "Content-Type: application/json" \
  -d "{\"p_key\":\"$ADMIN_KEY\"}" | tr -d '"')
echo "admin token length: ${#TOKEN}"

adb shell am start -n com.mas.store.admin/com.mas.store.MainActivity --es admin_token "$TOKEN" >/dev/null 2>&1
sleep 9
shot 11-admin-home
adb shell am start -n com.mas.store.admin/com.mas.store.MainActivity --es admin_token "$TOKEN" --es open apps >/dev/null 2>&1
sleep 5
shot 12-admin-apps

# --- real screenshots of the catalogue apps, for the store pages ---
cap_alsalah() {
  adb shell monkey -p com.mas.alsalah -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 10
  shot app-alsalah-1
  n=2
  for x in 340 550 750 930; do
    adb shell input tap "$x" 2170 >/dev/null 2>&1
    sleep 4
    shot "app-alsalah-$n"
    n=$((n+1))
  done
  adb shell am force-stop com.mas.alsalah >/dev/null 2>&1 || true
}

cap_masareef() {
  adb shell monkey -p com.instinct.bitaqat -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 9
  # onboarding step 1: the name field, then «التالي»
  adb shell input tap 540 868 >/dev/null 2>&1
  sleep 1
  adb shell input text "Mohamed" >/dev/null 2>&1
  sleep 1
  adb shell input keyevent 111 >/dev/null 2>&1
  sleep 1
  adb shell input tap 540 1082 >/dev/null 2>&1
  sleep 3
  # onboarding step 2: the amount field, then «التالي»
  adb shell input tap 540 606 >/dev/null 2>&1
  sleep 1
  adb shell input text "8000" >/dev/null 2>&1
  sleep 1
  adb shell input keyevent 111 >/dev/null 2>&1
  sleep 1
  adb shell input tap 540 750 >/dev/null 2>&1
  sleep 3
  shot app-masareef-1
  adb shell input tap 540 1082 >/dev/null 2>&1
  sleep 3
  shot app-masareef-2
  adb shell input tap 540 750 >/dev/null 2>&1
  sleep 3
  shot app-masareef-3
  adb shell input tap 540 1082 >/dev/null 2>&1
  sleep 3
  shot app-masareef-4
  sleep 1
  shot app-masareef-5
  n=6
  for x in 340 550 750 930; do
    adb shell input tap "$x" 2170 >/dev/null 2>&1
    sleep 4
    shot "app-masareef-$n"
    n=$((n+1))
  done
  adb shell am force-stop com.instinct.bitaqat >/dev/null 2>&1 || true
}

cap_horror() {
  adb shell monkey -p com.mohamed.horrorhouse -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 12
  adb shell input tap 1560 533 >/dev/null 2>&1
  sleep 4
  shot app-horror-1
  adb shell input tap 1360 728 >/dev/null 2>&1
  sleep 10
  shot app-horror-2
  n=3
  while [ $n -le 5 ]; do
    adb shell input tap 1200 700 >/dev/null 2>&1
    sleep 8
    shot "app-horror-$n"
    n=$((n+1))
  done
  adb shell am force-stop com.mohamed.horrorhouse >/dev/null 2>&1 || true
}

# real update notification: install an older build of al-salah, let the store notice it
if device_alive; then
  curl -sSL --max-time 300 -o /tmp/al-salah-old.apk "https://github.com/mas2026zoom-dotcom/-/releases/download/v3.2.4/al-salah-3.2.4.apk"
  echo "old apk bytes: $(stat -c%s /tmp/al-salah-old.apk)"
  echo "install old: $(adb install -r /tmp/al-salah-old.apk 2>&1 | tail -2)"
  echo "installed code: $(adb shell dumpsys package com.mas.alsalah | grep -m1 versionCode)"
  adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
  sleep 18
  echo "=== notification state ==="
  adb shell "dumpsys notification --noredact | grep -i -A 8 'mas\.store'" | head -40
  echo "=== logcat MasNotify ==="
  adb logcat -d -s MasNotify | tail -20
  echo "=== posted list ==="
  adb shell cmd notification list 2>&1 | head -20
  adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
  sleep 6
  shot 13-update-notification
  adb shell cmd statusbar collapse >/dev/null 2>&1 || true
  sleep 2
else
  echo "no device, skipping the update notification check"
fi

# live install state: install an app on the device while the store is open and watch it react
ALS_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&package_name=eq.com.mas.alsalah" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
echo "alsalah id: $ALS_ID"
if device_alive && [ -s /tmp/al-salah-old.apk ]; then
  adb shell pm uninstall com.mas.alsalah >/dev/null 2>&1 || true
  sleep 3
  adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
  sleep 10
  echo "install while the store is open: $(adb install -r /tmp/al-salah-old.apk 2>&1 | tail -1)"
  sleep 8
  shot 16a-store-after-device-install
  echo "top activity after install: $(adb shell "dumpsys activity activities | grep -m1 topResumedActivity" 2>/dev/null)"
  echo "=== MasLive log ==="
  adb logcat -d -s MasLive | tail -12
  adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
  sleep 6
  shot 16b-store-shows-installed
  adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$ALS_ID" >/dev/null 2>&1
  sleep 5
  shot 16c-detail-installed
  adb shell pm uninstall com.mas.alsalah >/dev/null 2>&1 || true
  sleep 6
  shot 16d-after-uninstall
fi

# publish the app screenshots into the store bucket
for f in shots/app-*.png; do
  [ -s "$f" ] || { echo "skipping empty $f"; continue; }
  name=$(basename "$f")
  curl -sS -X POST "$SUPABASE_URL/storage/v1/object/store/shots/$name" \
    -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
    -H "Content-Type: image/png" -H "x-upsert: true" --data-binary @"$f" >/dev/null || echo "upload failed: $name"
done
echo "uploaded app screenshots:"; ls shots/app-*.png | wc -l

# isolation: can the app post at all?
adb logcat -d -s MasNotify | tail -10
ls -l shots
