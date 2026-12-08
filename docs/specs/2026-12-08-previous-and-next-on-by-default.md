# Previous and Next line buttons on by default

## Status

Implemented. Owner request in conversation, 2026-12-08: add Trancy-like
previous/next sentence shortcuts. The buttons already exist (lion737, #81, 2026-12-04) but
were off by default under the 2026-12-04 "settings over extra on-screen buttons" rule; the
owner's 2026-12-08 request supersedes that choice for this control. Existing authorization
covers the work; it does not authorize merge or release.

## Context / problem

DualSub Replay already shows ⏮ and ⏭ on the subtitle box
(`LearningSubtitleOverlay`, `OverlayLineButtons`): ⏮ plays the line that starts before the
shown one, ⏭ the next line. They sit behind Study tools → **Previous and Next buttons on
the subtitle box** and are off by default, so a new learner does not see the quick line
navigation Trancy shows. The owner asked for the shortcuts to be there without hunting for
a setting. No second control bar or duplicate buttons are needed.

## Goals

- A fresh install with no saved value shows ⏮ and ⏭ on the subtitle box.
- The existing switch still turns them off, and the choice is saved, restored and backed up
  as before (`overlay_line_buttons`, `SETTING_SPECS`, `SearchableSetting` unchanged).
- The buttons keep their current behavior: ⏮ plays the line before the shown one by start
  time, ⏭ the next line, only while a line or the waiting box is shown; they stay 44 dp with
  30 dp icons.
- No new setting, string, screen or overlay.

## Non-goals

- No Trancy-style floating control bar over the video.
- No previous/next buttons inside the word card.
- No change to Previous line's resume behavior, replay, play modes or the loop button.

## User-visible behavior

- Opening a video with captions shows ⏮ before the line and ⏭ after it, without changing
  any setting. Tapping either plays the previous/next line.
- Study tools → Previous and Next buttons on the subtitle box is on at first; turning it
  off hides them and stays off after a restart, backup restore or settings transfer.
- Existing users who saved the switch off keep it off. There is no migration that flips a
  saved value.

## Technical constraints / invariants

- The default lives in `StudySettings.overlayLineButtons` and
  `readStudySettings`'s `overlay_line_buttons` fallback; both must agree.
- The preference remains in `SETTING_SPECS` as a shared switch and in `SearchableSetting`;
  the setting is not new, so no new strings or search entry.
- Existing owner rules: the box stays dark on every theme; the buttons only send the same
  seek/play scripts to the one page video; no per-line button is added elsewhere.
- Supersedes only the default in the [2026-12-06 previous-line spec](2026-12-06-previous-line-resume-after-word-bar-saved-list-place.md);
  that spec's behavior and evidence otherwise stand.

## Proposed approach / plan

1. Change `StudySettings.overlayLineButtons` and the `readStudySettings` default to `true`;
   update the preference comment to record the 2026-12-08 owner decision.
2. Update `ListenPlaysAndLineButtonsUiTest` so its switch tap starts from the new default
   and asserts the saved off value.
3. Add this spec and mention the default in the study-tools area file if its current text
   implies otherwise; no string or settings-search changes.

## Acceptance criteria

- [ ] With no saved `overlay_line_buttons`, the subtitle box shows ⏮ and ⏭.
- [ ] Tapping the Study tools switch off hides them and saves `false`; a restart keeps them
      hidden; turning it on shows them again.
- [x] An existing saved `false` is not changed by the upgrade.
- [ ] ⏮ plays the line before the shown one and ⏭ the next, with the existing button tests.
- [x] No new string, setting, route or overlay; `SearchableSetting` and `SETTING_SPECS`
      remain correct.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | Existing `StudyPlaybackTest` line-button test passes; no new pure logic | Local |
| Android lint/build | `./gradlew formatCheck complexityCheck testDebugUnitTest lintDebug assembleDebug` | Local/CI |
| Managed-device/emulator | `ListenPlaysAndLineButtonsUiTest`: the switch row starts on, a tap saves off; the box shows and uses ⏮/⏭ | Managed Pixel 2 API 36 |
| Physical-device/manual | Fresh install: the buttons appear without settings; turn off, restart, still off | Physical phone; not run here |
| Documentation/process | Spec link and area-file wording | Local review |

## Risks / edge cases

- Extra buttons over the video use screen space; the owner accepted this on 2026-12-08 for
  these two line controls. The switch remains the escape hatch.
- The buttons only show while a line or the waiting box is shown (`hasLineButtons`); this
  change does not make them appear on an empty player.
- No migration: a user's saved off choice wins over the new default.

## Release intent

`release:patch` (the APK changes). Merging publishes nothing; the change ships in the next
release the owner decides on. No Gradle version constants change.

## Implementation result

`StudySettings.overlayLineButtons` and the `readStudySettings` fallback now default to
`true`; the saved preference, `SETTING_SPECS` entry and `SettingsSearch` entry are
unchanged. The `ListenPlaysAndLineButtonsUiTest` switch tap now starts from the new default
and asserts that turning it off saves `false`. The study-tools area file records the default;
no string, route or overlay was added.

## Validation result

Passed locally: `formatCheck`, `complexityCheck` (0 code smells), `testDebugUnitTest` (1768
tests, after the local CRLF normalization described in the dictionary-card spec), `lintDebug`,
`assembleDebug` and `assembleDebugAndroidTest`.

Not run locally: `ListenPlaysAndLineButtonsUiTest` needs the API 36 managed-device image,
which is not installed here; PR CI runs it. No physical-phone check of the fresh-install
default was made.
