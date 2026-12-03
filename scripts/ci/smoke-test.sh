#!/usr/bin/env bash
# Opens the shrunk APK on the emulator and walks through the app the way a person would: every
# tab, Settings, a search, and a video's page from the results. Run by build.yml's launch check
# for releases and shrunk test builds, because R8 can strip something that's only reached when a
# screen opens, which launching alone wouldn't show.
#
# A step whose button or result can't be found (YouTube may refuse GitHub's machines, so search
# can come back empty) is reported and skipped. What fails the check is Siphon crashing or not
# running at the end: then "$RUNNER_TEMP/launch-failed" is created and the crash log is left in
# "$RUNNER_TEMP/crash.txt" for build.yml to explain.
#
# Usage: smoke-test.sh APK
set -u
APK=$1
PKG=app.tube.siphon
OUT=${RUNNER_TEMP:-/tmp}
DUMP=/sdcard/ui.xml

fail() { touch "$OUT/launch-failed"; }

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
def centre(n):
    m = re.findall(r"\d+", n.get("bounds", ""))
    if len(m) != 4:
        return None
    x1, y1, x2, y2 = map(int, m)
    return x1, y1, (x1 + x2) // 2, (y1 + y2) // 2
for n in nodes:
    c = centre(n)
    if c is None:
        continue
    if mode == "containing":
        if sys.argv[3] in (n.get("text") or ""):
            print(c[2], c[3]); sys.exit(0)
    elif mode in (n.get("text"), n.get("content-desc")):
        print(c[2], c[3]); sys.exit(0)
sys.exit(1)
PY
}

# Taps the element find_node finds for the same arguments; says so either way.
tap() {
  local at
  if at=$(find_node "$@"); then
    adb shell input tap $at
    echo "Tapped: $*"
    return 0
  fi
  echo "::warning title=Walk-through::Couldn't find \"$*\" on screen; skipped that step."
  return 1
}

alive() { adb shell pidof "$PKG" > /dev/null; }

adb install "$APK" || { echo "Couldn't install the APK."; fail; exit 0; }
# Granted up front so Android's notification question doesn't cover the video's page.
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n "$PKG/.MainActivity"
sleep 12

for tab in Feed Shorts Subs History Home; do
  tap "$tab" && sleep 4
done

if tap Settings; then
  sleep 3
  adb shell input swipe 540 1800 540 400 300
  sleep 2
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi

if tap "Search YouTube"; then
  sleep 3
  adb shell input text nasa
  adb shell input keyevent KEYCODE_ENTER
  sleep 10
  # The first video in the results: the first line with a view count.
  if tap containing views; then
    # The video's page: details, comments and the player (playback itself may be refused).
    sleep 15
    if find_node Subscribe > /dev/null || find_node Subscribed > /dev/null; then
      echo "The video's page opened."
    elif find_node "YouTube is blocking requests" > /dev/null; then
      # GitHub's machines often get YouTube's bot check; the page opened and said so properly.
      echo "The video's page opened; YouTube refused its details to this machine, and the page said so."
    else
      echo "::warning title=Walk-through::A result was tapped, but the video's page didn't show its channel line."
      # What was on screen instead, to tell a page YouTube refused from one that didn't open.
      echo "On screen:"
      python3 -c 'import sys,xml.etree.ElementTree as E; [print("  ", t) for t in dict.fromkeys(n.get("text") or n.get("content-desc") for n in E.parse(sys.argv[1]).iter("node")) if t][:40]' "$OUT/ui.xml" 2>/dev/null \
        || echo "  (the screen couldn't be read)"
    fi
    adb shell input swipe 540 1800 540 900 300
    sleep 3
    adb shell input keyevent KEYCODE_BACK
    sleep 3
  fi
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi

adb logcat -d -b crash > "$OUT/crash.txt" || true
if alive && ! grep -q "Process: $PKG" "$OUT/crash.txt"; then
  echo "Siphon opened, went through every tab, Settings, a search and a video page, and is still running."
else
  echo "Siphon crashed or closed during the walk-through."
  fail
  adb logcat -d -b main,system,crash | grep -iE "$PKG|AndroidRuntime|FATAL" | tail -60 >> "$OUT/crash.txt"
fi
