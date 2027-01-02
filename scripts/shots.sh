#!/usr/bin/env bash
# Screenshots of the neumorphic store: both themes, the account flow, the settings switches.
set -uo pipefail
mkdir -p shots
ADB_BIN=$(command -v adb || echo adb)
adb() { timeout 120 "$ADB_BIN" "$@"; }
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }
dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null || true
}
tap_text() {
  dump_ui
  COORD=$(python3 - "$1" <<'PYX'
import re,sys
want=sys.argv[1]
try: x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
except Exception: print(''); raise SystemExit
for m in re.finditer(r'<node[^>]*>',x):
    tag=m.group(0)
    t=re.search(r'text="([^"]*)"',tag); d=re.search(r'content-desc="([^"]*)"',tag)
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
tap_edit() {
  dump_ui
  COORD=$(python3 - "$1" <<'PYX'
import re,sys
try: x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
except Exception: print(''); raise SystemExit
n=int(sys.argv[1])
m=re.findall(r'class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
if len(m)<=n:
    m=re.findall(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*class="android\.widget\.EditText"',x)
if len(m)>n:
    a,b,c,d=map(int,m[n]); print((a+c)//2,(b+d)//2)
else: print('')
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
adb shell settings put secure show_ime_with_hard_keyboard 1 >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 10

adb install -r dist/MAS-STORE-1.0.0.apk
adb install -r dist/debug/MAS-ADMIN-debug.apk
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
echo "installed: $(adb shell dumpsys package com.mas.store | grep -m1 versionName)"

# a clean first run so the sign-up screen appears the way a new user sees it
adb shell pm clear com.mas.store >/dev/null 2>&1 || true
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true

adb shell am start -n com.mas.store/.MainActivity --es open signup >/dev/null 2>&1
sleep 9
shot 01-signup-dark
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 6
shot 02-home-dark
adb shell input swipe 540 1900 540 900 300 >/dev/null 2>&1; sleep 2
shot 03-home-dark-scrolled

# the account screen before signing up
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 5
shot 04-account-signed-out

# sign up for real, the way a user would
fill_signup() {
  adb shell am start -n com.mas.store/.MainActivity --es open signup >/dev/null 2>&1
  sleep 6
  tap_edit 0; sleep 1; adb shell input text "Mohamed" >/dev/null 2>&1
  tap_edit 1; sleep 1; adb shell input text "Salama" >/dev/null 2>&1
  tap_edit 2; sleep 1; adb shell input text "22" >/dev/null 2>&1
  tap_edit 3; sleep 1; adb shell input text "mohamed.ci@masstore.app" >/dev/null 2>&1
  tap_edit 4; sleep 1; adb shell input text "MasStore#2027" >/dev/null 2>&1
  tap_edit 5; sleep 1; adb shell input text "MasStore#2027" >/dev/null 2>&1
  sleep 1
}
has_create_button() {
  dump_ui
  grep -q 'إنشاء الحساب\|Create account' /tmp/ui.xml
}
fill_signup
shot 05-signup-filled
# close the keyboard so the button under it can be tapped
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
if ! has_create_button; then
  echo "signup screen lost after back - reopening"
  fill_signup
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
fi
shot 05b-signup-ready
tap_text "إنشاء الحساب" || tap_text "Create account" || true
if [ -z "$(adb shell "run-as com.mas.store cat /data/data/com.mas.store/shared_prefs/mas_store.xml 2>/dev/null | grep acc_profile")" ]; then
  echo "no profile yet - scrolling and tapping again"
  adb shell input swipe 540 1800 540 1000 300 >/dev/null 2>&1; sleep 2
  tap_text "إنشاء الحساب" || tap_text "Create account" || adb shell input tap 540 2200
fi
sleep 12
shot 06-account-signed-in
echo "profile: $(adb shell "run-as com.mas.store cat /data/data/com.mas.store/shared_prefs/mas_store.xml 2>/dev/null | grep acc_profile" | head -2)"
echo "account log: $(adb shell logcat -d -s MASACC:I MASACC:E | tail -6)"
adb shell logcat -d -s MASACC:I MASACC:E | tail -6 || true

# light theme
adb shell am start -n com.mas.store/.MainActivity --es open home --es theme light >/dev/null 2>&1
sleep 6
shot 07-home-light
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 5
shot 08-account-light

# English
adb shell am start -n com.mas.store/.MainActivity --es open home --es theme light --es lang en >/dev/null 2>&1
sleep 6
shot 09-home-light-en
adb shell am start -n com.mas.store/.MainActivity --es open home --es theme dark --es lang en >/dev/null 2>&1
sleep 6
shot 10-home-dark-en

# back to Arabic dark for the detail screen
adb shell am start -n com.mas.store/.MainActivity --es open home --es theme dark --es lang ar >/dev/null 2>&1
sleep 6
APP_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&published=eq.true&limit=1" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 6
shot 11-detail-dark
adb shell am start -n com.mas.store/.MainActivity --es open downloads >/dev/null 2>&1
sleep 5
shot 12-downloads
adb logcat -d -s AndroidRuntime:E | tail -20
echo "--- ui after signup ---"
dump_ui; grep -o 'text="[^"]*"' /tmp/ui.xml | head -40
ls -l shots
