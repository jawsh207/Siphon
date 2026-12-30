# Contributing

See README.md for the build setup.

## Commits

Commit as the repo owner, `jawsh207 <76641448+jawsh207@users.noreply.github.com>`, with no
co-author trailers or session links. Don't credit any tools or services in files, commit
messages, release notes or pull requests.

## Code

- Kotlin and Jetpack Compose, Material 3 Expressive (material3 1.5). Android 16 and up.
- GPL-3.0-or-later. Code from Gallery, Contacts and Dialtone (Apache 2.0, same owner) can be
  reused; Apache 2.0 code can go into a GPL-3.0 app.
- Keep the look in step with Gallery, Contacts and Dialtone: theme, fonts and bottom bar should
  match.
- No Google services: no Play Services, Firebase or Google sign-in. Reaching YouTube itself is
  the point of the app; nothing else of Google's is used.
- **NewPipe Extractor stays in `extract/`.** Nothing outside `app/src/main/java/app/tube/siphon/extract/`
  imports `org.schabi.newpipe`; everything else uses `VideoSource` and the app's own types in
  `Models.kt`. CI fails the build otherwise. This keeps extractor API changes to one place.
- The database has no destructive migrations: raising its version needs a real migration, and
  the schema Room writes to `app/schemas` is kept in the repository: the build commits a new
  version's when it reaches main, and fails if a version already there changes. (It's also the
  "database-schema" artifact.)

## Documentation

Describing the code is part of every change, not a follow-up:

- Every Kotlin file, and every class, object, interface and function in it that isn't private,
  starts with a `/** … */` description: in plain words, what it is and why it's there, plus
  anything surprising.
- When you change code, re-read its description and fix anything the change made wrong.
- Comments inside functions explain why, not what. Don't narrate the lines.
- Describe only what the code does. Check each claim against the code.
- Update `README.md` when a change affects building, installing, permissions or how a feature
  behaves.
- Update `docs/HOW-IT-WORKS.md` in the same commit when a change adds, removes, renames or
  moves a feature, screen, setting, permission or file. Keep it free of code and keep its tables
  accurate.

`python3 scripts/check-docs.py` lists anything missing a description. CI runs it on every build.

## Tests

Logic that doesn't need a phone (merging, parsing, choosing) lives in plain functions with unit
tests in `app/src/test`; add or update them with the logic. Run them with
`./gradlew :app:testDebugUnitTest`.

`LiveYouTubeTest` checks the real YouTube: search, suggestions, a channel and its tabs, the RSS
feed, a video's streams (and that one actually downloads) and comments. It's skipped unless
Gradle gets `-Plive`. When something the app relies on is added to `VideoSource`, add a check
for it here, since this test is what decides whether automatic updates and releases go out.

## Releases

When the owner says "Build release":

1. Collect the changes since the last release: `git log --format=%s origin/release..main`.
2. In `version.txt`, raise line 1 (version code: today's date as YYYYMMDD, or +1 if that is not
   higher) and line 2 (version name, MAJOR.MINOR.PATCH: new features bump the minor number and
   reset the patch; fixes only bump the patch; major only when asked).
3. Add a `## <version name>` section at the top of the sections in `CHANGELOG.md`, in plain,
   user-facing words, grouped by area.
4. Commit, push `main`, then `git push origin main:release`. CI runs the live YouTube tests,
   builds, signs, walks through the release APK on an emulator (`scripts/ci/smoke-test.sh`), tags `v<version>` and publishes.

The **Build release** workflow in the Actions tab does the same, writing the notes from commit
titles, after checking YouTube works first. The first release uses the version already in
`version.txt`.

## Automatic releases

These run without anyone pressing a button, and never publish unless the live YouTube tests
pass and the release opens on the emulator:

- **Extractor updates** (`extractor-update.yml`): every three hours, looks for a new NewPipe
  Extractor release and runs the live YouTube tests (which compile and unit-test the app) with
  it. A release that changes nothing for YouTube since the version in use is skipped
  (`scripts/ci/extractor-changes.sh` decides; other services, tests and library updates don't
  count, code the services share does). To take one anyway, run the workflow by hand and tick
  "Take the newest release even if it changes nothing for YouTube". If the tests pass, it writes
  the version into `gradle/libs.versions.toml` on main and makes a patch release with the note
  "Updates YouTube support". If not, it opens an issue for that version linking the extractor's changes and NewPipe's own update commits, and tries again next
  run; the issue closes itself once that version or a newer one is in use.
  Changing the version by hand on main releases it too (`auto-release.yml`).
- **Nightly check** (`youtube-check.yml`): runs the live tests against the latest release. If
  they fail, it tries the newest commit on the extractor's `dev` branch (JitPack builds it). If
  that passes, it writes the commit to `extractor-hotfix.txt` on main and releases. If not, it
  opens a "YouTube support is broken" issue, and closes it once things pass again. It also
  releases an extractor update that reached main without being released.
- **Hotfix pins** (`extractor-hotfix.txt`): while the file exists, builds use that extractor
  commit instead of the version in `gradle/libs.versions.toml`. It's removed automatically when
  a tagged extractor release that contains the commit is adopted. To try a commit by hand:
  `./gradlew :app:testDebugUnitTest -Plive -PextractorCommit=<first 10 characters of the hash>`.
- **Other dependencies** (`.github/dependabot.yml`, `dependabot-merge.yml`): Dependabot opens
  updates on Monday mornings. They're squashed into main once the build passes, major ones
  included (for these, the shrunk build and the emulator walk-through run too, so an update that
  crashes the app isn't merged), and go out with the next release. One that fails stays open.
- **Updates of GitHub Actions** merge the same way only if the repository has a `MERGE_TOKEN`
  secret, because GitHub doesn't let a workflow's own token change workflow files. Make a
  fine-grained personal access token (GitHub → Settings → Developer settings) for this repository
  with "Contents" and "Workflows" set to read and write, and add it under the repository's
  Settings → Secrets and variables → Actions. Without it, or once it expires, these wait for a
  person.

Automatic releases say "Automatic release." at the top of their notes.

### Where the live tests run

YouTube asks machines in data centres, GitHub's included, to "sign in to confirm you're not a
bot" before it gives out a video's streams, and now and then answers them with a web page
instead of data. On GitHub's machines the playback check is therefore skipped (and the comments
check, when YouTube turns it away too), reported as "Not checked"; search, suggestions, channels
and the feed are still checked. That means a YouTube change that only breaks playback isn't
caught there. The app itself shows the same kind of refusal as "YouTube is blocking requests",
not as YouTube having changed.

To check playback too, run the live tests on a machine with a home connection (any always-on
Linux or Mac computer): add it as a self-hosted runner (Settings → Actions → Runners → New
self-hosted runner), then set the repository variable `LIVE_RUNNER` to `self-hosted` (Settings →
Secrets and variables → Actions → Variables). Every live test run (`live-tests.yml`) then uses
it; the Android SDK is installed there on first use. Pull requests from forks never run the live
tests, so nobody else's code runs on that machine.

To check by hand, run the **Build APK** workflow from the Actions tab: tick "Also run the live
YouTube tests" to test against YouTube, or "Shrunk test build" to build the release variant
with the dev key and walk through it on an emulator (every tab, Settings, a search, a video page), without publishing anything.
