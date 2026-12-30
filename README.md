# Siphon

A YouTube app for Android 16 and up, built with Jetpack Compose and Material 3 Expressive, with
the same look as Gallery, Contacts and Dialtone: wallpaper colours, Google Sans Flex and the
same bottom bar.

No account and no Google services. Siphon reads YouTube the way a browser does, through
[NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), and keeps subscriptions,
history and playlists in a database on the phone. There's no sync between devices; the database
is included in Android's backups, and Settings → Backup saves everything to one file and
restores it.

## Screenshots

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="The feed, with channel groups"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Subscriptions, sorted into groups"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="A video's menu, with Watch later">

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="Search"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="200" alt="The feed in dark mode"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="200" alt="A channel">

Taken on an emulator by the Screenshots workflow (`.github/workflows/screenshots.yml`).

## Status

Early. Done so far:

- The app's frame and theme, with the search bar above five tabs: **Home** (continue watching,
  suggestions from what you've watched, and YouTube's gaming, podcast and live
  lists), **Feed**, **Shorts** (from your subscriptions and other channels, with a full-screen swipe viewer; can be turned off in Settings),
  **Subs** and **History**. Tapping the open tab again scrolls it back to the top.
- **Search:** suggestions from YouTube and from your past searches while you type, results for
  videos, channels and playlists with All / Videos / Channels / Playlists filters, and more
  results as you scroll. Past searches can be removed one by one or all at once.
- **Channel pages:** banner, picture, subscribers, description, and Videos, Shorts, Live and
  Playlists tabs that load more as you scroll. Subscribe and unsubscribe (with Undo).
- **Subs tab:** your channels as a list or a grid. Import from NewPipe and export (in
  Settings), both in NewPipe's file format, so subscriptions move between the two apps either way.
- **Watch later:** one tap on a video's page, or from the menu a long press on any video opens,
  with its own row on Home.
- **Not interested:** press and hold a suggestion to hide it, or its whole channel, from Home,
  Shorts, Up next and autoplay. Undo it there, or later in Settings.
- **Channel groups:** sort subscriptions into groups, and look at the feed or the Subs tab one
  group at a time.
- **Icon shortcuts:** Search, Continue watching and Watch later.
- **Playlists:** YouTube playlists with Play all and Shuffle; your own playlists (Save on a
  video's page, listed under History → Playlists) to play, reorder, rename and delete.
- **Settings:** default quality, captions, picture-in-picture, dislikes, SponsorBlock, opening
  YouTube links, Shorts, upload notifications, background refresh interval, import/export,
  backup and restore, watch and search history, the playback log (what played, stream requests
  YouTube refused, playback errors, reloads and stalls, with Copy to share it), about.
- **Sturdier playback:** videos are fetched in pieces the way NewPipe's player asks for them,
  and when YouTube stops accepting a video's address part way through, a fresh one is swapped
  in at once and the video carries on. Downloads cope with YouTube sending a whole file instead
  of a piece.
- **Opening links:** YouTube links tapped in other apps (once "Open supported links" is on for
  Siphon; Settings → Links opens that page) and anything shared to Siphon open the video,
  playlist or channel.
- **Downloads:** save a video (up to 1080p) or its sound from its page; it downloads in the
  background with a progress notification and plays from the phone, offline too. Listed under
  History → Downloads. Kept in Siphon's own folder, so uninstalling removes them.
- **Upload notifications:** after the background refresh, new videos from your subscriptions
  get a notification each (or one summary for more than four).
- **Feed:** uploads from every subscribed channel in the last 90 days, newest first, grouped
  into Today, Yesterday, This week, This month and Older, with New on videos found since you
  last looked, video lengths, and red bars on videos you've started (as on every thumbnail). Pull down to refresh; it also refreshes when opened (if it's been half an hour)
  and in the background about every 3 hours. Shows each video's views.
- **Video page:** the video stays pinned at the top while the title, views, likes and dislikes
  (dislikes estimated by Return YouTube Dislike), date, channel with Subscribe, description,
  comments and Up next scroll under it. Comments and replies open in place of the details.
  Timestamps in descriptions and comments jump the video; YouTube links open in the app.
- **SponsorBlock:** sponsors, self promotion and like-and-subscribe reminders (and, if chosen,
  intros, end cards, previews, filler and non-music parts) marked by SponsorBlock's users are
  skipped, with Undo, or offered with a Skip button. They show in colour on the seek bar. Only a
  four-character hash prefix of the video's id is sent.
- **Chapters:** the seek bar is split at each chapter and names the one under your finger
  while dragging; the chapter playing shows next to the time. A row of chapter cards sits under
  the description, and tapping the chapter name lists them all. YouTube's chapters are used
  when it gives them, otherwise a timestamp list in the description (from 0:00, three or more).
- **Player:** the app's own controls (double-tap to skip 10 seconds) with a settings sheet for
  quality (and audio only), speed, audio track and a sleep timer (15 to 60 minutes, or the end
  of the video); autoplay of Up next; resume where you left off; a mini player
  that keeps the video going while you browse (tap it or drag it up to open the page again); captions (CC); background play with notification and
  lock-screen controls (previous, play/pause, next); picture-in-picture when leaving the app (closing the window stops the video); full screen sideways. Swipe down
  on the video to drag the page away and reveal the screen underneath (or leave full screen). In
  full screen, swipe up or down on the left side for brightness and on the right for volume. Captions are fetched only
  when turned on; if YouTube won't give the track chosen, its transcript is shown instead (and
  a message says so), and otherwise a message says why. Playing a playlist builds a queue:
  tap the playlist banner on the video's page to see it, play any video, reorder or remove.
- The database: subscriptions, feed, watch history with resume positions, playlists and past
  searches. Home's lists are also kept between launches, so Home opens showing what it showed
  last time and downloads less, and while the app runs, video pages, comments, channels,
  searches and playlists seen recently are kept so going back to them is instant.
- **Motion:** screens slide and fade on springs (a video's page rises from below), the tabs
  can be swiped between, the back gesture shrinks the screen as you drag (predictive back), titles on
  Settings and playlists start large and shrink as you scroll, list rows slide when they move,
  the mini player springs in and out, and buttons change shape when pressed.
- Builds, releases and keeping up with YouTube's changes, all in GitHub Actions (below).

Next: whatever comes up.

## Building

There's no need to build locally: every push to `main` builds a test APK ("Siphon Dev",
app id `app.tube.siphon.dev`) in GitHub Actions. To build yourself, use JDK 21 and the Android
SDK, then `./gradlew :app:assembleDev`. Unit tests: `./gradlew :app:testDebugUnitTest`. The live
YouTube tests: add `-Plive`.

Signing uses four repository secrets: `DEV_KEYSTORE_BASE64` and `DEV_KEYSTORE_PASSWORD` (key
alias `siphon-dev`) for test builds, `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEYSTORE_PASSWORD`
(alias `siphon`) for releases. Without the dev key, test builds use a throwaway key; releases
refuse to build without the release key.

## Keeping up with YouTube

YouTube changes its pages often, and NewPipe Extractor releases fixes for that. Siphon picks
these up by itself:

- **Updates:** every three hours a GitHub Actions job (`extractor-update.yml`) looks for a new
  extractor release. Ones that change nothing for YouTube (only SoundCloud, Bandcamp and so on)
  are skipped. Each other one is built, unit-tested and run against the real YouTube; if
  everything passes, it's written into the build and a release goes out. If it fails, an issue
  points at what changed, and it's tried again on the next run.
- **Nightly check:** every night the latest release is run against YouTube. If it's broken and
  the extractor's development branch already has a fix that passes, Siphon ships that commit as
  a hotfix release. If nothing passes, it opens a "YouTube support is broken" issue.
- **Other libraries:** GitHub's Dependabot (`.github/dependabot.yml`) opens updates on Monday
  mornings; they merge themselves once the build and an emulator walk-through pass
  (`dependabot-merge.yml`) and ship with the next release. Updates of the GitHub Actions
  themselves need a token for that (see CONTRIBUTING.md), and otherwise wait for a person.

No outside service or app is needed: it's all GitHub Actions and Dependabot, which are built
into GitHub.

Releases only happen when the live YouTube tests pass and the release APK, shrunk by R8, gets
through a walk-through on an emulator (every tab, Settings, a search and a video's page,
`scripts/ci/smoke-test.sh`) without crashing. The same check runs for a shrunk test build: Build
APK → Run workflow with "Shrunk test build" ticked. YouTube won't give video streams to GitHub's servers, so on those the tests
check everything except playback; to check playback as well, run them on a computer at home
(CONTRIBUTING.md, "Where the live tests run"). Earlier releases stay on the Releases page. CONTRIBUTING.md has the details.

## Permissions

- **Internet:** to reach YouTube, Return YouTube Dislike for dislike counts, and SponsorBlock for parts to skip.
- **Notifications:** for the playback controls, download progress and new uploads; asked the
  first time a video plays.
- **Foreground service and wake lock:** to keep playing with the screen off or the app in the
  background, and to let a download finish with the app closed.
- **Network state:** so downloads and the feed refresh wait for a connection.

## Zapstore

Siphon is set up for [Zapstore](https://zapstore.dev), the Nostr app store. `zapstore.yaml` is
the listing: where releases come from (each GitHub release's signed `siphon-release.apk` and its notes)
and the text the store shows.

Releases reach Zapstore through **Actions › Zapstore publish**, run from a phone after each
release. It needs a signer app that holds your Nostr key, such as Amber or nsec.app:

1. In the signer, make a bunker connection and copy its `bunker://` link.
2. Here, under **Settings › Secrets and variables › Actions**, add it as a secret named
   `SIGN_WITH`. The same link works for every app and every run.
3. Open **Actions › Zapstore publish › Run workflow**, give your `npub` and run it. Keep the
   signer open: it asks you to approve the connection, within three minutes, then each
   signature.

The first run also claims the app for your key, signing Zapstore's claim with the release key
from this repository's secrets; the key never leaves the run. A claim lasts about two years.
The run builds Zapstore's own publishing tool, zsp, with one added file that signs the claim and a
small patch that keeps a relay that is down from blocking the request to your signer (both in
`scripts/ci/zapstore`). The listing shows on zapstore.dev a few minutes after a run. **Dry run** checks everything
(listing, APK, claim) without a signer and sends nothing.

**Zapstore claim** does the claim alone, for the **Claim this app** button on zapstore.dev:
paste the message it asks you to sign into **Actions › Zapstore claim › Run workflow**, then
copy the `signature:` and `cert:` lines from the run's summary back into the claim dialog.

## License

GPL-3.0-or-later, because NewPipe Extractor is GPL. See LICENSE and NOTICE.
