#!/usr/bin/env bash
# Takes the store screenshots of Siphon on an Android emulator, run by the Screenshots workflow:
# each main screen, saved as a numbered PNG in "$RUNNER_TEMP/shots". Everything shown comes from
# YouTube at the time of the run, and YouTube may refuse GitHub's machines, so the pictures are
# checked by eye before they're kept. A step whose button can't be found is reported and skipped.
#
# Usage: screenshots.sh APK
set -u
APK=$1
OUT=${RUNNER_TEMP:-/tmp}/shots
mkdir -p "$OUT"
DUMP=/sdcard/ui.xml
N=0

# Prints the centre of the first on-screen element whose text or description is exactly $1 (or,
# with "containing TEXT", whose text contains TEXT), as "x y".
find_node() {
  adb shell uiautomator dump "$DUMP" > /dev/null 2>&1 || return 1
  adb exec-out cat "$DUMP" > "$OUT/ui.xml" 2> /dev/null || return 1
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode = sys.argv[1], sys.argv[2]
try:
    nodes = list(ET.parse(path).iter("node"))
except ET.ParseError:
    sys.exit(1)
for n in nodes:
    m = re.findall(r"\d+", n.get("bounds", ""))
    if len(m) != 4:
        continue
    x1, y1, x2, y2 = map(int, m)
    hit = (sys.argv[3] in (n.get("text") or "")) if mode == "containing" else mode in (n.get("text"), n.get("content-desc"))
    if hit:
        print((x1 + x2) // 2, (y1 + y2) // 2); sys.exit(0)
sys.exit(1)
PY
}

# Taps what find_node finds; says so either way.
tap() {
  local at
  if at=$(find_node "$@"); then
    adb shell input tap $at
    echo "Tapped: $*"
    return 0
  fi
  echo "::warning title=Screenshots::Couldn't find \"$*\" on screen; skipped that step."
  return 1
}

# Saves the screen as the next numbered picture, named after what it shows.
shot() {
  N=$((N + 1))
  local file
  file=$(printf '%s/%02d-%s.png' "$OUT" "$N" "$1")
  adb exec-out screencap -p > "$file"
  echo "Saved $(basename "$file")"
}

# A tidy status bar, as in store pictures: full battery and signal, no notification icons. The
# clock is left real, so it agrees with any time the app shows.
demo_mode() {
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e datatype none -e level 4 > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false > /dev/null
}
PKG=app.tube.siphon

adb install "$APK" || { echo "::error::Couldn't install the APK."; exit 1; }
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
demo_mode
adb shell am start -W -n "$PKG/.MainActivity" > /dev/null
sleep 15
# A fresh install has watched nothing, so Home opens on For you with nothing in it; the gaming list has more to show.
tap Gaming && sleep 8 && shot home

# Search, then a channel page, subscribed to; two more channels fill the feed.
subscribe() { # search words, channel name
  tap "Search YouTube" || return 1
  sleep 3
  adb shell input text "$1"
  adb shell input keyevent KEYCODE_ENTER
  sleep 10
  [ "${3:-}" = shoot ] && shot search
  if tap containing "$2"; then
    sleep 8
    [ "${3:-}" = shoot ] && shot channel
    tap Subscribe && sleep 2
    adb shell input keyevent KEYCODE_BACK
    sleep 2
  fi
  adb shell input keyevent KEYCODE_BACK
  sleep 2
}
subscribe nasa NASA shoot
subscribe veritasium Veritasium
subscribe kurzgesagt Kurzgesagt

if tap Feed; then
  sleep 4
  adb shell input swipe 540 700 540 1600 300
  sleep 20
  shot feed
fi
tap Subs && sleep 4 && shot subscriptions
if tap Settings; then
  sleep 3
  shot settings
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi

adb shell cmd uimode night yes
sleep 4
tap Feed && sleep 6 && shot feed-dark
adb shell cmd uimode night no

ls -la "$OUT"/*.png
