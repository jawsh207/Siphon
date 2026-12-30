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
| Home screen | The search bar (with Settings at its end) above the five tabs | `ui/SiphonApp.kt`, `ui/components/SearchPill.kt` |
| Home tab | Continue watching, For you, and YouTube's public lists | `ui/home/HomeTab.kt`, `ui/home/HomeState.kt` |
| Feed tab | New videos from subscribed channels, by date (without Shorts) | `ui/feed/FeedTab.kt` |
| Shorts tab | Shorts from subscribed channels and others as a grid (unless turned off) | `ui/shorts/ShortsTab.kt`, `ui/shorts/ShortsState.kt` |
| Shorts viewer | Full-screen Shorts, swiping up and down | `ui/shorts/ShortsViewer.kt` |
| Subs tab | Subscribed channels as a list or grid, all or one group | `ui/subscriptions/SubscriptionsTab.kt`, `ui/subscriptions/GroupChips.kt` |
| History tab | Watched videos by day, with how far each got; your playlists under Playlists; downloads under Downloads | `ui/history/HistoryTab.kt`, `ui/history/DownloadsList.kt` |
| Search | Typing with suggestions, then results with filters | `ui/search/SearchScreen.kt`, `ui/search/SearchState.kt` |
| Channel | A channel's header, Subscribe button and tabs | `ui/channel/ChannelScreen.kt`, `ui/channel/ChannelState.kt` |
| Video | The player, pinned at the top, with details, comments and Up next under it | `ui/video/VideoScreen.kt`, `ui/video/VideoState.kt`, `ui/video/Comments.kt`, `ui/video/PlayerControls.kt` |
| Mini player | The playing video as a bar over the tabs and other screens | `ui/video/MiniPlayer.kt` |
| Playlist | A YouTube playlist: its videos, Play all and Shuffle | `ui/playlist/PlaylistScreen.kt` |
| Your playlist | One of your playlists: play, reorder, remove, rename, delete | `ui/playlist/MyPlaylistScreen.kt` |
| A video's menu | Long press on any video: Watch later, save, share, and for suggestions Not interested | `ui/video/VideoMenu.kt` |
| Settings | Playback, feed, subscriptions, history and about | `ui/settings/SettingsScreen.kt` |

Messages at the bottom of the screen (such as "Unsubscribed" with Undo) come from
`ui/Messages.kt`.

The look (wallpaper colours, Google Sans Flex, page and card colours) is in `ui/theme/Theme.kt`
and the bottom bar in `ui/components/BottomBar.kt`, both the same as in Gallery, Contacts and
Dialtone.

Moving between screens is animated in `ui/SiphonApp.kt`: a new screen slides in from the side
(a video's page rises from below) and the closed one goes back the way it came, on springs. The
tabs sit side by side: swipe left or right to move between them, or tap one in the bar and the
pager slides there. Tapping the tab that's already open scrolls its list back to the top
(`ui/components/ScrollToTop.kt`). Android's back gesture shrinks the current screen as it's
dragged and closes it when let go; letting go early puts it back. Settings and both kinds of
playlist page have a large title that shrinks into the top bar as the list scrolls up. Rows in
the feed, History, Subs and playlists slide to their new places when the list changes, the mini
player (`ui/video/MiniPlayer.kt`) springs up when something starts and drops away when it's
closed, and Subscribe, Play all, Shuffle and play/pause change shape while pressed.

### Tabs

Along the bottom: **Home**, **Feed**, **Shorts**, **Subs** (subscriptions) and **History**. The
app opens on Home; Back from another tab returns to Home before leaving the app.

**Home** has chips across the top. **For you** shows videos to carry on with (started but not
finished, with how far each got), then suggestions made from the Up next lists of the five most
recently watched videos, taken in turns so no single video dominates, leaving out Shorts, live
streams and videos already finished (`data/Suggestions.kt`). YouTube gives no personal
recommendations without an account, so this is built on the phone; it's remade when Home opens
if it's more than three hours old (also when you come back to the app), or by pulling down. The other chips are YouTube's public
lists: **Gaming**, **Podcasts** and **Live**, fetched again after half an hour or by pulling down.
(YouTube removed its
general Trending page in 2025.)

**Shorts** shows a grid of tall cards: Shorts from subscribed channels (the last 90 days, from the
feed), each followed by two from channels you don't subscribe to (`data/ShortsMix.kt`). YouTube
gives no Shorts recommendations without an account, so those channels are the ones behind videos
you've watched and Home's suggestions, in a new order each time; when they run out, or with nothing
watched yet, they come from a search for "#shorts" and the gaming and podcast lists. The newest
few Shorts of each channel are used, leaving out ones already watched. More load near the end of
the list. It's made again when the tab opens if it's more than three hours old or the feed has
refreshed since, or by pulling down; the first ones are kept for the next launch. Tapping one opens the full-screen viewer: swipe up and down between them, with more loading as you go; the one on
screen plays on a loop, tap to pause; its channel (tap to open), title and views show at the
bottom. Leaving the viewer stops it, and leaving the app pauses it. Watched Shorts are in the history
but not in Continue watching.

**History** lists every video watched, most recent first, under Today, Yesterday, This week, This
month and Older, each with how far it got; tap to open (it resumes), or the cross to remove it.
History can be turned off or cleared in Settings.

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

The Subscriptions tab lists subscribed channels by name, as a list or as a grid of pictures; the
switch at the end of the search bar on that tab changes it, and the choice is remembered.
**Import from NewPipe** and **Export subscriptions** are in Settings; with no subscriptions yet,
the tab offers the import itself. Both use Android's file picker, so any folder or cloud
drive works, and both use NewPipe's file format (`data/SubscriptionFiles.kt`): NewPipe's
Settings → Content → Export subscriptions makes a file Siphon imports, and Siphon's export
imports into NewPipe. Importing only adds channels; ones already subscribed to stay as they are.
Entries for other sites NewPipe supports, and channels without a channel id, are skipped.
Imported channels arrive without pictures; they're fetched from each channel's page in the
background, a few at a time, right after the import, and any still missing are tried again at
each feed refresh.

The rules for subscribing, unsubscribing, importing and exporting are in
`data/Subscriptions.kt`.

### The feed

The Feed tab lists every subscribed channel's uploads from the last 90 days, newest first,
under Today, Yesterday, This week, This month and Older (`data/FeedSections.kt`, by calendar
day). Each video shows a full-width thumbnail, its title, channel, views (from the RSS feed,
refreshed each time) and age ("3 hr. ago", in the phone's language). Videos found since the feed
was last looked at carry a **New** label; leaving the tab marks everything as seen.

Shorts are left out of the feed; they have their own tab. Settings → **Shorts** turns that tab off
(it's on to start with); channel pages keep their Shorts tab either way.

The feed is filled by `data/FeedRefresher.kt`, which fetches each subscribed channel's RSS feed,
four channels at a time, and merges the result with what's saved. It runs:

- when you pull down on the feed;
- when the feed opens, or you come back to the app with it open, if the last full refresh was more
  than half an hour ago;
- in the background about every 3 hours, when the phone is online and its battery isn't low
  (`data/FeedWorker.kt`, scheduled by Android's WorkManager when the app starts; Android may
  run it later to save power);
- for just the new channels, right after subscribing, importing or undoing an unsubscribe.

Only one refresh runs at a time; while one runs, the feed shows "Checking channels: 12 of 140"
with a progress bar. If the phone is offline the feed says so and shows what was saved, and tries
again when next opened; if some
channels couldn't be checked it says how many. Videos older than 90 days are dropped at each
full refresh.

The RSS feed doesn't include video lengths or say which uploads are Shorts. Lengths are filled
in from the channel's Videos tab (one more request per channel, only when it has a video still
without one). Uploads that still have no length aren't on the Videos tab, which usually means
they're Shorts; the channel's Shorts tab (one more request, only then) says which. When the last
refresh happened, what's been seen and the Shorts choice are kept in the app's preferences
(`data/FeedPrefs.kt`).

### The video page and the player

Videos open from search, the feed, channel pages and Up next. The video stays pinned at the top
of the screen; everything else scrolls under it:

- the title, views and age;
- a row of buttons: **likes**, **dislikes**, **Background** and **Share**. YouTube stopped
  publishing dislikes in 2021, so dislikes (and likes, when the uploader hides them) come from
  Return YouTube Dislike, a community service that estimates them (`extract/VoteSource.kt`; only
  the video's id is sent to it). The description card says so when its numbers are shown;
- the channel, with its picture and subscribers (tap to open its page) and Subscribe;
- the description, with exact views and date, which expands when tapped. Links in it (and in
  comments) work: a time in this video jumps there (`data/Timestamps.kt`), another video or a
  channel opens in the app, anything else in the browser;
- **Chapters**, when the video has them: a row of cards (a still, the start time and the title)
  that keeps the one playing in view; tapping one jumps there;
- the top comment, which opens all comments when tapped;
- **Up next**, YouTube's related videos.

Chapters come from YouTube when it gives them; otherwise, if the description has a list of times
starting at 0:00 with at least three entries (YouTube's own rule), that list is used
(`extract/Chapters.kt`). With chapters, the player's seek bar has a small gap at each one, names
the chapter under your finger while you drag, and shows the chapter playing next to the time;
tapping that name opens a sheet listing every chapter (`ui/video/Chapters.kt`).

**SponsorBlock** is a community database of sponsored and other skippable parts of YouTube
videos (`extract/SponsorBlock.kt`). When a video starts, the app asks it where to skip, sending only
the first four characters of a hash of the video's id, so SponsorBlock can't tell which video it
is; it answers for every video sharing those characters and the app keeps this one's. The marked
parts show in colour on the seek bar (green for sponsors, as in SponsorBlock's other apps). If
skipping is automatic, playback jumps past each part as it's reached, and a message says what was
skipped, with Undo to go back; each part is skipped only once per video, so going back to watch it
works. Otherwise a Skip button shows over the video while a part plays. This runs with the
player itself (`player/PlaybackCare.kt`), so it also skips with the app in the background.

Comments open in place of the details, still under the video, with a close button; they load more
as you scroll. Each shows its author (highlighted for the channel owner), when, its text, likes,
a heart if the creator liked it, a pin if pinned, and its replies, which open in the same place
with a back arrow (`ui/video/Comments.kt`).

**Controls** (`ui/video/PlayerControls.kt`) are the app's own. Tap the video to show or hide
them; they hide by themselves after a few seconds of playing. A double tap on the left or right
half jumps back or ahead 10 seconds. Swiping down on the video drags the whole page down,
showing the screen it was opened from underneath (kept drawn below the page for this): the
picture moves and shrinks onto the mini player's picture (which reports where it is,
`ui/ScreenPull.kt`) while the rest of the page is cut away below it, and let go past a point it
finishes the move and becomes the mini player. The arrow at the top left does the same. When
there's no mini player to go to, the page slides off instead; the back gesture shows that screen too. A video opened from
another video, or from Shorts, sits over the screen those came from, so closing any video page
always lands on Home, a channel, a playlist or search, never on another video. In full screen,
swiping down in the middle of the video leaves full screen, while swiping up or down on its left
third changes the brightness (Siphon's window only; it goes back to the phone's own setting when
full screen ends) and on its right third the volume, with a small level badge at the top middle
(`ui/video/SwipeLevels.kt`). They hold: the arrow that shrinks the video to the mini
player, back 10 / play-pause / ahead 10 (a spinner while waiting for data), the time, a seek bar,
**CC** (when the video has captions), **settings** and full screen. Settings opens a sheet with
**Quality** (every height the video has, and Audio only), **Speed** (0.25× to 2×), **Captions**
(Off or any of the video's tracks; auto-generated ones are marked "(auto)") and, for videos dubbed
into other languages, **Audio track**.

**Captions** are listed with the video's details, but only the track chosen is fetched, when it's
chosen, in YouTube's json3 form (`extract/CaptionFiles.kt`); the app draws it over the video
itself, white on a dark box, also in picture-in-picture (`ui/video/Captions.kt`). YouTube's
caption server answers "too many requests" to connections that don't look like a browser's, so
captions are fetched through Android's built-in copy of Chrome's network stack (HttpEngine),
which connects the way Chrome does. If the caption server still refuses (it now often wants a
token only YouTube's website can make), captions come from the transcript panel
on YouTube's website, the list "Show transcript" opens (`extract/Transcripts.kt`). That gives
the video's main transcript, in the language YouTube picks, one line per few seconds. When a track can't be shown, a message says why: YouTube sent
nothing, YouTube wants a token only its own website can make, the request failed (with its HTTP
code), or YouTube couldn't be reached. Each video starts with captions on or off as set in
Settings (on means in the phone's language, when the video has it). CC turns them off, or on in
the phone's language, preferring captions a person wrote over auto-generated ones
(`player/Captions.kt`); that and the sheet's choice last for the current video only.

Which streams play is decided in `extract/StreamChoice.kt`: YouTube serves most videos as
separate picture and sound files, so the player plays one of each together. The picture is the
best up to the chosen quality (judged by the shorter side, so an upright Short at 1080×1920 counts
as 1080p) (1080p unless changed; `player/PlayerPrefs.kt`), then the higher
frame rate, then the format phones decode best (H.264, then VP9, then AV1). The sound is the
chosen track, or else the video's own rather than a dub, at the highest quality. Live streams
play YouTube's live playlist.

**Mini player** (`ui/video/MiniPlayer.kt`): Back, or the arrow on the video, closes the page but
keeps the video playing in a bar above the tabs (and at the bottom of search and channel pages),
with the moving picture, title, play/pause, close and a progress line. Tapping it opens the page
again, and so does dragging it up: the page follows the finger out of the mini player, and let go
past a point (or flicked) it opens, otherwise it goes back. A page can be caught while it's
opening or shrinking, and always ends up at one or the other (`ui/ScreenPull.kt`). Close stops
playback, and ends a playlist being played through.

**Playing in the background:** playback runs in a media service (`player/PlaybackService.kt`),
so it carries on with the screen off, with controls in the notification, on the lock screen and
on headphones. Leaving the app while the video page is open turns the video into a small
picture-in-picture window; closing that window (dragging it onto the X) stops the video and closes
its page (`PictureInPictureWatch.kt` tells closing from expanding). **Background** keeps it playing as
sound with the app out of sight instead. While the app is out of sight (and not in
picture-in-picture) only the sound is fetched, as in NewPipe; the picture comes back when the app
does. Turning the phone sideways (or the full-screen button) shows the video alone.

The controls are **Previous**, play/pause and **Next**, as in Pluck (`player/SkippingPlayer.kt`).
Next plays the playlist's next video, or else the first suitable one in Up next, even with
autoplay off. Previous starts the video again, or in its first three seconds goes back to the video
played before it, if there was one (`player/PlayTrail.kt`). A paused video stays paused when
skipping, and a message says so when there's nothing to go to. If the video's page was open, it follows. A playlist's videos that
can't be watched (deleted, private) are passed over, and downloaded ones play from the phone. Finding and starting the other video is in
`player/VideoSkipper.kt`, which autoplay uses too. Shorts have no Next there; swipe in their viewer
instead.

**Autoplay** (on by default; Settings): when a video ends, the first video in its Up next that
isn't a Short, live, the same video or one just played on the way there plays, wherever you are in the app; if the video's page
was open, the next video's page takes its place.

When YouTube's video server answers "too many requests" (HTTP 429), the player waits before
trying that piece again, as long as the server asks or 2, 4, 8… seconds, up to six times, rather
than failing within seconds (`player/YouTubeRetryPolicy.kt`). A refused address (403, 404, 410)
isn't asked again. YouTube sometimes stops accepting an address after about its first megabyte;
then the video is looked up again at once and the rest of that file loads from its fresh
address while what's loaded keeps playing (`player/FreshAddresses.kt`). What played, refused
stream requests, playback errors, reloads and stalls are written to the playback log
(`data/PlaybackLog.kt`, Settings → Playback log), which can be copied to report a problem.

**Looked after wherever it plays** (`player/PlaybackCare.kt`, part of the media service, so it goes on
even with Siphon swiped out of Recents, as do autoplay and the sleep timer): where the video is gets saved to the
history every few seconds while it plays and whenever it pauses, so it resumes from there unless
it was finished or barely started (`data/WatchProgress.kt`), also when autoplay, Next or a playlist
gets to it. Live streams have no place kept: they're joined as they are now. If playback waits for data for 15
seconds while meant to be playing, or YouTube refuses a request (its stream addresses expire
after some hours), fresh addresses are fetched and playback carries on from the same point with
the same choices, at most once every two minutes per video.

YouTube's video servers only answer requests shaped like YouTube's own apps': sent as POST with
a small body, numbered per file, asking for one small piece of the file at a time in a Range
header (as NewPipe's player does for whole files), and with a browser identity that matches
where the stream came from. If a whole file comes back instead of a piece, the player skips to
the piece it asked for itself. A single
request for a whole file is refused. So each separate video and audio file is described to the
player as a DASH stream (a manifest built on the phone from what the extractor knows about the
file), which makes it fetch the file in pieces, and `extract/StreamRequests.kt` shapes every
request the player makes.

### Playlists

**YouTube's playlists** open from search, channel pages and links: the picture, name, who made
it (tap to open the channel) and how many videos, **Play all** and **Shuffle**, then the videos,
loading more as you scroll (`ui/playlist/PlaylistScreen.kt`).

**Your own playlists** are kept on the phone (`data/Playlists.kt`, the playlist tables). On a
video's page, **Save** opens a sheet listing your playlists with a tick on those that hold the
video; tap one to add or take it out, or make a **New playlist** with the video in it
(`ui/playlist/SaveToPlaylist.kt`). The History tab's **Playlists** chip lists them, most recently
changed first, with New playlist. A playlist's page has Play all and Shuffle; each video's menu
moves it to the top, up, down or to the bottom, or removes it; the top bar's menu renames or
deletes the playlist (only the list; the videos stay on YouTube).

**Playing through:** Play all and Shuffle play the videos one after another (`player/PlayQueue.kt`),
wherever you are in the app, before autoplay is considered; at the end, autoplay may carry on.
While a playlist plays, the video page shows its name, where you are in it ("3 of 20"), what's
next and a skip button. Opening any other video ends it.

### Settings

The gear at the end of the search bar opens Settings (`ui/settings/SettingsScreen.kt`):

- **Playback:** default quality (2160p to 360p; the player's quality menu changes it too),
  whether videos start with captions on (the player's CC changes it for one video only),
  autoplay, picture-in-picture when leaving the app from a video's page, and
  dislike estimates from Return YouTube Dislike (turning these off stops sending video IDs to it).
- **SponsorBlock:** skip marked parts (on by default), what to skip (sponsors, self promotion and
  like-and-subscribe reminders to start with; intros, end cards, previews, filler and non-music
  parts can be added), and whether to skip automatically or show a Skip button. These apply from
  the next video that starts.
- **Feed:** whether there's a Shorts tab, and how often the feed refreshes in the
  background: off, or about every 1, 3 (the default), 6 or 12 hours.
- **Subscriptions:** import from NewPipe, export.
- **History:** keep watch history (off stops saving what's watched and where it was left), clear
  watch history, clear search history; clearing asks first.
- **About:** version, which NewPipe Extractor the build uses, source code, licences.

Settings are kept in the app's preferences (`player/PlayerPrefs.kt`, `data/FeedPrefs.kt`) and
take effect at once.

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

## Opening links, notifications, downloads and backups

**Links from outside** (`MainActivity.kt`, `ui/Links.kt`; a video starts at the time in its link): the app tells Android it can open
youtube.com (with www., m. and music.) and youtu.be links, and accepts text shared to it. Android
16 sends such links to YouTube's own app unless "Open supported links" is turned on for Siphon in
its app info (Settings → Links opens that page). Whatever arrives, the first link in it opens the
video, playlist or channel; anything else gets a message.

**Upload notifications** (`data/UploadNotifications.kt`): after the background refresh, videos
it found since the last announcement, uploaded within two days (so a channel just subscribed to
doesn't announce its older videos), and neither live nor Shorts, are
announced: one notification each, or a single summary for more than four. Tapping one opens the
video. Uploads already seen in the feed aren't announced. They're on unless turned off in Settings → Feed, and need Android's notification
permission.

**Downloads** (`data/Downloads.kt`, `data/DownloadWorker.kt`, `extract/DownloadChoice.kt`): the
video page's Download chip saves the video at a chosen quality (up to 1080p) or its sound alone.
A background job, shown as a notification with progress, gets the page afresh, picks MP4-family
files (H.264 pictures first, then AV1; AAC sound in the video's own language), fetches them in 4
MB ranges as YouTube's servers want (an interrupted one carries on where it stopped when tried again
at the same quality, and waits while there's no connection), and puts picture and sound together into one MP4 with
Android's MediaMuxer, without re-encoding. Each download is a file in Siphon's own folder on the
phone with a small JSON description beside it (no database table). History → Downloads lists
them and plays them from the phone; a downloaded video opened anywhere plays from the phone too,
offline as well.
Choosing Audio only plays
just its sound; choosing another quality or audio track streams it instead. Uninstalling Siphon
removes them.

**Backup** (`data/Backup.kt`): Settings → Backup writes one zip holding the whole database
(subscriptions and their groups, feed, history, playlists, searches, what's hidden), the settings and a small description of
which Siphon made it. Restoring replaces everything with the backup's and restarts the app; a
backup from an older Siphon is upgraded as its database opens, and one from a newer Siphon is
refused.

**Not interested** (`data/NotInterested.kt`): pressing and holding a suggestion (on Home, Shorts or
Up next) opens a menu that can hide it, or everything from its channel, with Undo. Hidden videos
and channels are left out of For you, YouTube's public lists, Shorts, Up next, autoplay and Next;
they still show in searches, channel pages and the feed. Settings → Not interested lists them, to
suggest one or all again.

**Watch later** is one of the user's playlists with a fixed id (`WATCH_LATER` in
`data/Playlists.kt`), made the first time it's used, so it plays through and reorders like any
other. The video page has a chip for it, and so does a video's long-press menu. Home shows what's
in it, latest first, without videos watched to the end.

**Channel groups** (`data/ChannelGroups.kt`): the Subs tab's chips make groups of channels, change
them and show one at a time; once there are any, the feed has the same chips. A channel can be in
several groups, and stays in them if it's unsubscribed from and subscribed to again.

**Icon shortcuts** (`Shortcuts.kt`): pressing and holding Siphon's icon offers Search, Continue
watching (the last unfinished video) and Watch later.

**Smaller things**: thumbnails everywhere show a red bar for how much of a video was watched
(`ui/components/ItemRows.kt`, from the history). The player's settings sheet has a sleep timer
that pauses after 15 to 60 minutes or stops at the end of the video instead of going on
(`player/SleepTimer.kt`, checked by `player/PlaybackCare.kt`). Playing a playlist through builds
a queue; tapping the banner on the video page opens it (`ui/video/QueueSheet.kt`) to play any
video, move videos up or down, or remove them.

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
| Hidden | Videos and channels the user isn't interested in |
| Channel groups, group channels | The groups subscriptions are sorted into, and the channels in each |

Outside the database, Home's lists are kept in the app's cache folder (`data/ListCache.kt`,
one small file per list under `lists/`): "For you", each of YouTube's public lists, and the Up
next lists of the last 40 videos "For you" was made from. On launch Home shows these straight
away. "For you" is made again only after three hours (or when pulled down), reusing saved Up next
lists less than a day old, and a public list shows its saved entries while fresh ones load.
Android may empty the cache folder when space runs low; that only means one slower start.

While the app runs, recent answers from YouTube are kept in memory too
(`extract/CachingVideoSource.kt`), so going back to something seen a moment ago shows it at
once: a video's page and its comments (so reopening a video from the mini player doesn't load
them again), searches, channels and their tabs, playlists and public lists, each for 10 to 30
minutes. Likes and dislikes and loaded captions are kept for the run as well. The feed's own
requests always go to YouTube, and when a video's stream addresses stop working (or Try again is
pressed) its kept page is dropped and fetched fresh. Pictures are kept on disk by the image
loader, and other web replies that allow it in a small HTTP cache.

`data/FeedMerge.kt` combines freshly fetched uploads with what's already saved, keeping what
the new fetch doesn't know (like a video's length) and when each video was first seen.

## Keeping up with YouTube

All in `.github/workflows/` and `.github/dependabot.yml`:

- **Build APK** (`build.yml`): every change is checked, tested and built.
- **Live YouTube tests** (`LiveYouTubeTest` in the tests, run by `live-tests.yml` and
  `scripts/ci/live-tests.sh`): try the real YouTube. Nothing is released unless they pass.
  YouTube won't hand video streams to GitHub's servers, so there the playback check is skipped
  and reported as not checked; on a computer at home (a "self-hosted runner") it runs in full.
- **Extractor updates** (`extractor-update.yml`): every three hours, checks for a new NewPipe
  Extractor release. One that changes nothing for YouTube is skipped
  (`scripts/ci/extractor-changes.sh`). Otherwise the live tests run with it, and if they pass
  it's adopted and released. If not, an issue says so and it's tried again later; the issue
  closes itself once that version or a newer one is in use.
- **Library updates:** GitHub's Dependabot proposes them weekly; they merge themselves once
  the build and emulator walk-through pass (`dependabot-merge.yml`). Updates of the GitHub
  Actions need the `MERGE_TOKEN` secret for that.
- **Nightly YouTube check** (`youtube-check.yml`): tests the latest release each night. If it's
  broken, it tries the extractor's newest unreleased fix and releases with it if that works
  (`extractor-hotfix.txt` records which), or opens an issue if not.
- **Build release** (`release.yml`): makes a release, by hand or for the two jobs above.
- **Screenshots** (`screenshots.yml`, `scripts/ci/screenshots.sh`): run by hand. Opens the app
  on an emulator, saves each main screen and pushes the pictures to the `screenshots` branch,
  to be looked over before they're used. The ones picked live in
  `fastlane/metadata/android/en-US/images/phoneScreenshots/`, shown in the README and on
  Zapstore.
- **Zapstore publish** (`zapstore-publish.yml`, `scripts/ci/zapstore/ci_proof_signer.go`,
  `scripts/ci/zapstore/zsp-signer.patch`): run by hand after each release. Builds Zapstore's zsp tool with one added file that signs the app's
  claim with the release key and a patch that keeps a relay that is down from blocking the
  signer, then publishes the newest release to Zapstore, signed through a
  bunker from the `SIGN_WITH` secret.
- **Zapstore claim** (`zapstore-claim.yml`): run by hand from the Actions tab. It signs
  Zapstore's claim message with the release key, so the Zapstore listing is tied to that key.
  `zapstore.yaml` at the top of the repository is the listing itself: where releases come from
  and the text the store shows.

## Permissions

| Permission | Why |
| --- | --- |
| Internet | Reaching YouTube (and Return YouTube Dislike and SponsorBlock) |
| Foreground service (media playback) | Playing on with the screen off or the app in the background |
| Foreground service (data sync) | Letting a download finish with the app closed, with its progress notification |
| Network state | Downloads and the feed refresh wait for a connection |
| Notifications | The playback controls in the notification, download progress and new-upload notifications; asked for the first time a video plays (or when upload notifications are turned on) |
| Wake lock | Keeping the connection awake while a video streams with the screen off |

Importing, exporting, backing up and restoring need no permission: Android's file picker gives access to just the
chosen file. The background feed refresh needs none either; WorkManager runs it within Android's
usual limits.
