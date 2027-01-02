#!/usr/bin/env bash
# Capture real screenshots of one catalogue app on a fresh emulator.
# Usage: bash scripts/app_shots.sh alsalah|masareef|horror
set -uo pipefail
mkdir -p shots

ADB_BIN=$(command -v adb || echo adb)
adb() { timeout 150 "$ADB_BIN" "$@"; }
device_alive() { adb devices 2>/dev/null | grep -q "emulator-5554"; }
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }

APP="${1:-}"

wait_boot() {
  adb wait-for-device
  for i in $(seq 1 120); do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
    sleep 2
  done
  adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
  adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
  adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true
  adb shell svc power stayon true >/dev/null 2>&1 || true
}

case "$APP" in
  alsalah)
    PKG=com.mas.alsalah
    URL="https://github.com/mas2026zoom-dotcom/-/releases/download/v3.2.5/al-salah-3.2.5.apk"
    ;;
  masareef)
    adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 12
    shot app-masareef-1
    # focus the name field (tap twice: the WebView needs the second one to raise the keyboard)
    adb shell input tap 540 870 >/dev/null 2>&1
    sleep 2
    adb shell input tap 540 870 >/dev/null 2>&1
    sleep 3
    adb shell input keyboard text "Mohamed" >/dev/null 2>&1 || adb shell input text "Mohamed" >/dev/null 2>&1
    sleep 3
    shot app-masareef-2
    adb shell input keyevent 111 >/dev/null 2>&1
    sleep 2
    adb shell input tap 540 1080 >/dev/null 2>&1
    sleep 5
    shot app-masareef-3
    # second step: the monthly amount
    adb shell input tap 540 606 >/dev/null 2>&1
    sleep 2
    adb shell input tap 540 606 >/dev/null 2>&1
    sleep 3
    adb shell input keyboard text "8000" >/dev/null 2>&1 || adb shell input text "8000" >/dev/null 2>&1
    sleep 3
    adb shell input keyevent 111 >/dev/null 2>&1
    sleep 2
    shot app-masareef-4
    adb shell input tap 540 750 >/dev/null 2>&1
    sleep 5
    shot app-masareef-5
    adb shell input tap 540 1080 >/dev/null 2>&1
    sleep 4
    shot app-masareef-6
    n=7
    for x in 340 550 750 930; do
      adb shell input tap "$x" 2170 >/dev/null 2>&1
      sleep 4
      shot "app-masareef-$n"
      n=$((n+1))
    done
    ;;
  horror)
    PKG=com.mohamed.horrorhouse
    URL="https://github.com/mas2026zoom-dotcom/-/releases/download/horror-4.1.6/horror-house-4.1.6.apk"
    ;;
  *)
    echo "unknown app: $APP"; exit 2
    ;;
esac

wait_boot
echo "device: $(adb devices | tail -2 | head -1)"
curl -sSL --max-time 420 -o /tmp/app.apk "$URL"
echo "apk bytes: $(stat -c%s /tmp/app.apk)"
adb install -r /tmp/app.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
if ! adb shell pm list packages 2>/dev/null | grep -q "package:$PKG"; then
  echo "$PKG did not install"; exit 1
fi

case "$APP" in
  alsalah)
    adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 12
    shot app-alsalah-1
    n=2
    for x in 340 550 750 930; do
      adb shell input tap "$x" 2170 >/dev/null 2>&1
      sleep 5
      shot "app-alsalah-$n"
      n=$((n+1))
    done
    ;;
  masareef)
    adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 12
    shot app-masareef-1
    adb shell input tap 540 868 >/dev/null 2>&1
    sleep 2
    adb shell input text "Mohamed" >/dev/null 2>&1
    sleep 2
    adb shell input keyevent 111 >/dev/null 2>&1
    sleep 2
    shot app-masareef-2
    adb shell input tap 540 1082 >/dev/null 2>&1
    sleep 4
    shot app-masareef-3
    adb shell input tap 540 606 >/dev/null 2>&1
    sleep 2
    adb shell input text "8000" >/dev/null 2>&1
    sleep 2
    adb shell input keyevent 111 >/dev/null 2>&1
    sleep 2
    adb shell input tap 540 750 >/dev/null 2>&1
    sleep 4
    shot app-masareef-4
    adb shell input tap 540 1082 >/dev/null 2>&1
    sleep 4
    shot app-masareef-5
    n=6
    for x in 340 550 750 930; do
      adb shell input tap "$x" 2170 >/dev/null 2>&1
      sleep 4
      shot "app-masareef-$n"
      n=$((n+1))
    done
    ;;
  horror)
    adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 20
    adb shell input tap 1560 533 >/dev/null 2>&1
    sleep 5
    shot app-horror-1
    adb shell input tap 1360 728 >/dev/null 2>&1
    sleep 12
    shot app-horror-2
    n=3
    while [ $n -le 5 ]; do
      adb shell input tap 1200 700 >/dev/null 2>&1
      sleep 9
      shot "app-horror-$n"
      n=$((n+1))
    done
    ;;
esac

echo "captured:"; ls -l shots/app-*.png | awk '{print $5, $9}'
for f in shots/app-*.png; do
  [ -s "$f" ] || { echo "skipping empty $f"; continue; }
  name=$(basename "$f")
  curl -sS -X POST "$SUPABASE_URL/storage/v1/object/store/shots/$name" \
    -H "apikey: $SUPABASE_ANON" -H "Authorization: Bearer $SUPABASE_ANON" \
    -H "Content-Type: image/png" -H "x-upsert: true" --data-binary @"$f" -o /dev/null \
    -w "$name %{http_code}\n" || echo "upload failed: $name"
done
