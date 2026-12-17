# Two-finger video zoom in fullscreen

## Status

Implemented. Owner request 2026-12-17 ("when in fullscreen, add 2 figures magnify
function"), with the scope answered in the same conversation: video only (not the subtitle box),
operation like the YouTube Android app, and no double-tap reset. The owner installed the debug APK
on their phone and confirmed it works (2026-12-17). Existing authorization covers the work; merge
and release still need the owner's go-ahead.

## Context / problem

In fullscreen the video fills the dialog window and there is no way to magnify small details
(slides, signs, text in a scene) without leaving the app for Android's accessibility zoom. The
YouTube Android app lets a learner pinch the fullscreen video to zoom in, pan around the enlarged
frame and pinch back out to the original size. DualSub Replay has no such gesture; its fullscreen
touches go to YouTube's page (and its brightness/volume swipes).

## Goals

- In fullscreen only, a two-finger pinch zooms the video itself (1x to 8x, like the YouTube app),
  anchored under the fingers, and stays at the new level after the fingers lift.
- Pinching back in returns to the original size; a small pill shows "Original" or the current
  level (for example "2.0x") while it changes.
- While zoomed, a one-finger drag pans the enlarged video, limited so no empty space appears
  around it.
- A double tap is not a reset: it still goes to YouTube as before. Leaving fullscreen resets the
  zoom to the original size.
- The subtitle box stays at its normal size and stays readable; only the video is magnified.
- At 1x, the existing brightness/volume swipes and YouTube touches behave as before. When zoomed,
  a one-finger drag pans instead of changing brightness/volume.

## Non-goals

- No pinch zoom outside fullscreen (portrait, landscape watch page, Shorts, transcript panel).
- No scaling of the app's subtitle box, line buttons or other Compose overlays.
- No new setting, switch, search entry or backup key.
- No double-tap reset, no new on-screen zoom buttons, no page script or change to YouTube's
  controls, captions or fullscreen view.
- No change to the video player architecture or the one-WebView rule.

## User-visible behavior

- Fullscreen, two fingers spreading apart on the video: the video zooms in around the fingers,
  up to 8x, and stays zoomed when the fingers lift. Two fingers moving together also pans.
- Fullscreen, two fingers pinching together: the video zooms back out; at 1x the pill reads
  "Original" and the picture is back to its normal size.
- Fullscreen while zoomed: one finger dragging moves around the enlarged video; the picture stops
  at the edges so the frame never shows a gap. A tap still reaches YouTube (controls, seek), and a
  double tap still does YouTube's normal action, not a zoom reset.
- While a pinch changes the level, a pill shows the current level and hides about a second after
  the last change. The app's subtitle box, line buttons and zoom pill do not magnify.
- Leaving fullscreen resets the video to 1x; re-entering starts at 1x again.
- Brightness/volume swipes still work at 1x in fullscreen. At a zoom above 1x a one-finger drag is
  the pan gesture, so it does not change brightness or volume; pinch back to 1x to use them again.
- A two-finger tap without spreading or pinching stays with YouTube; no zoom is taken over until
  the fingers actually move past the touch slop.

## Technical constraints / invariants

- One WebView and the existing fullscreen custom view stay as they are
  ([player area](../project/areas/player.md)); no page script, caption, navigation or request
  change is added.
- The fullscreen dialog already hosts Chromium's custom view inside `OffScreenPlaybackFrame`
  (`ui/OffScreenPlaybackWebView.kt`), with the Compose subtitle overlay beside it. The zoom
  controller transforms only that custom view (the frame's child), so the Compose overlay is not
  scaled. The frame remains the touch host and keeps offering events to the brightness/volume
  controller.
- Touch takeover uses `PlayerTouchOutcome` and the existing page-touch cancel path, so YouTube's
  page does not keep a pressed touch while the app pinches or pans.
- No new permission, network call, timer loop or background work; the zoom pill is one-shot like
  the brightness/volume pill.
- Strings: two new keys in every interface language (`AppLanguageTest`).

## Proposed approach / plan

1. `ui/PlayerZoom.kt` (new): pure helpers (`clampPlayerZoom`, `clampPlayerZoomTransform`,
   `zoomedTransform`, `pannedTransform`, `PlayerZoomTransform`), `PlayerZoomController` (touch
   recognizer and transform math for pinch/pan, reset), and the one-shot `PlayerZoomHud` pill with
   its `playerZoomHud` flow.
2. `ui/OffScreenPlaybackWebView.kt`: `OffScreenPlaybackFrame` takes an optional
   `PlayerZoomController`, offers each touch to it before the swipe controller, cancels the page
   touch on `TAKE_OVER`, cancels the swipe state when zoom takes over, and resets zoom when the
   frame gets a new size.
3. `ui/YouTubeBrowserScreen.kt`: create one controller per fullscreen session targeting
   `session.view`, pass it to `OffScreenPlaybackFrame`, and reset it when the fullscreen dialog
   leaves composition.
4. `ui/LearningPlayerRoot.kt`: draw `PlayerZoomHud` in the fullscreen overlay, centred like the
   brightness/volume pill so it stays clear of the subtitle box.
5. Strings: `player_zoom_original` and `player_zoom_level` in all nine `values*` folders
   (`strings_player.xml`).
6. Tests: unit `PlayerZoomTest` for the transform/limits; instrumented `PlayerZoomTouchTest` for
   pinch/pan/tap/zoom-out/reset and the frame's touch routing, and `PlayerZoomHudUiTest` for the
   pill.
7. Docs: this spec and `docs/project/areas/player.md`.

## Acceptance criteria

- [ ] Pinching out on the fullscreen video zooms the frame's child up to 8x around the pinch
      focus; pinching in returns to 1x with no translation (`PlayerZoomTest`,
      `PlayerZoomTouchTest`).
- [ ] A one-finger drag while zoomed pans and is clamped to the scaled bounds; at 1x it is not
      consumed by the zoom controller (`PlayerZoomTest`, `PlayerZoomTouchTest`).
- [ ] A tap and a two-finger tap without movement pass through to the page; the first pinch/pan
      move takes over and cancels the page's touch (`PlayerZoomTouchTest`).
- [ ] Reset (leaving fullscreen or a size change) returns the video to 1x and zero translation
      (`PlayerZoomTouchTest`).
- [ ] The zoom pill shows "Original" at 1x and the level at higher zoom, and hides about a second
      after the last change (`PlayerZoomHudUiTest`).
- [ ] Existing brightness/volume swipe behavior and tests stay intact, and the subtitle box is not
      scaled.
- [ ] `formatCheck`, `complexityCheck`, targeted unit tests, `lintDebug` and `assembleDebug` pass.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `PlayerZoomTest`, `PlayerGesturesTest`, `AppLanguageTest` pass | JVM, offline |
| Android lint/build | `formatCheck complexityCheck lintDebug assembleDebug assembleDebugAndroidTest` pass | JVM, offline |
| Managed-device/emulator | `PlayerZoomTouchTest`, `PlayerZoomHudUiTest` pass; existing `PlayerGestureTouchTest` and `PlayerGestureHudUiTest` still pass | API 36 emulator / attached phone |
| Physical-device/manual | Owner on a phone: pinch out/in and pan on a live fullscreen video, check the pill, subtitle box, double tap and leaving fullscreen | Owner's phone, live YouTube |
| Live YouTube | Confirm the fullscreen custom view scales and pans on a real watch page | Attached phone / owner |
| Performance (baseline/target) | No new polling, timers or page scripts; transform only on gesture moves; one-shot HUD | Code review |
| Documentation/process | This spec and `docs/project/areas/player.md` | Repo |

## Risks / edge cases

- **SurfaceView scaling.** Chromium's fullscreen custom view may contain a `SurfaceView`; the
  project's minSdk is 26, where SurfaceView follows view transforms, but the actual phone must
  confirm the picture scales rather than only its wrapper.
- **Overlap with brightness/volume swipes.** While zoomed, a one-finger drag is the pan gesture;
  the swipes stay available at 1x. This matches the YouTube app's one-finger pan and is documented
  above.
- **Touches on the subtitle box.** The Compose subtitle box is above the video; a pinch that
  starts on the box stays with the box and does not zoom. Pinching the video area works.
- **Leaving fullscreen or resizing.** The dialog's controller is reset on disposal and on a frame
  size change (rotation, insets), so the next fullscreen starts at 1x.
- **Two-finger tap.** No zoom is taken over until the span or focus moves past the touch slop, so
  YouTube's own two-finger tap is not stolen.

## Release intent

`release:patch` — reaches the APK (`app/src/main/**` changes), ships in the next release the owner
decides on. Merging publishes nothing.

## Implementation result

Implemented as planned, with these details and deviations:

- `ui/PlayerZoom.kt` (new): pure transform helpers (`PlayerZoomTransform`, `clampPlayerZoom`,
  `clampPlayerZoomTransform`, `zoomedTransform`, `pannedTransform`) with unit tests, plus
  `PlayerZoomController`: a two-finger pinch zooms the target video view between 1x and 8x around
  the pinch focus, a one-finger drag while zoomed pans (clamped to the scaled frame), and a
  second finger during a pan turns it into a pinch. A tap, a two-finger tap and every single-finger
  touch at 1x pass through; the first pinch/pan move takes over with `TAKE_OVER` and the host ends
  the page's touch. `reset()` restores the original size and clears the zoom pill.
- `PlayerZoomHud`: one-shot centred pill showing `Original` at 1x or the level (for example
  `2.0x`), hiding one second after the last change. It shares the centre spot with the
  brightness/volume pill and the two clear each other.
- `ui/OffScreenPlaybackWebView.kt`: `OffScreenPlaybackFrame` takes the zoom controller, offers each
  touch to zoom before the brightness/volume swipe controller, cancels the child's page touch on
  `TAKE_OVER`, cancels an in-progress swipe when zoom takes over, and resets zoom when its size
  changes. `PlayerGestureController` gained `cancel()` for that hand-over.
- `ui/YouTubeBrowserScreen.kt`: one `PlayerZoomController` per fullscreen session targets
  `session.view` (Chromium's fullscreen custom view), resets when the dialog leaves composition,
  and a new custom view starts with identity scale/translation.
- `ui/LearningPlayerRoot.kt`: draws `PlayerZoomHud` in the fullscreen overlay.
- Strings: `player_zoom_original` and `player_zoom_level` in all nine `values*`
  `strings_player.xml` files.
- Deviations: the zoom pill is centred like the existing brightness/volume pill rather than at the
  top of the video, so it stays clear of the subtitle box; while zoomed, a one-finger drag pans
  instead of changing brightness/volume, so the swipes are available at 1x only (the pan has to
  own the one-finger drag to match the YouTube app); a frame size change also resets zoom. No new
  setting, page script, permission, WebView or background work was added.

## Validation result

Environment: Linux host, JDK 21, Android SDK API 37.2, attached phone `23013RK75C` (Android 15).

| Check | Result |
| --- | --- |
| Unit tests (`PlayerZoomTest`, `PlayerGesturesTest`, `AppLanguageTest`) | Ran and passed with `testDebugUnitTest --tests ...` |
| `formatCheck` | Passed (ratchet: new files zero violations) |
| `complexityCheck` | Passed (detekt: 0 code smells) |
| `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` | Passed; `PlayerZoomTouchTest` and `PlayerZoomHudUiTest` compile |
| Managed-device/emulator | `connectedDebugAndroidTest` attempted on the attached phone, but installing the test APK was blocked by the phone (`INSTALL_FAILED_USER_RESTRICTED`), so the two new instrumented tests have not been run locally; PR CI's managed-device job runs them. |
| Physical-device/manual | The debug APK was installed on the owner's phone and the owner confirmed the fullscreen zoom works (2026-12-17). |
| Live YouTube | The owner tested the debug build on the phone; no offline test establishes live YouTube behavior. |
| Performance (baseline/target) | No new polling, timers, page scripts or loops; transforms run only on gesture moves and the HUD is one-shot. |
| Documentation/process | This spec and `docs/project/areas/player.md` updated. |

Remaining checks: the two new instrumented tests need PR CI (or a device that allows the test APK)
to run; owner phone confirmation covers the main fullscreen pinch/pan path.
