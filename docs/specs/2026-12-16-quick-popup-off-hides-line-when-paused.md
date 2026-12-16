# Quick popup: a line turned off stays hidden when paused

## Status

Implemented. Owner report in conversation, 2026-12-16: pausing a video showed the Chinese
translation line even though translation was turned off in the gear popup.

## Context / problem

The gear popup's **Show while playing** Translation chip was unticked in the owner's saved
preferences (`translated_caption_visibility=PAUSED`). Unticking the chip set *Only when paused*
(owner choice 2026-11-23, [spec](2026-11-23-github-comments-batch.md)), so pausing the video
revealed the translation line. The owner expected off to mean the line does not show, including
when paused. Listening practice (owner pick 2026-11-27, [spec](2026-11-27-listening-practice.md))
still comes from the settings page's visibility choices.

The full settings page keeps its three choices: *Always*, *Only when paused*, and *Never*.
*Only when paused* still reveals a line when the video pauses, as Listen first and Dictation use it.

## Goals

- Unticking a line's chip in the gear popup hides that line completely (*Never*), also while the
  video is paused.
- Ticking a chip shows the line again (*Always*).
- The settings page's *Only when paused* behavior and the rest of the visibility rules are
  unchanged.

## Non-goals

- No change to the full settings page's *Always* / *Only when paused* / *Never* choices.
- No change to Listen first, Dictation, live subtitles, or the overlay's visibility rules.
- No stored-preference migration: an existing *Only when paused* choice from the settings page
  stays *Only when paused*.
- No new setting or string.

## User-visible behavior

- Gear popup → *Show while playing*: ticked means *Always*; unticked means *Never*. Pausing no
  longer shows a line whose chip was unticked.
- From a stored *Only when paused* or *Never*, the chip shows unticked and a tap sets *Always*;
  tapping again sets *Never*.
- Both chips unticked now set both lines to *Never* (the panel can disappear). Listening practice
  remains available from the settings page by choosing *Only when paused* for one line, with at
  least one line not *Never*.
- *Only when paused* selected on the settings page still shows the line when the video pauses.

## Technical constraints / invariants

- Visibility stays in `ui/CaptionVisibility.kt` (`CaptionVisibility`, `shownWhilePlaying`,
  `toggledShowWhilePlaying`, `studyCaptionVisibility`); no new state or migration.
- The popup writes through `AppViewModel.setCaptionVisibility` like the settings page and AI
  assistant.

## Proposed approach / plan

1. Change `CaptionVisibility.toggledShowWhilePlaying()` to switch *Always* and *Never* instead of
   *Always* and *Only when paused*.
2. Update unit and Compose tests for the new popup toggle and paused behavior.
3. Update the current area docs and the assistant guide.

## Acceptance criteria

- [x] `CaptionVisibility.ALWAYS.toggledShowWhilePlaying()` is `NEVER`, and `PAUSED` / `NEVER` toggle
      back to `ALWAYS` (`CaptionVisibilityTest`).
- [x] With translation set to `NEVER`, the overlay shows no translation line while playing or
      paused, and `showTranslation()` is false while paused (`CaptionVisibilityTest`).
- [x] Quick popup chips switch *Always* and *Never*; both off yields `listeningPractice == false`
      (`SubtitleUiTest`).
- [x] *Only when paused* from the settings page still shows its line when paused
      (`CaptionVisibilityTest`, existing `SubtitleUiTest` pause tests).
- [x] Formatting, complexity, targeted unit tests, and Android build/lint pass.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest --tests "com.kienhoang.dualsubreplay.ui.CaptionVisibilityTest"` passes | Local JVM |
| Android lint/build | `./gradlew formatCheck complexityCheck lintDebug assembleDebug` passes | Local |
| Managed-device/emulator | `SubtitleUiTest.quickSettingsShowWhilePlayingTogglesCaptionVisibility` and existing pause tests pass | Not run locally; covered by PR CI |
| Physical-device/manual | Install debug APK, untick Translation in the gear popup, pause the video: no translation line | Owner phone / available adb device |
| Live YouTube | Not applicable: no page script, caption, or network change | n/a |
| Performance (baseline/target) | Not applicable: pure visibility predicate change | n/a |
| Documentation/process | Area doc and assistant guide updated; spec links the prior 2026-11-23 popup choice | Local |

## Risks / edge cases

- Existing stored `PAUSED` values stay *Only when paused*; they can be cleared from the settings
  page or by toggling the popup chip on and off.
- Both popup chips off now set both lines to *Never*, so the panel can disappear; Listening
  practice remains available from the settings page's combination.

## Release intent

`release:patch`: the shipped APK's subtitle visibility changes.

## Implementation result

`CaptionVisibility.toggledShowWhilePlaying()` now switches `ALWAYS` and `NEVER`; tests, the
study-tools area doc, and the assistant guide were updated. No stored-preference migration was
added.

## Validation result

- Unit tests: `bash ./gradlew_lf testDebugUnitTest --tests "com.kienhoang.dualsubreplay.ui.CaptionVisibilityTest"` passed. (`gradlew` in this Linux checkout has CRLF line endings, so a temporary LF copy was used.)
- Android lint/build: `formatCheck`, `complexityCheck`, `compileDebugAndroidTestKotlin`, `assembleDebug`, and `lintDebug` passed.
- Managed-device/emulator: not run locally (Compose tests compiled); `SubtitleUiTest.quickSettingsShowWhilePlayingTogglesCaptionVisibility` and the existing pause tests await PR CI.
- Physical-device/manual: not yet run. The connected test phone's saved setting was `translated_caption_visibility=PAUSED` before this change; that stored choice stays *Only when paused* by design, so a popup chip must be toggled on and off or the settings page set to *Never* to test the new off state.
- Live YouTube, performance: not applicable.
