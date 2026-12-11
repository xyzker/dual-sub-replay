# Brightness and volume swipes on the video

## Status

Approved for implementation. Owner request 2026-12-11, with the owner's picks in the same
conversation: works on the video in every layout, changes only the app window's brightness, the
right half changes the phone's media volume, and a switch in Settings → Playback turns it off.
Merge and release still need the owner's go-ahead.

Owner update 2026-12-11 (after trying it on the phone): the volume must not show Android's own
panel but the app's pill with its own icon, like brightness; and a swipe must not trigger
YouTube's press-and-hold 2x playback speed. Both are folded into this spec below.

## Context / problem

Watching a video at night means leaving the player for the brightness slider or the hardware
buttons. Other Android players let the learner swipe up or down on the video: the left half for
brightness, the right half for volume. DualSub Replay has no such gesture; the player is
YouTube's page in one WebView, and a vertical swipe there currently scrolls the page.

## Goals

- A clear up/down swipe that starts on the video changes brightness (left half) or media volume
  (right half): up is more, down is less.
- It works wherever the video shows: the portrait video area, landscape, and fullscreen.
- Taps, double taps, long presses, the word tap bar, the progress bar, the floating subtitle
  box's own drag, page scrolling outside the video, and Shorts keep working exactly as now.
- A short HUD shows the new brightness; volume uses Android's own volume panel.
- One switch in Settings → Playback turns the swipes off, on by default.

## Non-goals

- No change to the phone's system brightness (it needs the "Modify system settings" special
  access) and no new permission.
- No brightness or volume change from a swipe outside the video (comments, recommendations, the
  transcript panel), on Shorts, or on pages without a player.
- No new buttons on the player, no speed/volume slider, no per-app volume, no persistence of a
  chosen brightness across app restarts.
- No change to the page scripts, caption contract, or the one-WebView rule.

## User-visible behavior

- With a video on screen, starting a touch on the video and moving the finger up or down by more
  than the touch slop (and more than sideways) adjusts: left half = window brightness (5 % to
  100 % of the video's height for the full range), right half = media volume (Android's volume
  panel appears).
- A short pill above the video shows the brightness (sun icon) or the volume (speaker icon) while
  it changes and hides about a second after the finger stops. The phone's own volume panel is not
  shown (owner request 2026-12-11).
- Holding the finger on YouTube's player normally plays at 2x for as long as it is held. A swipe
  keeps the finger there too, so it must not change the playback speed: the speed is the one the
  video had before the touch, and it stays that way after the finger lifts.
- Anything shorter, or mostly sideways, stays with the page: the swipe scrolls as today when it
  starts on comments or recommendations, taps show YouTube's controls, and the progress bar
  scrubs.
- Shorts and pages with no player (home, search, sign-in) keep their current gestures.
- Leaving the app lets the phone return to its own brightness; within one app session the chosen
  brightness stays, as in other players. The swipe never goes below 5 %, so the screen cannot be
  made black by accident.
- Settings → Playback: "Brightness and volume swipes" (on by default). Off: no change to any
  touch.

## Technical constraints / invariants

- One WebView ([areas/player.md](../project/areas/player.md)); the page keeps receiving every
  touch that is not a player swipe, so tapping the video, double tapping, long-pressing a link
  and scrubbing are untouched.
- Page scripts and caption extraction are not modified; no `fetch` is added. One new page script
  keeps the page's playback speed out of a swipe (`ui/PlayerSwipeScripts.kt`): it re-verifies the
  executing origin (`https:` + `*.youtube.com`), is installed before the player loads, remembers
  the video's speed at the page's own touch start, and while the app says a swipe is running drops
  the page's `playbackRate` writes (YouTube's press and hold). It never sets a speed of its own and
  lets go by itself after 8 s if the app's end never arrives.
- No permission is added to the manifest; brightness is `Window.attributes.screenBrightness` on
  the activity window and, in fullscreen, on its dialog window.
- Strings: six new keys in every interface language (`AppLanguageTest`).
- New switch: `SearchableSetting` entry and a `SETTING_SPECS` entry (`share`, boolean), so search
  finds it and the setting travels in shared setups like the touch lock.
- One-shot brightness HUD; no looping animation while a video plays.

## Proposed approach / plan

1. `ui/PlayerGestures.kt`:
   - `PLAYER_GESTURES_PREFERENCE` (`player_swipes`, default on), `readPlayerSwipes`,
     `rememberPlayerSwipesEnabled()`.
   - Pure helpers, unit tested: `playerGestureSide`, `draggedLevel`, `mediaVolumeForLevel`, and
     `PlayerGestureRecognizer` (touch slop, vertical-vs-sideways ratio, lap since recognition).
   - `PlayerGestureController`: called from a view's touch dispatch before the page's own
     handling; returns `true` only for the moves (and the matching up/cancel) of a player swipe,
     after sending the page an `ACTION_CANCEL` so its pressed/scroll state does not stick.
     Applies either the window brightness or the media volume.
   - `PlayerWindowBrightness`: the chosen level plus the registered windows (activity and
     fullscreen dialog), and the display's current brightness as the first drag's start.
   - `playerGestureHud` flow, `showPlayerGestureHud(side, level)`, and `PlayerGestureHud`, one
     themed pill that picks the brightness or the volume icon and value by `PlayerGestureSide`
     and hides itself a second after the last change. `applyMediaVolume` sets the stream without
     `FLAG_SHOW_UI` and answers the step it set, so the pill shows the level Android kept.
2. `ui/PlayerSwipeScripts.kt` (new): `WEB_SWIPE_SPEED_GUARD_SCRIPT` (document start) and
   `webSwipeSpeedGuardScript(active)`, plus `SwipePageScripts`, which reaches the page WebView the
   swipe controller was built before. `PlayerGestureController` calls it (`onSwipeSpeedGuard`) when
   a swipe takes the touch and when the finger lifts.
2. `ui/OffScreenPlaybackWebView.kt`: both hosts (the page WebView and the fullscreen frame) take
   an optional gesture controller and offer it every touch before their own dispatch.
3. `ui/YouTubeBrowserScreen.kt`: `SingleYouTubePage` remembers the page's last player frame from
   the playback poll (fresh, unlike the kept `youtubePlayerFrame`), builds the inline controller
   (video bottom from that frame, only on a playable non-Shorts page) and the fullscreen
   controller (whole dialog), and registers the activity and dialog windows for brightness. It also
   installs the speed guard script at document start and attaches `SwipePageScripts` to the page
   WebView.
4. `ui/LearningPlayerRoot.kt`: draws `PlayerGestureHud` (brightness or volume, each with its own
   icon) beside the app and in the fullscreen overlay.
5. `ui/SleepTimerRow.kt` (`PlaybackSettingsSection`), `ui/SettingsSearch.kt`,
   `data/SettingsTransfer.kt`: the switch, search entry and backup scope.
6. Strings in `values*` (`strings_player.xml`, `strings_settings.xml`), `AppLanguageTest`
   coverage, and the player area doc.
7. Unit tests for the helpers and recognizer; an instrumented test that a swipe is consumed while
   a tap and a sideways drag are not, and that the activity window's brightness changed.

## Acceptance criteria

- [ ] An up swiping gesture that starts on the left half of the video raises the activity window
      brightness; down lowers it; the level never leaves 5–100 % (`PlayerGesturesTest`).
- [ ] The same on the right half sets the media volume to the matching step
      (`PlayerGesturesTest`, instrumented `PlayerGestureTouchTest`) and shows the volume pill with
      its own icon, not Android's panel (`PlayerGestureHudUiTest`).
- [ ] A swipe locks the page's playback speed for its length and lets go when the finger lifts; a
      tap or a sideways drag never locks it (`PlayerSwipeScriptsTest`, `PlayerGestureTouchTest`,
      owner's phone for YouTube's own press and hold).
- [ ] A tap, a long press, a sideways drag and a drag that starts below the video are not
      consumed, so the page receives them (`PlayerGestureTouchTest`).
- [ ] The gesture is inert on Shorts, on pages with no player, and with the setting off
      (`PlayerGesturesTest`, `PlayerGestureTouchTest`).
- [ ] The pill shows the level and disappears about a second after the last change
      (`PlayerGestureHudUiTest`).
- [ ] Settings → Playback shows the switch, Search finds it, and it is on for a new user
      (`SettingsSearchTest`, `SettingsTransferTest` coverage unchanged).
- [ ] `.\gradlew.bat formatCheck complexityCheck testDebugUnitTest lintDebug assembleDebug` passes.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `.\gradlew.bat testDebugUnitTest --tests "com.kienhoang.dualsubreplay.ui.PlayerGesturesTest"`, `PlayerSwipeScriptsTest`, and `AppLanguageTest`, `SettingsSearchTest`, `SettingsTransferTest` | JVM, offline |
| Android lint/build | `.\gradlew.bat formatCheck complexityCheck lintDebug assembleDebug` | JVM, offline |
| Managed-device/emulator | `PlayerGestureTouchTest`: swipe consumes, tap/sideways drag do not; window brightness changes; media volume step follows the level; the speed guard turns on and off with a swipe. `PlayerGestureHudUiTest`: brightness and volume pills | API 36 emulator |
| Physical-device/manual | Owner on a phone: swipe both halves on a live portrait video, landscape and fullscreen; check scrolling, taps, the subtitle box drag, Shorts and the switch | Owner's phone, live YouTube |
| Live YouTube | The gesture only starts on a reported player frame; confirm on a real watch page and ads | Owner/emulator with network |
| Performance (baseline/target) | No new polling or timers; the HUD is one shot per swipe | Code review |
| Documentation/process | This spec and `docs/project/areas/player.md` | Repo |

## Risks / edge cases

- **Page scrolling on the video.** A vertical swipe that starts on the video no longer scrolls
  YouTube's page; that is the point of the gesture, and the area below the video still scrolls.
  The switch turns it back.
- **Stale player frame.** The app keeps the last reported frame on purpose for the panel. The
  swipe therefore uses the frame of the current poll and a playable, non-Shorts page address, so
  the home page and Shorts never inherit it.
- **Brightness safety.** 5 % floor; the phone's own brightness returns after the app is left.
- **Fullscreen window.** Fullscreen is a separate dialog window, so its brightness is set on that
  window while it exists; both windows are registered so leaving fullscreen keeps the level.
- **Do Not Disturb.** Volume changes can be refused; the app ignores the refusal rather than
  crash, and the pill shows the level the phone reports keeping.
- **YouTube's press and hold.** While a swipe runs the page may not change the video's speed, so a
  speed change the app itself asks for in that same second (slow replay's restore, skip silence's
  gap rate) is dropped; the next change puts the speed right, and the guard never sets a speed.
  That is the price of never letting 2x into a swipe, and it is documented here on purpose.
- **Multi-touch.** A second finger drops the gesture; the page gets no partial gesture, and the
  speed lock ends with it.

## Release intent

`release:patch` — reaches the APK (`app/src/main/**` changes), ships in the next release the owner
decides on. Merging publishes nothing.

## Implementation result

- `ui/PlayerGestures.kt` (new): the `player_swipes` switch (`readPlayerSwipes`,
  `rememberPlayerSwipesEnabled`), the pure helpers and the recognizer, `PlayerGestureController`,
  `PlayerWindowBrightness` (activity and fullscreen dialog windows; `Settings.System.SCREEN_BRIGHTNESS`
  as the first drag's start, 5 % floor), `applyMediaVolume`, and one pill (`PlayerGestureHud`) that
  shows the brightness (sun) or the volume (speaker) with its own icon and value.
- `ui/PlayerSwipeScripts.kt` (new, owner request 2026-12-11): `WEB_SWIPE_SPEED_GUARD_SCRIPT`,
  installed at document start on the video-site origins and active only on `https:` + `*.youtube.com`.
  It remembers the video's `playbackRate` at the page's own `touchstart` and, while the app's swipe
  guard is on, drops the page's rate writes on `HTMLMediaElement.prototype.playbackRate`; turning
  it on first puts back the rate the touch started with (a hold that already fired is undone), and
  it lets go by itself after 8 s. `webSwipeSpeedGuardScript(active)` turns it on/off, and
  `SwipePageScripts` sends it to the page WebView the controller was built before.
- `ui/OffScreenPlaybackWebView.kt`: both hosts offer each touch to the controller before their own
  dispatch (`OffScreenPlaybackWebView`, and `OffScreenPlaybackFrame` whose `swipes` parameter is
  placed before the trailing `keepPlaying` lambda so existing call sites keep compiling).
- `ui/YouTubeBrowserScreen.kt`: `SingleYouTubePage` keeps the page's last URL and player frame from
  the playback poll (a fresh flow, separate from the kept `youtubePlayerFrame`), builds the inline and
  fullscreen controllers, and registers the activity window (`Context.playerActivity()`) and the
  fullscreen dialog window. It installs the swipe speed guard with the other document-start scripts
  and attaches `SwipePageScripts` to the page WebView; the fullscreen controller uses the same page
  WebView for the guard, because the fullscreen video is the page's own element. `playerFrameBottomPx`
  also refuses a frame taken in another view shape (a turn, split screen) instead of using a stale bottom.
- `ui/LearningPlayerRoot.kt`: the pill at the top of the player beside the app and centred in the
  fullscreen window, clear of the subtitle box at either end.
- Settings: the switch in `PlaybackSettingsSection` (`ui/SleepTimerRow.kt`), `SearchableSetting.PLAYER_SWIPES`,
  `"player_swipes" to share(B)` in `SETTING_SPECS`, and the key in `RESETTABLE_SETTING_KEYS` with
  `SubtitleHighlightTest`'s expected list, so "Reset all settings" turns the swipes back on.
- Strings: `player_brightness`, `player_brightness_percent`, `player_volume`, `player_volume_percent`,
  `settings_player_swipes_title`, `settings_player_swipes_description` in all nine `values*` folders.
- Volume now has its own pill (speaker icon, the step Android kept) and `applyMediaVolume` no longer
  passes `FLAG_SHOW_UI`, so Android's panel does not appear (owner request 2026-12-11).
- The speed guard is on for every swipe, both halves; a tap, a long press and a sideways drag never
  turn it on, so YouTube's own press and hold still works outside a swipe.
- Deviations from the plan: `Display.getBrightnessInfo()` is not used. The `android.jar` on this
  machine's installed SDK lacks it, so the first drag starts from the legacy `SCREEN_BRIGHTNESS`
  setting (0..255, clamped); a device that reports a wider range instead starts at the top on the
  first swipe and is exact afterwards.
- Known limitation: the brightness is a window override, so a Compose dialog window (Settings,
  Practice, the whole transcript) shows at the phone's own brightness while it is open. The video
  behind it stays as set.

## Validation result

Environment: Linux host, JDK 21, Android SDK with API 37.2, no emulator or device attached. The
Gradle wrapper script is CRLF and does not run under `/bin/sh` here, so the same wrapper main class
was invoked directly: `java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain …`.

| Check | Result |
| --- | --- |
| `testDebugUnitTest` (whole suite, 1,799 tests) | Ran. `PlayerGesturesTest` (8), `AppLanguageTest`, `SettingsSearchTest`, `SubtitleHighlightTest`, `BackupSharingTest` pass. 3 unrelated failures: `GermanGrammarEvalTest.second/third/fourthHeldOutSetIsUntouchedAndReported`. This checkout has `core.autocrlf=true`, so those TSVs are CRLF in the working tree while the test hashes the bytes; their LF hashes match the expected values exactly, so CI on Linux (LF) passes and this change is not involved. |
| `formatReport` + `tools/check_format_ratchet.py` | Ran: ratchet passes (new file has zero violations). |
| `complexityCheck` (detekt) | Ran: 0 code smells. |
| `lintDebug` | Ran: no new findings (the only warning in the report is the existing `RequiresFeature` one). |
| `assembleDebug`, `assembleDebugAndroidTest` | Ran: both APKs build, so the new instrumented tests compile. |
| `PlayerGestureTouchTest`, `PlayerGestureHudUiTest` | Compiled, **not run**: this machine has no emulator image or attached device. Behaviour (brightness level on the window, volume step, tap/sideways passthrough, guard on/off, brightness and volume pills) is unverified on a device. |
| Owner phone / live YouTube | Not run here. Real-page behaviour (YouTube's own gestures, ads, Shorts, landscape, fullscreen) still needs the owner or an emulator. The owner reported the press-and-hold 2x during a volume swipe on the phone; the speed guard is the fix and needs the owner's phone to confirm. |

Later run (same day, after the owner's update about the volume pill and the 2x):

| Check | Result |
| --- | --- |
| `testDebugUnitTest` (targeted: `PlayerSwipeScriptsTest`, `PlayerGesturesTest`, `AppLanguageTest`, `SettingsSearchTest`, `PlaybackArchitectureTest`) | Ran: 53 tests, all pass (one `PlayerSwipeScriptsTest` assertion failed first and was corrected with the script restructure). |
| `formatCheck` | Ran: passes after reformatting the two new `Player…` main files. |
| `complexityCheck` (detekt) | Ran: passes. |
| `assembleDebugAndroidTest`, `lintDebug` | Ran: build and lint pass; both new instrumented tests compile. |
| Phone test of the speed guard | **Not run**: needs a device with live YouTube. The guard's JS was not executed here, so whether YouTube's hold ends quietly or still flashes its 2x message while the speed holds is unverified. |

Remaining criteria are the device rows above; CI's managed-device job runs the two instrumented
tests.
