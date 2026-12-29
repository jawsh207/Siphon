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

# Prints the centre of the first on-screen element whose text or description is exactly $1, as
# "x y". With "containing TEXT", one whose text contains TEXT; with "below TEXT", the first text
# under the one that says TEXT. NTH=2 before it means the second match, and so on.
find_node() {
  adb shell uiautomator dump "$DUMP" > /dev/null 2>&1 || return 1
  adb exec-out cat "$DUMP" > "$OUT/ui.xml" 2> /dev/null || return 1
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import os, re, sys, xml.etree.ElementTree as ET
path, mode = sys.argv[1], sys.argv[2]
try:
    nodes = list(ET.parse(path).iter("node"))
except ET.ParseError:
    sys.exit(1)
wanted, under = int(os.environ.get("NTH") or 1), None
for n in nodes:
    m = re.findall(r"\d+", n.get("bounds", ""))
    if len(m) != 4:
        continue
    x1, y1, x2, y2 = map(int, m)
    text = n.get("text") or ""
    if mode == "below":
        hit = under is not None and bool(text) and y1 >= under
        if under is None and text == sys.argv[3]:
            under = y2
    else:
        hit = sys.argv[3] in text if mode == "containing" else mode in (text, n.get("content-desc"))
    wanted -= hit
    if hit and wanted == 0:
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

# Presses and holds what find_node finds.
hold() {
  local at
  if at=$(find_node "$@"); then
    adb shell input swipe $at $at 1000
    echo "Held: $*"
    sleep 2
    return 0
  fi
  echo "::warning title=Screenshots::Couldn't find \"$*\" to hold; skipped that step."
  return 1
}

back() {
  adb shell input keyevent KEYCODE_BACK
  sleep 2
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
  adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile hide > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false > /dev/null
}
PKG=app.tube.siphon

adb install "$APK" || { echo "::error::Couldn't install the APK."; exit 1; }
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
demo_mode
adb shell am start -W -n "$PKG/.MainActivity" > /dev/null
sleep 15

# Search for a channel, save its first videos to Watch later, and subscribe to it.
subscribe() { # search words, channel name
  tap "Search YouTube" || return 1
  sleep 3
  adb shell input text "$1"
  adb shell input keyevent KEYCODE_ENTER
  sleep 10
  if [ "${3:-}" = shoot ]; then
    shot search
    if hold containing " views"; then
      shot video-menu
      tap "Watch later" || back
      sleep 2
    fi
  fi
  if tap containing "$2"; then
    sleep 8
    if [ "${3:-}" = shoot ]; then shot channel; fi
    tap Subscribe && sleep 2
    NTH=2 hold containing " views" && { tap "Watch later" || back; } && sleep 2
    back
  fi
  back
}
subscribe nasa NASA shoot
subscribe "european%sspace%sagency" "European Space Agency"
subscribe kurzgesagt Kurzgesagt
subscribe veritasium Veritasium
subscribe "smarter%severy%sday" SmarterEveryDay

# Two groups of channels.
group() { # name, then the channels in it
  tap "New group" || return 1
  sleep 2
  tap Name
  adb shell input text "$1"
  tap Save
  sleep 3
  shift
  for channel in "$@"; do tap containing "$channel" && sleep 1; done
  back
}
if tap Subs; then
  sleep 4
  group Space NASA "European Space Agency"
  group Science Kurzgesagt Veritasium SmarterEveryDay
  sleep 1
  tap All && sleep 2
  shot subscriptions
fi

if tap Feed; then
  sleep 4
  adb shell input swipe 540 800 540 1700 300
  sleep 25
  shot feed
fi
# What Home suggests comes from what's been watched, so open a video or two if YouTube allows it.
if tap Home; then
  sleep 5
  if tap below "Watch later"; then
    sleep 15
    shot video
    back
    sleep 5
  fi
  shot home
fi
tap Shorts && sleep 20 && shot shorts
if tap Settings; then
  sleep 3
  shot settings
  back
fi

adb shell cmd uimode night yes
sleep 4
tap Home && sleep 6 && shot home-dark
tap Feed && sleep 6 && shot feed-dark
adb shell cmd uimode night no

ls -la "$OUT"/*.png
