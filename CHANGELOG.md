# Changelog

What changed in each release, newest first. Each section becomes that release's notes.

## 0.2.1

Fixes across playback, downloads, Home and the feed.

Player:
- Dragging the floating window onto the X stops the video, instead of leaving the sound playing
- The sleep timer, autoplay, sponsor skipping and history carry on with Siphon swiped out of Recents
- The player's settings scroll, so the sleep timer and audio tracks can always be reached
- Play starts a finished video again, and tries again after an error
- Live streams start live
- Autoplay, Next and playlists start a half-watched video where you left it
- Playlists pass over deleted and private videos, and one listing a video twice no longer crashes
- Autoplay stays in full screen
- Opening another video quiets the first at once, and paused videos stay paused
- The screen can turn off while a video is paused
- Links with a time in them start there

Downloads:
- They wait for a connection and carry on when it returns, and one failing no longer cancels the rest
- Trying again at another quality no longer spoils the file
- Audio only, quality and audio track choices work on downloaded videos
- Downloaded videos play offline from anywhere, not just the Downloads list
- The list shows titles, still shows waiting downloads after a restart, and can dismiss failed ones

Shorts:
- The sound stops while the next Short loads and when you leave the app
- A Short that fails to load can be tried again
- Watched Shorts stay out of Continue watching

Home, feed and search:
- Feed, Home and Shorts catch up when you come back to the app
- Pull down to refresh Gaming, Podcasts and Live
- Refreshing offline no longer empties For you
- Uploads you've already seen in the feed aren't announced
- Changing a search filter no longer flashes "No results"

Everywhere:
- The Continue watching and Watch later shortcuts on Siphon's icon open reliably
- Undo after unsubscribing works even once you've left the page
- Backing up while a video plays, and restoring with little space left, are safer

## 0.2.0

Watch later, channel groups, a way to hide suggestions, and Shorts from beyond your subscriptions.

Home and suggestions:
- Home opens with Continue watching in view
- Not interested: press and hold a suggested video or Short to hide it, or everything from its
  channel, with Undo. Settings lists what's hidden
- The Music and Movies & shows lists are gone, since YouTube always left them empty

Watch later:
- Save a video from its page, or by pressing and holding it anywhere. Saved videos get a row on Home

Subscriptions:
- Channel groups: make them in the Subs tab, then show one group at a time there and in the feed

Shorts:
- Shorts now come from other channels too, not only the ones you subscribe to
- They always have their own tab, and a switch in Settings turns them off

Player:
- Next in the playback notification, and Previous goes back a video
- Drag the mini player up to open the player, which can no longer get stuck part way

Everywhere:
- Press and hold Siphon's icon for Search, Continue watching and Watch later
- Messages on empty screens sit in the middle

## 0.1.6

_Automatic release._

Updates YouTube support (NewPipe Extractor v0.27.2).

- Update NewPipe Extractor to v0.27.2
- Draw the launcher icon's holes so Zapstore shows them

## 0.1.5

A playback log, to find out why a video failed or stalled.

- Settings → Playback log: what played, stream requests YouTube refused, playback errors,
  reloads and stalls, with Copy to share it

## 0.1.4

Fixes videos failing to play, and stalling about a minute in.

- Ask for pieces of videos the way NewPipe's player does. YouTube had started sending whole
  files when Siphon asked for a piece, which made videos fail with an error.
- When YouTube stops accepting a video's address part way through, a fresh one is swapped in
  at once and the video carries on, instead of stalling while the refused one was asked again.
- Downloads cope with YouTube sending a whole file instead of a piece.

## 0.1.3

The brightness and volume badge in full screen now shows at the top middle, clear of the play controls.

- Show the brightness and volume badge at the top middle of the video

## 0.1.2

Open YouTube links and shares in Siphon, download videos or their sound for offline, notifications for new uploads, backup and restore, a sleep timer, the play queue, watched bars on every thumbnail, and swipes for brightness and volume in full screen.

- Fix the download playback import on the video page
- Download videos and their sound for watching offline
- Back up everything to one file, and restore it
- Notify about new uploads after the background refresh
- Watched bars on every thumbnail, a sleep timer, and the play queue in a sheet
- Open YouTube links and shares in Siphon
- Say when captions come from the transcript; steadier brightness swipes; app-only release notes; owner-authored library merges
- Swipe for brightness and volume in full screen

## 0.1.1

Tapping the open tab scrolls it back to the top. Updated libraries: Kotlin 2.4, Coil 3.6, Room 2.8.5 and WorkManager 2.12.

- Bump the androidx group with 5 updates (#9)
- Walk through Dependabot updates on the emulator before merging them; skip Compose BOM 2026.12
- Revert "Bump the androidx group across 1 directory with 6 updates (#8)"
- Bump the androidx group across 1 directory with 6 updates (#8)
- Compile against Android 37.1, which Compose 1.13 needs
- Bump the actions group across 1 directory with 6 updates (#7)
- Keep Material 3 on 1.5 until 1.6 reaches beta
- Bump coil from 3.3.0 to 3.6.3 (#5)
- Bump com.android.application from 9.1.1 to 9.5.3 (#4)
- Bump the kotlin-and-ksp group with 3 updates (#3)
- Fix the merge step's script quoting
- Bump gradle-wrapper from 9.3.1 to 9.9.3 (#6)
- Read versions only from Dependabot's own lines when deciding what merges itself
- Merge Dependabot's minor and patch updates without a pull_request_target step
- Update the extractor with our own workflow and libraries with Dependabot, instead of Renovate
- Tapping the open tab again scrolls it back to the top

## 0.1.0

The first release of Siphon.

- Pulling a video's page down shrinks it into the mini player
- Keep recent answers from YouTube in memory
- Fall back to the transcript panel YouTube's website uses
- Live tests: show a transcript line
- Live tests: show one transcript panel item, shorter
- Live tests: show one transcript panel item
- Live tests: describe the transcript panel's answer
- Live tests: try YouTube's newer transcript panel request
- Live tests: try the transcript request's encodings and report each answer
- Live tests: say what the transcript service answered; count 'isn't available' for the test video as YouTube refusing the machine
- Check YouTube's transcript service in the live tests
- Fall back to YouTube's transcript service when the caption server refuses
- Keep Home's lists between launches; close videos to the screen below; fade the status strip while dragging
- Drag the whole video page down to the screen below; fetch captions like Chrome
- Draw captions in the app, swipe down to minimise, swipe between tabs
- Count YouTube's bot check on the walk-through's video page as the page opening
- Grant notifications before the walk-through so the permission question doesn't cover the video page
- Show what's on screen when the walk-through's video page check misses
- Open a video from the search results in the walk-through, and check its page showed
- Walk through the shrunk APK on the emulator, not just open it
- Escape the apostrophe in the SponsorBlock setting's summary
- Skip sponsors and other marked parts with SponsorBlock
- Draw the chapter-split seek bar through the slider's state
- Chapters on the video page and the seek bar
- Flexible title bars, list motion, an animated mini player and pressed-button shapes
- Fix the screen transition's layer order
- Spring transitions between screens and tabs, and predictive back
- Docs: playlists are done
- Playlists: YouTube playlist pages, your own playlists, and playing them through
- Shorts go in the feed or their own tab, not both; views in the feed; new tab icons
- Wait and retry when YouTube's video server says too many requests; judge upright videos' quality by their shorter side
- Fix the live channel test returning a value
- Live tests: YouTube's public lists and channel Shorts tabs
- Home, Shorts and History tabs, autoplay
- Don't let a refused caption file stop a video from playing
- Captions: the player's choice lasts for one video; each new video starts from the Settings default
- Captions and a settings screen
- Fetch build libraries from Google's Maven Central mirror first, as Maven Central rate-limits CI
- Player controls with a settings sheet, a mini player, video lengths in the feed, and steadier playback
- Fix HTTP 411 on video requests, and fetch imported channels' pictures in the background
- Show the server's HTTP status when a video can't play
- Fix playback: fetch YouTube's video and audio in pieces, as its servers require; fix text colours on the video page
- Keep manual build runs from being cancelled by pushes
- Subscriptions as a list or a grid of pictures, remembered
- Video page and player: pinned video, comments, up next, likes and dislikes, background play and picture-in-picture
- Treat YouTube answering with a web page as blocking, not as a change
- Show the full reason when a live YouTube test fails
- Feed: subscribed channels' uploads by date, refreshed on open, by pulling and in the background
- Channel pages, subscribing, and NewPipe subscription import and export
- Export Room's schema through its Gradle plugin so build types don't clash
- Try the build once more when Maven Central turns CI away for a moment
- Search: suggestions, past searches, filtered results and endless scrolling
- Run the live YouTube tests in their own workflow, and skip playback where YouTube blocks the machine
- Let the build be run by hand with the live YouTube tests
- Let KSP add Room's generated code under AGP 9's built-in Kotlin
- Use Kotlin 2.2.10 and its matching KSP, as AGP 9 expects
- Set up Siphon: theme, YouTube reading, database and automatic releases

