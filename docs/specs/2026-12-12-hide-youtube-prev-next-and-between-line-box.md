# Hide YouTube's Previous/Next video buttons and the between-lines subtitle box

## Status

Implemented. Owner request in conversation, 2026-12-12, with the scope answers in the same
conversation:

- Hide YouTube's own **Previous video** and **Next video** buttons in the page player, not the
  app's ⏮ / ⏭ line buttons.
- Between two subtitle lines, hide the subtitle box instead of saying "Waiting for the next
  caption…"; keep the loading, error and no-captions boxes.
- Always on, with no new setting, string or settings-search entry.

Existing authorization covers this work; it does not authorize merge or release.

## Context / problem

The app plays YouTube in one WebView. The mobile player puts **Previous video** and **Next
video** buttons beside play/pause; tapping them (often by accident while seeking) leaves the
video for a playlist neighbour or a recommendation. The app also has its own ⏮ / ⏭ line
buttons, which are not the subject of this change.

Between two subtitle lines the learner sees a dark box saying "Waiting for the next caption…",
which adds a recurring empty box to the video and is not what YouTube's own captions do.

## Goals

- YouTube's Previous video and Next video buttons are not drawn on any YouTube page in the
  app, in portrait, landscape and fullscreen. Play/pause, seek, captions, settings and
  fullscreen stay.
- Between two lines, the subtitle box and its edge ⏮ / ⏭ buttons disappear; the next line brings
  the box back. Loading, error and no-captions statuses still show their box.
- No new switch, string or route: this is the app's default player behavior.

## Non-goals

- No change to the app's ⏮ / ⏭ on a line, their Study tools switch, or their placement.
- No change to YouTube's autoplay, end-screen recommendation cards, transcript panel, or the
  browser extension.
- No blocking of page requests, clicks, or YouTube settings.

## User-visible behavior

- On a YouTube watch page, the player no longer shows the two buttons that jump to another
  video. A playlist can still be moved by choosing a video in the page.
- While no line is showing, there is no subtitle box and no ⏮ / ⏭; the next line shows the box
  again. A loading hint, translation error or the no-captions card still shows its box, without
  line buttons.
- The existing ⏮ / ⏭ behavior on a line is unchanged: they play the previous or next line,
  stay paused while the video is paused, and follow the Study tools switch.

## Technical constraints / invariants

- Page scripts keep re-verifying the executing origin (`https:` + `*.youtube.com`) and only add
  a style element; no request, click or caption/playback setting changes
  ([player area](../project/areas/player.md), `PlaybackArchitectureTest`).
- One WebView and its document-start scripts stay as they are; the new style uses the same
  document-start plus `onPageFinished` path as the "Open App" style.
- The overlay still gets its content from `learningOverlayContent`; no status text is invented
  between lines, and the box stays dark on every theme.

## Proposed approach / plan

1. `ui/YouTubeWebScripts.kt`: add `YOUTUBE_PREV_NEXT_VIDEO_CSS` and
   `WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT` with the mobile classes
   (`.player-middle-controls-prev-next-button`), the newer mobile buttons by their
   `aria-label` inside `.player-controls-middle-core-buttons`, and the desktop
   `.ytp-prev-button` / `.ytp-next-button`; the script adds one style element after an origin
   check.
2. `ui/YouTubeBrowserScreen.kt`: register the script as a document-start script and run it again
   in `onPageFinished` for YouTube pages.
3. `ui/CaptionPresentation.kt`: drop `LearningOverlayContent.betweenLines`, make
   `hasLineButtons()` depend only on `segment`, remove the waiting-status fallback and the
   between-lines time lookups; `ui/LearningPlayerRoot.kt` no longer falls back to
   `playbackTimeMs()`, which is removed from `ui/AppViewModel.kt`.
4. Remove the now-unused `player_waiting_next_caption` string from all interface languages.
5. Tests and docs: a new `HidePrevNextVideoScriptTest`; update the overlay unit test and the
   device test that expected the waiting box; update the study-tools/player area files and note
   that the 2026-12-07 spec's between-lines part is superseded.

## Acceptance criteria

- [x] The injected script checks the YouTube origin, adds only a style and uses no request,
      click or `preventDefault`; its selectors cover the mobile and desktop player buttons
      (`HidePrevNextVideoScriptTest`).
- [x] A live YouTube watch page hides its Previous video and Next video buttons while
      play/pause, seek, captions, settings and fullscreen remain (checked on the connected
      phone; no committed screenshot).
- [x] Between two lines `learningOverlayContent` returns null, so neither the box nor its edge
      buttons draw; the next line brings the box back (`LearningPlayerRootTest`).
- [x] Loading, error and no-captions states still return a box without line buttons
      (`LearningPlayerRootTest`, `NoCaptionsOverlayTest`).
- [x] ⏮ / ⏭ on a line still play the previous/next line and keep the paused state
      (`StudyPlaybackTest`; the device test compiles).
- [x] No new setting or string; the waiting string is gone from every `values*` folder.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest --tests "com.kienhoang.dualsubreplay.ui.HidePrevNextVideoScriptTest" --tests "com.kienhoang.dualsubreplay.ui.LearningPlayerRootTest" --tests "com.kienhoang.dualsubreplay.ui.StudyPlaybackTest" --tests "com.kienhoang.dualsubreplay.ui.NoCaptionsOverlayTest"` passes | Local |
| Android lint/build | `./gradlew formatCheck complexityCheck lintDebug assembleDebug` passes | Local/CI |
| Managed-device/emulator | `ListenPlaysAndLineButtonsUiTest` (updated) compiles and passes on the API 36 managed device | CI |
| Physical-device/manual | On a phone with a YouTube video: the player shows no Previous/Next video buttons; between lines the subtitle box disappears and returns with the next line | Owner phone |
| Live YouTube | A watch page still plays, seeks, shows captions and fullscreen with the style active | Owner/CI not possible offline |

## Risks / edge cases

- YouTube's class names change. The script also matches the newer mobile buttons by their
  English `aria-label`; if YouTube renames both, the buttons return and the style needs a
  selector update. It cannot break playback, requests or the app's own controls.
- Hiding `.ytp-prev-button` / `.ytp-next-button` also removes them on the desktop player, which
  the WebView normally does not load; that is intended if a desktop page is opened.
- Removing the waiting box also removes the only between-lines ⏮ / ⏭. This supersedes the
  between-lines half of [the 2026-12-07 spec](2026-12-07-line-buttons-between-lines-listen-first-pause.md);
  its Listen first pause behavior stands.

## Release intent

`release:patch`: changes `app/src/main/**` (page script and subtitle presentation), so the APK
changes. No label is needed. Merging publishes nothing; the change ships in the next release the
owner decides on.

## Implementation result

- `ui/YouTubeWebScripts.kt`: `WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT` injects
  `YOUTUBE_PREV_NEXT_VIDEO_CSS` (mobile class, newer mobile `aria-label` buttons, desktop
  `.ytp-*` buttons) after the YouTube origin check.
- `ui/YouTubeBrowserScreen.kt`: the script is a document-start script and runs again after
  YouTube pages finish loading, beside the "Open App" style.
- `ui/CaptionPresentation.kt`: removed `betweenLines`, the waiting status and
  `lineBeforeTime` / `lineAfterTime`; between lines the content is null.
- `ui/LearningPlayerRoot.kt`: line buttons use the shown line only; `ui/AppViewModel.kt` lost the
  now-unused `playbackTimeMs()`.
- Removed `player_waiting_next_caption` from all 9 `strings_player.xml` files.

## Validation result

Run on this Linux checkout with JDK 21 on 2026-12-12:

- `testDebugUnitTest` (full): 1,806 tests, 3 failed. All three are
  `GermanGrammarEvalTest` held-out hash checks: Git checked `de-grammar-heldout-{2,3,4}.tsv`
  out with CRLF on this machine, so their SHA-256 no longer matches the LF hashes in the test.
  This is unrelated to the change. The affected classes pass: `HidePrevNextVideoScriptTest`
  3/3, `LearningPlayerRootTest` 21/21, `StudyPlaybackTest` 41/41, `NoCaptionsOverlayTest` 7/7.
- `formatCheck`, `complexityCheck`, `lintDebug`, `assembleDebug` and
  `assembleDebugAndroidTest`: passed.
- Device: `adb install -r app/build/outputs/apk/debug/app-debug.apk` succeeded on the
  connected phone. A real YouTube video opened in the app and its player controls showed
  play/pause, the seek bar, CC, settings and fullscreen, with no Previous/Next video buttons.
  The between-lines disappearance was not observed live (the phone was left in the transcript
  panel view); it rests on the unit tests above, and the owner asked to stop testing there.
- Managed-device `ListenPlaysAndLineButtonsUiTest`: not run locally; it compiles. CI runs it on
  the API 36 managed device.
