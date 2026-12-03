#!/usr/bin/env bash
# JitPack builds an extractor commit the first time someone asks for it, which can take several
# minutes; Gradle gives up long before that. This asks for the commit and waits until JitPack
# has it ready (up to 15 minutes). Usage: warm-jitpack.sh <commit hash>
set -euo pipefail
HASH="$1"
URL="https://jitpack.io/com/github/teamnewpipe/NewPipeExtractor/${HASH}/NewPipeExtractor-${HASH}.pom"
for attempt in $(seq 1 30); do
  CODE=$(curl -s -o /dev/null -w '%{http_code}' --max-time 120 "$URL" || echo 000)
  if [ "$CODE" = "200" ]; then echo "JitPack has extractor ${HASH}."; exit 0; fi
  echo "JitPack isn't ready yet (HTTP ${CODE}); waiting (attempt ${attempt}/30)."
  sleep 30
done
echo "::error::JitPack couldn't build extractor commit ${HASH}; see https://jitpack.io/#teamnewpipe/NewPipeExtractor/${HASH}"
exit 1
