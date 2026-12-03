# How Siphon works

A plain-language guide to the app: what each part does and where it lives in the code. No
programming knowledge needed. File paths are inside `app/src/main/java/app/tube/siphon/`.

## The big picture

YouTube has no way in for apps without an account and an API key, and the official one can't
play videos. Siphon instead reads YouTube's pages the way a web browser does, using
**NewPipe Extractor**, a library made by the NewPipe project. The extractor knows how YouTube's
pages are laid out and turns them into titles, channels, comments and playable streams.

YouTube changes those pages now and then, which breaks the extractor until NewPipe releases a
fix. Siphon is built so that fixes arrive without anyone touching the code: all the code that
talks to the extractor is in one place (`extract/`), and GitHub Actions updates, tests and
releases the app by itself (see "Keeping up with YouTube" below).

There's no account. Subscriptions, history and playlists are kept in a database on the phone,
so they don't sync between devices, but they are included in Android's backups.

## Screens

| Screen | What it's for | File |
| --- | --- | --- |
| Feed tab | Placeholder: will list new videos from subscribed channels | `ui/SiphonApp.kt` |
| Subscriptions tab | Placeholder: will list subscribed channels | `ui/SiphonApp.kt` |
| Library tab | Placeholder: will hold history and playlists | `ui/SiphonApp.kt` |

The look (wallpaper colours, Google Sans Flex, page and card colours) is in `ui/theme/Theme.kt`
and the bottom bar in `ui/components/BottomBar.kt`, both the same as in Gallery, Contacts and
Dialtone.

## Reading YouTube

| Job | File |
| --- | --- |
| The list of everything the app asks of YouTube | `extract/VideoSource.kt` |
| The app's own description of videos, channels, comments and streams | `extract/Models.kt` |
| Doing those jobs with NewPipe Extractor, and explaining failures | `extract/NewPipeSource.kt` |
| Turning the extractor's results into the app's own | `extract/Mapping.kt` |
| Sending the extractor's web requests | `extract/HttpDownloader.kt` |
| Choosing which size of thumbnail to load | `extract/Images.kt` |
| Recognising video and channel addresses | `extract/YouTubeIds.kt` |

When something fails, the app can tell apart: no connection, YouTube blocking requests for a
while, a video that can't be watched (private, age-restricted, region-locked, paid) and YouTube
having changed its pages.

The feed uses each channel's **RSS feed**, a simple list of its latest 15 or so uploads that
YouTube has offered for years. It's fast and rarely affected by YouTube's changes, but doesn't
include video lengths.

## What's kept on the phone

The database file is `siphon.db` (`data/SiphonDatabase.kt`, tables in `data/Entities.kt`,
reading and writing in `data/Daos.kt`).

| Table | What it holds |
| --- | --- |
| Subscriptions | Channels subscribed to, and when their uploads were last fetched |
| Feed | Videos from subscribed channels, kept for 90 days; removed with their channel |
| History | Each watched video once, with where to resume and when it was last watched |
| Playlists, playlist videos | The user's own playlists and the videos in them, in order |
| Searches | Past searches, offered again under the search bar |

`data/FeedMerge.kt` combines freshly fetched uploads with what's already saved, keeping what
the new fetch doesn't know (like a video's length) and when each video was first seen.

## Keeping up with YouTube

All in `.github/workflows/` and `renovate.json`:

- **Build APK** (`build.yml`): every change is checked, tested and built.
- **Live YouTube tests** (`LiveYouTubeTest` in the tests, run by `live-tests.yml` and
  `scripts/ci/live-tests.sh`): try the real YouTube. Nothing is released unless they pass.
  YouTube won't hand video streams to GitHub's servers, so there the playback check is skipped
  and reported as not checked; on a computer at home (a "self-hosted runner") it runs in full.
- **Extractor updates:** Renovate notices a new NewPipe Extractor release, the build and live
  tests run on it, and if they pass it's merged and released (`auto-release.yml`).
- **Nightly YouTube check** (`youtube-check.yml`): tests the latest release each night. If it's
  broken, it tries the extractor's newest unreleased fix and releases with it if that works
  (`extractor-hotfix.txt` records which), or opens an issue if not.
- **Build release** (`release.yml`): makes a release, by hand or for the two jobs above.

## Permissions

| Permission | Why |
| --- | --- |
| Internet | Reaching YouTube |
