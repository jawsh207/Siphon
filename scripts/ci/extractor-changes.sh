#!/usr/bin/env bash
# Prints the files that differ between two NewPipe Extractor versions and matter to YouTube, one
# per line; prints nothing when the newer one has nothing for YouTube. The extractor also reads
# SoundCloud, Bandcamp, PeerTube and media.ccc.de, and some of its releases only fix those.
#
# Counted: the extractor's YouTube code, the code all its services share, and its reader of
# dates such as "3 days ago". Not counted: the other services, tests, build files, updates of
# the libraries it uses, and changes to spacing only. A folder this doesn't know counts, so
# something new is never skipped by mistake.
#
# Compared with git rather than GitHub's compare API, which lists 300 files at most (a release
# can change more than that in its tests alone).
#
# Usage: extractor-changes.sh <older tag> <newer tag>
set -euo pipefail
OLD="$1"
NEW="$2"
DIR=$(mktemp -d)
trap 'rm -rf "$DIR"' EXIT
git init -q --bare "$DIR"
git -C "$DIR" remote add origin https://github.com/TeamNewPipe/NewPipeExtractor
# Only the two versions, and file contents only when they're compared.
git -C "$DIR" fetch -q --depth 1 --filter=blob:none origin "refs/tags/$OLD:refs/tags/$OLD" "refs/tags/$NEW:refs/tags/$NEW"
git -C "$DIR" diff --numstat --no-renames --ignore-all-space --ignore-blank-lines "$OLD" "$NEW" -- \
  extractor/src/main timeago-parser/src/main \
  ':(exclude,glob)**/extractor/services/bandcamp/**' \
  ':(exclude,glob)**/extractor/services/media_ccc/**' \
  ':(exclude,glob)**/extractor/services/peertube/**' \
  ':(exclude,glob)**/extractor/services/soundcloud/**' \
  | awk -F '\t' '!($1 == "0" && $2 == "0") { print $3 }'
