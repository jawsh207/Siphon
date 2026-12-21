#!/usr/bin/env bash
# Runs the live YouTube tests (LiveYouTubeTest) and tries once more after a minute if they
# fail, since YouTube sometimes refuses a single request for reasons that pass on their own.
# Extra arguments go to Gradle, e.g. -PextractorCommit=<hash> to try an unreleased extractor.
# Exits 0 when the tests pass, 1 when they fail twice. Failures are shown as annotations.
#
# Checks YouTube refused with its "confirm you're not a bot" page (it does this to data-centre
# machines such as GitHub's) are skipped by the tests; this reports them as a warning and sets
# the step output playback_checked=false, so it's clear what wasn't tested.
set -uo pipefail
RESULTS=app/build/test-results/testDebugUnitTest/TEST-app.tube.siphon.extract.LiveYouTubeTest.xml

report() {
  local checked=true
  if [ -f "$RESULTS" ] && grep -q 'BLOCKED:' "$RESULTS"; then
    # Which checks YouTube refused, by test name.
    local skipped
    skipped=$(python3 -c "
import sys, xml.etree.ElementTree as ET
names=[c.get('name') for c in ET.parse(sys.argv[1]).getroot().iter('testcase') if any('BLOCKED:' in (s.get('message') or '') for s in c.iter('skipped'))]
print(', '.join(names))" "$RESULTS")
    if echo "$skipped" | grep -q videoStreamsDownload; then checked=false; fi
    echo "::warning title=Not checked: ${skipped}::YouTube turned this machine away for these checks (it does this to data centres), so they weren't tested. Run the live tests on a self-hosted runner at home to check them (see CONTRIBUTING.md)."
  fi
  [ -n "${GITHUB_OUTPUT:-}" ] && echo "playback_checked=$checked" >> "$GITHUB_OUTPUT"
  if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
    echo "Live YouTube tests passed. Playback checked: $checked." >> "$GITHUB_STEP_SUMMARY"
  fi
}

run() {
  ./gradlew :app:testDebugUnitTest --tests 'app.tube.siphon.extract.LiveYouTubeTest' -Plive "$@" \
    --console=plain 2>&1 | tee live.log
}

if run "$@"; then report; exit 0; fi
echo "Live tests failed; trying once more in 60 seconds."
sleep 60
if run "$@"; then report; exit 0; fi

grep -E ' > .* FAILED$' live.log | head -20 | while IFS= read -r line; do
  echo "::error title=Live YouTube test failed::${line}"
done
# Why the build itself failed, if it did (code that doesn't fit the extractor, or a library that
# couldn't be downloaded).
grep -E '^e: |^ *> (Could not|Received status code)' live.log | sort -u | head -8 | while IFS= read -r line; do
  echo "::error title=Build failed::${line}"
done
# The full reasons (including the extractor's own message, such as where YouTube redirected).
if [ -f "$RESULTS" ]; then
  python3 - "$RESULTS" <<'PY'
import sys, xml.etree.ElementTree as ET
for case in ET.parse(sys.argv[1]).getroot().iter("testcase"):
    for failure in case.iter("failure"):
        causes = [l.strip() for l in (failure.text or "").splitlines() if l.strip().startswith("Caused by") or l.strip().startswith("app.tube")]
        text = (failure.get("message") or "") + " | " + " | ".join(causes[:4])
        print(f"::error title={case.get('name')}::{text[:900]}")
PY
fi
exit 1
