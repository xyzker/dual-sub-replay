# Fullscreen subtitle tap and transcript follow

## Status

Implemented. The debug APK was installed on the owner's phone over adb on 2026-12-11 and the
owner tested it there: it works. The new Compose tests compile but were not run locally; CI runs
them. Merge and release still need the owner's go-ahead.

## Context / problem

The owner reported two annoyances on a phone:

1. In fullscreen, a tap on the subtitle box (often an empty spot on a line) toggles its
   settings and close buttons. The box then grows to make room for them. A tap while watching
   should not change the box.
2. In the transcript panel (not fullscreen), scrolling away from the playing line lasts only
   while the learner browses (2 s after the drag stops). When playback moves to the next line,
   the list scrolls back to the playing line, pulling the text out from under the reader.

## Goals

- A tap on the fullscreen subtitle box keeps its size and does not show the settings or close
  buttons. A deliberate long press still reaches them, so closing the box in fullscreen and
  changing its settings stay possible.
- After the learner scrolls the transcript, playback does not move the list until the playing
  line is on screen again or the learner taps the "Now playing" pill. This covers Moves down and
  In the middle.

## Non-goals

- No change to the box's tap-to-settings behavior outside fullscreen (the box on the video in
  the overlay view and on Shorts), where the panel also offers settings and close.
- No change to the "Now playing" pill: it still hides 2 s after scrolling stops, comes back on
  the next scroll, and is the quick way back.
- No new setting, string, host or background work.

## User-visible behavior

- Fullscreen: a tap on a word still opens that word (with Tap word for definition on); a tap on
  empty space only records the page touch, so ⏮ and ⏭ can show. The box does not resize.
  Holding the box still shows its settings and close buttons for 2.5 s, as before.
- Transcript panel: scrolling up or down keeps the transcript where the learner put it while
  the video plays on. It follows playback again once the playing row is visible (they scrolled
  back to it) or after tapping "Now playing", which scrolls to the playing line.

## Technical constraints / invariants

- Unit tests stay plain JUnit4; Compose behavior is covered by instrumented tests.
- The transcript still follows a seek while the learner has not scrolled away; scrolls the app
  makes itself do not count as browsing.
- One WebView and the page-script invariants are untouched.

## Proposed approach / plan

1. `ui/LearningPlayerRoot.kt`: in fullscreen, replace the box's tap toggle with `onInteraction`
   only and add a long-press toggle on the surface. `ui/PhraseSelection.kt` gets an optional
   blank long press for the selectable lines, used only in fullscreen, so a long press on a word
   still selects the word instead.
2. `ui/JumpBackPill.kt`: add `rememberLearnerAway`, true from a learner drag until the playing
   row is visible at rest or the pill is tapped; the pill calls an `onReturn` callback.
3. `ui/DualSubApp.kt`: `SubtitleTimeline` passes the away state to `FollowPlayingRow`, which
   keeps updating its previous index but does not scroll while the learner is away.
4. Tests and docs: a Compose test for the fullscreen tap/long press, an instrumented test that
   playback does not return after scrolling away, and this spec plus the player area file.

## Acceptance criteria

- [ ] A tap on the fullscreen box shows no settings or close button and keeps the box's width;
      a long press shows both (`LearningPlayerUiTest`).
- [ ] A tap on a word in the fullscreen box still opens the word card
      (`LearningPlayerUiTest`/`ShortsOverlayUiTest` coverage unchanged).
- [ ] Scrolling the transcript down and waiting past the pill's 2 s, then moving playback to
      the next line, leaves the early rows on screen (`SubtitleUiTest`).
- [ ] Tapping "Now playing" still returns to the playing line and following resumes
      (`SubtitleUiTest.jumpBackPillShowsWhileScrollingAwayAndReturnsToTheSpokenLine`).
- [ ] In-the-middle still centers lines during normal playback
      (`SubtitleUiTest.inTheMiddleKeepsTheSpokenLineCenteredAsEachLineEnds`).
- [x] Owner phone: tap the fullscreen box and scroll the transcript on a live video (the owner
      tested the installed APK on 2026-12-11 and reported it works).

## Implementation result

Implemented as planned, with two small adjustments:

- `LearningSubtitleOverlay` keeps the tap-only interaction in fullscreen and uses
  `combinedClickable` for the long press on the box's padding. `SelectableSubtitleText` handles a
  long press on the whitespace between words in its existing long-press drag detector, so a long
  press on a word still selects it.
- The selection tint moved to a `highlightedLine` helper, which keeps
  `SelectableSubtitleText` under the project's 100-line and cyclomatic limits.

## Validation result

- `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, `formatCheck`,
  `complexityCheck`, `lintDebug` and `:app:assembleDebug` passed locally on Linux.
- `:app:testDebugUnitTest` passed with 1,791 tests after normalizing the working tree's CRLF
  copies of the German held-out TSVs to their committed LF bytes; without that, the local
  Windows-style checkout fails the held-out SHA-256 checks for line endings, not for this change.
- The debug APK was installed on the owner's phone (`23013RK75C`) over adb. The owner tested both
  scenes there and reported that it works.
- The new Compose and instrumented tests were not executed locally: this machine has no emulator
  image, and Android device tests run in CI per the owner preference. Managed-device tests were
  not run.
- Not verified locally: the exact long-press target on a live fullscreen video and the
  word-selection gesture after a long press on a word; both remain covered by existing instrumented
  tests and CI.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest` passes | Local + CI |
| Android lint/build | `./gradlew formatCheck complexityCheck lintDebug assembleDebug assembleDebugAndroidTest` | Local + CI |
| Managed-device/emulator | `pixel2Api36DebugAndroidTest` passes, including the new Compose tests | CI |
| Physical-device/manual | Install the debug APK over adb; tap fullscreen, long-press for the X, scroll the transcript | Owner's phone |
| Live YouTube | Same scenarios on a real video | Owner's phone |

## Risks / edge cases

- A learner who only taps in fullscreen no longer finds the box's settings and X. A long press
  keeps them reachable; the panel's own buttons still work outside fullscreen.
- A long press on a word stays word selection; only a long press on empty space toggles the
  box's buttons.
- While the learner reads away, a seek no longer brings the transcript to the new line; the
  pill (if recently scrolled) or scrolling back does.

## Release intent

`release:patch`: two user-visible fixes with no new setting (project default).
