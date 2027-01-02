#!/usr/bin/env bash
# Screenshots of the neumorphic store: both themes, the account flow, the settings switches.
set -uo pipefail
mkdir -p shots
ADB_BIN=$(command -v adb || echo adb)
adb() { timeout 120 "$ADB_BIN" "$@"; }
# a stuck system dialog (the launcher ANRs on this emulator) would sit on top of every screenshot
clear_dialogs() {
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
  dump_ui
  if grep -q "isn't responding" /tmp/ui.xml; then
    echo "dismissing a system dialog"
    tap_text "Wait" || adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
    sleep 2
  fi
}
shot() { clear_dialogs; adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }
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
best=None
for m in re.finditer(r'<node[^>]*>',x):
    tag=m.group(0)
    t=re.search(r'text="([^"]*)"',tag); d=re.search(r'content-desc="([^"]*)"',tag)
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',tag)
    if not b: continue
    val=(t.group(1) if t else '')+'|'+(d.group(1) if d else '')
    if want in val:
        a,bb,c,dd=map(int,b.groups())
        area=(c-a)*(dd-bb)
        # the tightest node is the label itself, not a container that happens to include it
        if best is None or area<best[0]: best=(area,(a+c)//2,(bb+dd)//2,bb,dd)
if best:
    # tap a little under the top edge: a label node can be taller than the control it sits in
    area, cx, cy, top, bottom = best
    print(cx, top + max(6, min(28, (bottom - top) // 3)))
else: print('')
PYX
)
  echo "text '$1' at: $COORD"
  [ -n "$COORD" ] || return 1
  adb shell input tap $COORD
  sleep 1
  # the same control, twice more across its height: a label node can sit taller than its pill
  X=$(echo "$COORD" | cut -d' ' -f1)
  Y=$(echo "$COORD" | cut -d' ' -f2)
  adb shell input tap "$X" "$((Y - 25))" >/dev/null 2>&1
  sleep 1
  adb shell input tap "$X" "$((Y + 25))" >/dev/null 2>&1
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
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true
adb shell settings put secure anr_show_background 0 >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 10

adb install -r dist/MAS-STORE-1.0.1.apk
adb install -r dist/debug/MAS-ADMIN-debug.apk
adb shell pm grant com.mas.store android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
echo "installed: $(adb shell dumpsys package com.mas.store | grep -m1 versionName)"

# a dead connection: the opening loader, the honest offline state after ten seconds, then a retry that loads
adb shell am force-stop com.mas.store >/dev/null 2>&1
adb shell am start -n com.mas.store/.MainActivity --es open home --es offline 1 >/dev/null 2>&1
sleep 3
shot 00-loading
sleep 10
shot 00b-offline
tap_text "حاول تاني" || tap_text "Try again" || echo "retry button not found"
sleep 8
shot 00c-retry-loaded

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
kb_shown() { adb shell dumpsys input_method 2>/dev/null | grep -q 'mInputShown=true'; }
hide_kb() {
  for _ in 1 2 3; do
    kb_shown || return 0
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
    sleep 1
  done
}
# type into field N with the keyboard closed first, so the tap coordinates are the settled ones
type_field() {
  hide_kb
  tap_edit "$1" || return 1
  sleep 1
  adb shell input text "$2" >/dev/null 2>&1
  sleep 1
  hide_kb
}
field_text() {
  dump_ui
  python3 - "$1" <<'PYX'
import re,sys
n=int(sys.argv[1])
try: x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
except Exception: print(''); raise SystemExit
m=re.findall(r'class="android\.widget\.EditText"[^>]*text="([^"]*)"',x)
if len(m)<=n:
    m=re.findall(r'text="([^"]*)"[^>]*class="android\.widget\.EditText"',x)
print(m[n] if len(m)>n else '<missing>')
PYX
}
fill_signup() {
  adb shell am start -n com.mas.store/.MainActivity --es open signup >/dev/null 2>&1
  sleep 6
  type_field 0 "Mohamed"
  type_field 1 "Salama"
  type_field 2 "22"
  type_field 3 "mohamed.ci@masstore.app"
  type_field 4 "MasStore#2027"
  type_field 5 "MasStore#2027"
  sleep 1
  echo "fields: 0='$(field_text 0)' 1='$(field_text 1)' 2='$(field_text 2)' 3='$(field_text 3)' 4len=$(field_text 4 | wc -m) 5len=$(field_text 5 | wc -m)"
}
has_create_button() {
  dump_ui
  grep -q 'إنشاء الحساب\|Create account' /tmp/ui.xml
}
fill_signup
shot 05-signup-filled
if ! has_create_button; then
  echo "signup screen lost - reopening"
  fill_signup
fi
shot 05b-signup-ready
tap_text "إنشاء الحساب" || tap_text "Create account" || true
sleep 5
if [ -z "$(adb shell "run-as com.mas.store cat /data/data/com.mas.store/shared_prefs/mas_store.xml 2>/dev/null | grep acc_profile")" ]; then
  echo "no profile yet - scrolling and tapping again"
  adb shell input swipe 540 1800 540 1200 300 >/dev/null 2>&1; sleep 2
  tap_text "إنشاء الحساب" || tap_text "Create account" || adb shell input tap 540 2100
  sleep 8
fi
sleep 4
shot 06-account-signed-in
echo "profile: $(adb shell "run-as com.mas.store cat /data/data/com.mas.store/shared_prefs/mas_store.xml 2>/dev/null | grep acc_profile" | head -2)"
echo "account log:"; adb shell logcat -d -s MASACC:I MASACC:E | tail -8 || true

# the store's own update prompt: available now, then forced
adb shell am start -n com.mas.store/.MainActivity --es open home --es upd demo --es upfdays 8 >/dev/null 2>&1
sleep 6
shot 06b-update-available
tap_text "بعدين" || tap_text "Later" || echo "later button not found"
sleep 2
adb shell am start -n com.mas.store/.MainActivity --es open home --es upd demo --es upfdays 0 >/dev/null 2>&1
sleep 6
shot 06c-update-forced
echo "update log:"; adb shell logcat -d -s MasStore:I | tail -4 || true
adb shell am force-stop com.mas.store >/dev/null 2>&1
sleep 2

# light theme, by tapping the real switch in «حسابي»
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 4
tap_text "فاتح" || tap_text "Light" || echo "light switch not found"
sleep 3
adb shell am force-stop com.mas.store >/dev/null 2>&1
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 5
shot 07-account-light
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 5
shot 08-home-light

# English, by tapping the real switch
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 4
tap_text "إنجليزي" || tap_text "English" || echo "language switch not found"
sleep 3
adb shell am force-stop com.mas.store >/dev/null 2>&1
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 5
shot 09-account-light-en
adb shell am start -n com.mas.store/.MainActivity --es open home >/dev/null 2>&1
sleep 5
shot 10-home-light-en

# back to Arabic and dark through the same switches
adb shell am start -n com.mas.store/.MainActivity --es open account >/dev/null 2>&1
sleep 4
tap_text "عربي" || tap_text "Arabic" || echo "arabic switch not found"
sleep 2
tap_text "داكن" || tap_text "Dark" || echo "dark switch not found"
sleep 3
shot 10b-account-dark-ar
# back to Arabic dark for the detail screen
adb shell am start -n com.mas.store/.MainActivity --es open home --es theme dark --es lang ar >/dev/null 2>&1
sleep 6
APP_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&published=eq.true&limit=1" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 6
shot 11-detail-dark
# the install button on the app page: idle, then the widened water fill, then tap to install
adb shell appops set com.mas.store REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
tap_text "تثبيت" || adb shell input tap 940 690
sleep 2
shot 11b-detail-downloading
for i in $(seq 1 24); do
  sleep 10
  dump_ui
  if grep -q "اضغط للتثبيت" /tmp/ui.xml; then echo "ready state after $i"; break; fi
done
shot 11c-detail-ready
adb shell am start -n com.mas.store/.MainActivity --es open downloads >/dev/null 2>&1
sleep 5
shot 12-downloads
adb logcat -d -s AndroidRuntime:E | tail -20
echo "--- ui after signup ---"
dump_ui; grep -o 'text="[^"]*"' /tmp/ui.xml | head -40
ls -l shots
