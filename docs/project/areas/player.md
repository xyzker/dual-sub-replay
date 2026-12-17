# Player and YouTube page

Part of the [technical context](../tech-stack.md). Paths are relative to
[`app/src/main/java/com/kienhoang/dualsubreplay`](../../../app/src/main/java/com/kienhoang/dualsubreplay).

## Component boundaries

- `ui/DualSubApp.kt` and `ui/LearningPlayerRoot.kt` compose the learning interface.
  `ui/AppViewModel.kt` coordinates selection, caption loading, translation, playback
  state, and preferences rather than owning another video player.
- `ui/YouTubeBrowserScreen.kt` owns `SingleYouTubePage`, the persistent WebView.
  `ui/YouTubeWebScripts.kt` reads/seeks the page's native video and captures eligible
  live caption data. Caption clock, snapshot gating, and presentation helpers keep
  playback observations separate from UI rendering.
- `playback/WebVideoPlaybackService.kt` is a `mediaPlayback` foreground service that owns the
  media session (earphone and headset buttons, lock screen) and the media notification for the
  page video. It is a remote control, not a player: `playback/WebVideoPlayback.kt`'s
  `WebVideoBridge` carries the state `SingleYouTubePage` polls once a second (also off screen) and
  sends play/pause/seek back as page scripts. A playing video is not paused when the app leaves
  the screen, and `WEB_KEEP_PLAYING_WHEN_HIDDEN_SCRIPT` always tells YouTube's page it is visible
  so it keeps playing without Premium too (owner decision 2026-10-13). See the
  [spec](../../specs/2026-10-13-background-play-and-earphone-controls.md).

## Invariants

- Exactly one WebView exists (`SingleYouTubePage` in `ui/YouTubeBrowserScreen.kt`). YouTube tabs (owner request 2026-10-27, [spec](../../specs/2026-10-27-youtube-tabs.md)) are saved addresses (`ui/BrowserTabs.kt`) loaded one at a time into that page, so only the open tab plays; with every tab closed the page leaves composition and an empty page offers a new tab. Holding and dragging a tab row in the menu (`ui/BrowserTabReorder.kt`, [spec](../../specs/2026-12-06-reorder-browser-tabs.md)) reorders `BrowserTabs` without reloading the active page. A tab of another Google account (Settings → YouTube tabs → Use different Google accounts, off by default) replaces the WebView, because a WebView profile must be set before the WebView loads anything (`ui/YouTubeTabAccounts.kt`); use the tab's `tabCookieManager`, never `CookieManager.getInstance()`, in the page. Online replay seeks the native YouTube page video via a JS polling bridge. Replay and online vocabulary examples seek the same page video. Offline video downloading and local Media3 playback are removed; never add a second online player/WebView.
- Screen-off playback and earphone controls (owner decision 2026-10-13): `playback/WebVideoPlaybackService.kt` is a `mediaPlayback` foreground service owning a media session and notification that only send play/pause/seek scripts to the page video; it is not a second player. The YouTube page is always told it is visible (`WEB_KEEP_PLAYING_WHEN_HIDDEN_SCRIPT`), so videos keep playing with the screen off for every account. See the [spec](../../specs/2026-10-13-background-play-and-earphone-controls.md). While a loop, Repeat, a play mode other than Normal or Skip silence steers a playing video (`StudyOffScreen.steering`), the page poll and the playback request keep running off screen (about once a second), so they keep working with Home or the screen off ([spec](../../specs/2026-11-13-card-sound-places-and-background-loop.md)).
- Resume where you left (owner report 2026-11-30, [spec](../../specs/2026-11-30-resume-where-you-left.md)): `playback/VideoResume.kt` keeps each video's last time (newest 1,000, own `video_positions` preferences file), saved from the 1-second media poll every 5 s of movement and at once on pause, video change and leaving the screen. A tab loads at its saved time; any other load that starts earlier jumps forward once with the `SeekTo` script. Never trust a tab address's `t=` alone: YouTube keeps a link's `t=` in the page address.
- Floating subtitles (owner requests 2026-12-09, [spec](../../specs/2026-12-09-transcript-panel-whole-text-times-and-overlay-bottom.md)):
  the portrait, landscape and fullscreen box can be dragged between the screen's top and
  bottom edges (top 0 dp also outside `Lock to video`; the bottom uses the measured box
  height, and fullscreen uses its real window height rather than
  `Configuration.screenHeightDp`). The drag travel matches the visible range so one drag
  reaches the ends. "Automatically avoid video controls" lifts the box while YouTube's
  controls show, but fades out over the bottom tenth so the bottom position is reachable.
  The box keeps its configured background (`subtitle_box_background`), restored after the
  owner tried it without one. ⏮ and ⏭ are circular buttons at the middle of the screen's
  left and right edges, not inside the box; they show after a page or subtitle-box touch
  for 3 s (`youtubePageTouchAt`) or while YouTube's player controls are visible
  (`overlayLineButtonsVisible`). Since 2026-12-12 they show only while a line is on the box:
  between lines the box and both edge buttons disappear, and only a loading, error or
  no-captions status keeps a box ([spec](../../specs/2026-12-12-hide-youtube-prev-next-and-between-line-box.md)).
  New-word and saved-word marks are colored underlines drawn over the subtitle text, never
  per-word background spans.
- Transcript panel and fullscreen box taps (owner request 2026-12-11, [spec](../../specs/2026-12-11-fullscreen-tap-and-transcript-follow.md)):
  a tap on the fullscreen box never opens its settings or close buttons and never resizes it;
  a long press on the box's padding or a gap between words does. In the panel,
  `ui/JumpBackPill.kt`'s `rememberLearnerAway` keeps the list where the learner scrolled until
  the playing row is on screen again or they tap the "Now playing" pill; playback does not
  pull it back after the pill's 2 s browsing time.
- Main-frame navigation goes through `classifyMainFrameUrl` → `YOUTUBE_WEB` (embed) / `GOOGLE_SIGN_IN` (embed during sign-in flow; while it runs, only Google's own hosts such as country domains and gstatic stay inside, `isGoogleSignInStepUrl`, and other pages go to the browser) / `OPEN_EXTERNAL` (browser) / `BLOCK`. JS snapshot/replay scripts must keep re-verifying the executing origin (`https:` + `*.youtube.com`); including asynchronous callbacks, and `PlaybackArchitectureTest` asserts the literal script text. Sign-in pages are a distinct navigation case, not permission to run playback scripts on arbitrary origins.
- YouTube's Previous video and Next video buttons in its player are hidden (owner request
  2026-12-12, [spec](../../specs/2026-12-12-hide-youtube-prev-next-and-between-line-box.md)):
  `ui/YouTubeWebScripts.kt`'s `WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT` adds one style at document start
  and after each page load, after the YouTube origin check, covering the mobile player's
  `.player-middle-controls-prev-next-button` and newer mobile buttons beside play/pause and the
  desktop `.ytp-prev-button` / `.ytp-next-button`. Play/pause, seek, captions, settings and
  fullscreen are untouched; the app's own ⏮ / ⏭ line buttons are not part of this rule.
- Brightness and volume swipes (owner request 2026-12-11, [spec](../../specs/2026-12-11-player-brightness-and-volume-swipes.md)):
  `ui/PlayerGestures.kt` reads the touches the page already gets (`OffScreenPlaybackWebView.dispatchTouchEvent`,
  and `OffScreenPlaybackFrame` for the fullscreen dialog) and takes only a clear up/down swipe that starts
  on the video: the left half sets the app window's `screenBrightness` (and fullscreen's dialog window;
  never the phone's brightness, and no permission is added, 5 % floor), the right half sets `STREAM_MUSIC`
  without `FLAG_SHOW_UI`; the app's own pill shows either level with its own icon (sun, speaker), never
  Android's volume panel. A tap, double tap, long press, progress-bar scrub, page scroll or subtitle-box
  drag never becomes a swipe, and the swipe only arms on a fresh player frame from the current poll on a
  playable, non-Shorts page. YouTube's press and hold (a finger on the player plays at 2x) is turned off
  by `ui/PlayerSwipeScripts.kt`, one of the document-start scripts (`https:` + `*.youtube.com` only) that
  also runs after each page load: any touch on the page records the video's speed and keeps the page from
  changing it for 2 s, with a `ratechange` fallback; the mobile web player arms its hold from its own
  control layer (`player-controls-background`, not inside `#movie_player`), so a player-only filter
  missed it. It never sets a speed itself, and YouTube's speed menu still works (its click lands after
  the lift). The host that got the touch also ends the page's touch on `PlayerTouchOutcome.TAKE_OVER`,
  because YouTube's release runs on `touchcancel` and otherwise stays on: the page WebView through its
  own `dispatchTouchEvent`, the fullscreen frame by sending the cancel to Chromium's fullscreen video
  view (its wrapper frame holds no page touch). Settings → Playback's switch (`player_swipes`, on by
  default) turns the swipes off; the pill hides a second after the last change.
- Fullscreen video pinch zoom (owner request 2026-12-17,
  [spec](../../specs/2026-12-17-fullscreen-video-pinch-zoom.md)): `ui/PlayerZoom.kt` adds a
  two-finger pinch on the fullscreen video only, zooming the video 1x–8x around the fingers like the
  YouTube Android app; one-finger drag pans while zoomed (clamped to the scaled frame) and leaves
  fullscreen or pinching back to 1x resets it. The `PlayerZoomController` transforms only
  Chromium's fullscreen custom view inside `OffScreenPlaybackFrame`; the Compose subtitle box stays
  unzoomed. The frame offers touches to zoom before brightness/volume swipes: at 1x the swipes and
  page touches behave as before, while a zoomed drag is the pan and double tap still goes to YouTube
  (never a zoom reset). A one-shot centred pill shows "Original" or the level and hides after a
  second; no setting, page script, permission or second WebView is added.
