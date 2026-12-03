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

The app keeps a stack of screens, with Home at the bottom (`ui/Navigation.kt`, shown by
`ui/SiphonApp.kt`). Opening a screen puts it on top; Back takes it off. A covered screen keeps
its scroll position and typed text.

| Screen | What it's for | File |
| --- | --- | --- |
| Home | The search bar above the three tabs | `ui/SiphonApp.kt`, `ui/components/SearchPill.kt` |
| Feed tab | New videos from subscribed channels, by date | `ui/feed/FeedTab.kt` |
| Subscriptions tab | Subscribed channels; import and export in the search bar's menu | `ui/subscriptions/SubscriptionsTab.kt` |
| Library tab | Placeholder: will hold history and playlists | `ui/SiphonApp.kt` |
| Search | Typing with suggestions, then results with filters | `ui/search/SearchScreen.kt`, `ui/search/SearchState.kt` |
| Channel | A channel's header, Subscribe button and tabs | `ui/channel/ChannelScreen.kt`, `ui/channel/ChannelState.kt` |

Messages at the bottom of the screen (such as "Unsubscribed" with Undo) come from
`ui/Messages.kt`.

The look (wallpaper colours, Google Sans Flex, page and card colours) is in `ui/theme/Theme.kt`
and the bottom bar in `ui/components/BottomBar.kt`, both the same as in Gallery, Contacts and
Dialtone.

### Search

While you type, the list under the field shows your own past searches that match first (each
with a button to remove it), then YouTube's suggestions, which are asked for a quarter of a
second after you stop typing. With nothing typed, it shows your recent searches and a button to
clear them all. The arrow at the end of a row copies it into the field to keep editing.

Searching saves the words to your history, then shows results with chips to narrow them to
videos, channels or playlists. More results load as you near the end of the list. If YouTube
can't be reached or refuses, the screen says which (no connection, blocked for a while, the page
changed) with a Try again button. Tapping the field brings the suggestions back; Back returns to
the results.

Result rows (`ui/components/ItemRows.kt`) show a video's thumbnail with its length or LIVE, its
title, channel, views and age; a channel's picture, name and subscribers; a playlist's
thumbnail with its number of videos. Thumbnails are loaded and cached by Coil. Numbers are
shortened the phone's way ("1.2M", "34K"; `ui/components/Counts.kt`), and lengths written as
"4:13" (`data/Formatting.kt`, which also merges the suggestions).

### Channel pages

Opened from a channel in search results or the Subscriptions tab. The header shows the
channel's banner, picture (`ui/components/Avatar.kt`, which shows the first letter until a
picture is known), name, subscribers, a Subscribe button and the description, which expands
when tapped. Under it are the tabs YouTube offers among Videos, Shorts, Live and Playlists; each
loads the first time it's shown, and more as its list nears the end. The tabs stay pinned under
the top bar while scrolling, and the channel's name appears in the top bar once the header has
scrolled away.

Unsubscribing shows a message with Undo, which puts the subscription back as it was. Opening a
subscribed channel's page updates its saved name and picture.

### Subscriptions, import and export

The Subscriptions tab lists subscribed channels by name. Its menu (at the end of the search bar
on that tab) has **Import from NewPipe** and **Export subscriptions**; with no subscriptions
yet, the tab offers the import itself. Both use Android's file picker, so any folder or cloud
drive works, and both use NewPipe's file format (`data/SubscriptionFiles.kt`): NewPipe's
Settings → Content → Export subscriptions makes a file Siphon imports, and Siphon's export
imports into NewPipe. Importing only adds channels; ones already subscribed to stay as they are.
Entries for other sites NewPipe supports, and channels without a channel id, are skipped.
Imported channels get their picture the first time their page is opened.

The rules for subscribing, unsubscribing, importing and exporting are in
`data/Subscriptions.kt`.

### The feed

The Feed tab lists every subscribed channel's uploads from the last 90 days, newest first,
under Today, Yesterday, This week, This month and Older (`data/FeedSections.kt`, by calendar
day). Each video shows a full-width thumbnail, its title, channel and age ("3 hr. ago", in the
phone's language). Videos found since the feed was last looked at carry a **New** label; leaving
the tab marks everything as seen. A **Shorts** chip at the top hides or shows Shorts, and is
remembered.

The feed is filled by `data/FeedRefresher.kt`, which fetches each subscribed channel's RSS feed,
four channels at a time, and merges the result with what's saved. It runs:

- when you pull down on the feed;
- when the feed opens, if the last full refresh was more than half an hour ago;
- in the background about every 3 hours, when the phone is online and its battery isn't low
  (`data/FeedWorker.kt`, scheduled by Android's WorkManager when the app starts; Android may
  run it later to save power);
- for just the new channels, right after subscribing, importing or undoing an unsubscribe.

Only one refresh runs at a time; while one runs, the feed shows "Checking channels: 12 of 140"
with a progress bar. If the phone is offline the feed says so and shows what was saved; if some
channels couldn't be checked it says how many. Videos older than 90 days are dropped at each
full refresh.

The RSS feed doesn't include video lengths or say which uploads are Shorts, so lengths are
missing in the feed for now, and Shorts are recognised by their /shorts/ address. When the last
refresh happened, what's been seen and the Shorts choice are kept in the app's preferences
(`data/FeedPrefs.kt`).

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
| Subscriptions | Channels subscribed to (name, address, picture), and when their uploads were last fetched |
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

Importing and exporting need no permission: Android's file picker gives access to just the
chosen file. The background feed refresh needs none either; WorkManager runs it within Android's
usual limits.
