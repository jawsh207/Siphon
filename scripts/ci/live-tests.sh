#!/usr/bin/env bash
# Runs the live YouTube tests (LiveYouTubeTest) and tries once more after a minute if they
# fail, since YouTube sometimes refuses a single request for reasons that pass on their own.
# Extra arguments go to Gradle, e.g. -PextractorCommit=<hash> to try an unreleased extractor.
# Exits 0 when the tests pass, 1 when they fail twice. Failures are shown as annotations.
set -uo pipefail

run() {
  ./gradlew :app:testDebugUnitTest --tests 'app.tube.siphon.extract.LiveYouTubeTest' -Plive "$@" \
    --console=plain 2>&1 | tee live.log
}

if run "$@"; then exit 0; fi
echo "Live tests failed; trying once more in 60 seconds."
sleep 60
if run "$@"; then exit 0; fi

grep -E ' > .* FAILED$|AssertionError|SourceException|Exception: ' live.log | head -20 | while IFS= read -r line; do
  echo "::error title=Live YouTube test failed::${line}"
done
exit 1
