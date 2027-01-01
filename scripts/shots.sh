#!/usr/bin/env bash
set -uo pipefail
mkdir -p shots
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }

adb wait-for-device
for i in $(seq 1 90); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 3

adb install -r dist/MAS-STORE-1.0.0.apk
adb install -r dist/MAS-ADMIN-1.0.0.apk

# a stable app id for the detail screen
APP_ID=$(curl -sS "$SUPABASE_URL/rest/v1/apps?select=id&published=eq.true&limit=1" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d[0]['id'] if d else '')")
echo "app id: $APP_ID"

adb shell am start -n com.mas.store/.MainActivity >/dev/null 2>&1
sleep 9
shot 01-store-home
adb shell input swipe 500 1600 500 600 300 >/dev/null 2>&1
sleep 2
shot 02-store-scroll

adb shell am start -n com.mas.store/.MainActivity --es open detail --es app "$APP_ID" >/dev/null 2>&1
sleep 5
shot 03-app-detail
adb shell input swipe 500 1600 500 700 300 >/dev/null 2>&1
sleep 2
shot 04-app-detail-scroll

adb shell am start -n com.mas.store/.MainActivity --es open updates >/dev/null 2>&1
sleep 4
shot 05-updates
adb shell am start -n com.mas.store/.MainActivity --es open search >/dev/null 2>&1
sleep 4
shot 06-search
adb shell am start -n com.mas.store/.MainActivity --es open developers >/dev/null 2>&1
sleep 4
shot 07-developers
adb shell am start -n com.mas.store/.MainActivity --es open downloads >/dev/null 2>&1
sleep 4
shot 08-downloads

# admin: bootstrap a key, then open straight into the dashboard
TOKEN=$(curl -sS -X POST "$SUPABASE_URL/rest/v1/rpc/admin_bootstrap" \
  -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" -H "Content-Type: application/json" \
  -d "{\"p_key\":\"$ADMIN_KEY\"}" | tr -d '"')
echo "admin token length: ${#TOKEN}"
adb shell am start -n com.mas.store.admin/.MainActivity --es admin_token "$TOKEN" >/dev/null 2>&1
sleep 7
shot 09-admin-home
adb shell am start -n com.mas.store.admin/.MainActivity --es admin_token "$TOKEN" --es open apps >/dev/null 2>&1
sleep 4
shot 10-admin-apps
ls -l shots
