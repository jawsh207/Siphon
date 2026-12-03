#!/usr/bin/env bash
# Prints which NewPipe Extractor a commit builds with: the hotfix commit from
# extractor-hotfix.txt if that file exists there, otherwise the release from
# gradle/libs.versions.toml. Usage: extractor-at.sh <git ref>
set -euo pipefail
REF="$1"
HOTFIX=$(git show "$REF:extractor-hotfix.txt" 2>/dev/null | grep -v '^#' | grep -m1 -E '[0-9a-f]{7,}' | tr -d '[:space:]' || true)
if [ -n "$HOTFIX" ]; then echo "$HOTFIX"; exit 0; fi
git show "$REF:gradle/libs.versions.toml" | grep -E '^newpipeExtractor *=' | sed -E 's/.*"(.*)".*/\1/'
