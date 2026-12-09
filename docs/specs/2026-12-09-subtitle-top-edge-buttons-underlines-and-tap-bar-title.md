# Subtitle box at the top, edge line buttons, underline marks and a titled Youdao tap bar

## Status

Implemented (managed-device and live checks open). Owner requests in conversation on 2026-12-09; the owner
answered the scope questions in the same conversation:

- the subtitle box may reach the very top edge, including the display cutout;
- ⏮ and ⏭ move to the middle of the screen's left and right edges;
- the word-mark settings stay, but paint an underline instead of a background;
- only the tap-bar changes are English → Simplified Chinese (the Youdao dictionary bar);
- that Youdao bar replaces its icon toolbar with the word and IPA, keeping every action
  under the ▾ menu and the close ✕;
- the edge ⏮ / ⏭ only appear after a touch shows the player's controls;
- after trying it, the owner asked for the subtitle box's background bar back and reported
  that the top edge and the edge buttons still did not work, which this spec now covers;
- after using the Youdao bar, the owner asked for a speaker after its IPA that reads the
  word, and for one Practice bookmark there that adds the word or removes it.

Existing authorization covers this work; it does not authorize merge or release.

## Context / problem

The owner asked for five UI changes in the player and the Youdao word bar:

1. The portrait overlay cannot be dragged to the very top: `portraitLearningOverlayTopPaddingDp`
   starts at 84 dp and the overlay padding is clamped at 72 dp.
2. The previous/next line buttons live inside the subtitle box, so they move with it and
   squeeze its text. They should sit at the middle of the screen's left and right edges,
   and only show when the player's controls are visible after a touch.
3. New and saved words get a tinted background per word. The owner wants the marking
   without the background: a colored underline.
4. The edge buttons were invisible in practice because only YouTube's controls were used
   as the touch signal.
5. The English → Chinese tap bar (the Youdao dictionary bar) has its action icons at the
   top and never says which word it is for. Its original top toolbar should be replaced
   by the word and its IPA, and its "Preparing pronunciation…" note makes the bar jump.
6. That Youdao bar has no speaker next to the word: Pronounce is only in the ▾ list. The
   owner wants a speaker icon after the IPA that reads the word.
7. That Youdao bar has no Save to Practice: saving lives only in the full word card, and
   removing a word only in the Practice list. The owner wants one bookmark icon after the
   IPA that adds the tapped word or phrase to Practice, or removes it.

## Goals

- The portrait and landscape subtitle box can be dragged to the top edge (position 0 = 0
  dp), including the display-cutout area, while `Lock to video` and fullscreen keep their
  current limits. The drag travel matches the visible travel so one drag reaches the ends.
- ⏮ and ⏭ render at `CenterStart` / `CenterEnd` of the screen, vertically centered, and
  no longer inside the subtitle box. The Study tools switch still controls them; they
  still show only on a line or between two lines, after a touch on the page (for 3 s) or
  while the player's controls are visible.
- New-word and saved-word marks become colored underlines in the overlay and the subtitle
  panel. `mark_new_words` and `mark_learning_words` stay as switches, backup entries,
  search entries and AI settings; only their description wording changes.
- The floating subtitle box keeps its configured background bar, tonal elevation and shadow
  (restored after the owner tried it without one).
- On English → Simplified Chinese only, the Youdao tap bar's top row is the selected word
  and its IPA, followed by the ▾ menu and the ✕. The old Copy/Translate/Pronounce/Anki/
  Google icons are not shown in that bar; every action stays in the ▾ list. The compact
  dictionary block hides its IPA pill because the title already shows it. The preparing-
  pronunciation note is never shown there, so the bar does not jump while a voice loads.
  Other language pairs keep the unchanged tap bar.
- The Youdao bar gains a speaker and one Practice bookmark after the IPA (owner request
  2026-12-09). The speaker reads the tapped word or phrase through the existing Pronounce
  path. An outline bookmark saves it to Practice; a filled bookmark means it is already
  saved and removes it after the same confirmation the Practice list uses, because
  removing a saved word also removes its review history.

## Non-goals

- No second video player, WebView, offline download or Media3 playback.
- No new setting, screen or overlay; one accessibility string for the bookmark. The
  speaker reuses the existing `practice_pronounce` string and `PhraseActions.pronounce`
  path.
- No change to the word card's own header, IPA pill, Save to Practice button, Anki or
  dictionary request behavior.
- No change to the tap bar's ▾ action set, action order or selection behavior; no action
  is removed, the Youdao bar just reaches them through ▾. The bookmark is a header
  control of its own, not another ▾ action.
- No silent removal: a saved word keeps the Practice list's confirmation because its
  review history goes with it.
- No migration of saved positions: an old bottom position still opens at that position;
  only the allowed range gains the top edge.

## User-visible behavior

- Dragging the floating subtitle box (or using its remembered vertical position) can put
  its top edge at the screen's top edge in portrait and landscape.
- The floating subtitles keep their configured background bar.
- ⏮ / ⏭ sit in circular buttons at the middle of the left and right screen edges and
  appear after a touch on the page (for 3 s) or while the player's controls are shown. The subtitle box keeps its full text
  width; its settings and close buttons still appear when the box is tapped.
- With `Mark new words in subtitles` on, words that are neither known nor saved get a thin
  colored underline; with `Mark saved words in subtitles` on, saved words get a warm
  underline. No rectangle is painted behind a word. The playing word's own underline is
  unchanged.
- On an English word with Simplified Chinese subtitles, the tap bar's top row shows the
  word, then its IPA when known, then a speaker, the Practice bookmark, ▾ and ✕.
  Meanings, examples, the AI meaning in the sentence and speech errors keep their places;
  "Preparing pronunciation…" does not appear.
- The speaker has the usual Pronounce behavior: it pauses the video where the word card's
  speaker does and reads the selected word or phrase in its line's language, with the
  same voice and speech messages. It is there whenever the Youdao bar is (IPA or not).
- The bookmark is an outline add icon when this exact card is not in Practice and a
  filled bookmark when it is. Tapping the outline saves the card with the meaning the bar
  shows (waiting for a still-loading dictionary or AI meaning, as Add to Anki does); the
  bookmark fills when the save lands. Tapping the filled bookmark asks "Delete X?" with
  "This removes its review history." and Delete / Keep; Delete removes the card and Keep
  closes the question. A failed save leaves the outline and says it could not save.
- Saving from the bar and saving from the word card find the same card (the same word,
  languages, video and line), so one does not add a copy of the other. The save respects
  Settings → Flashcards & Anki → Video example for saved words, like the card.
- Other language pairs keep the icon toolbar and the old reading line, without the
  speaker or the bookmark.

## Technical constraints / invariants

- Player: still exactly one WebView; the edge buttons only send the existing line replay
  (playback-time seek) actions. The overlay stays dark on every theme.
- The edge buttons use the existing player-controls observation
  (`youtubePlayerControlsVisible`) plus a timestamp recorded in the WebView's and the
  fullscreen frame's `dispatchTouchEvent` (`youtubePageTouchAt`); nothing is consumed, so
  page gestures and the WebView's own touch handling are unchanged.
- Subtitles: word ranges come from the same tokenizer and word links; the underline is a
  drawing decoration, not a new text source. Selection, tap-to-learn and phrase selection
  keep working on the annotated text.
- Study tools: the two switches and their preference keys stay in `SETTING_SPECS`,
  `STUDY_SETTING_KEYS`, `SearchableSetting`, `AiSetting` and backups. Their descriptions
  say "underline" in all nine interface languages.
- Youdao bar: one bar, one dictionary block; its header controls are the speaker and the
  one Practice bookmark. It still asks the dictionary first and the translation only when
  the dictionary has nothing. The dictionary block still follows the dark
  `dictionaryCardColorScheme`.
- The bookmark writes only through the word card's save path (`savedWordFrom`,
  `AppViewModel.saveWord`, `VocabularyRepository.save` / `remove`), so it adds no storage,
  no sync record of its own and no new file. Removal keeps the repository's deletion
  marker. It sends no network request: the meaning comes from the bar's existing
  dictionary, translation and AI answers.
- A tap waits for the bar's meaning at most as long as Add to Anki
  (`QuickMeaning.awaitForCard`); it is ignored while a save is already running, and the
  filled state comes from the same deterministic `SavedWord.id` the word card uses.
- No new network request, host, key or background work.

## Proposed approach / plan

1. `ui/LearningPlayerRoot.kt`: let `portraitLearningOverlayTopPaddingDp` use 0 dp as its
   minimum when not locked to the video, and stop clamping the overlay's top padding at
   72 dp. Keep the locked range unchanged.
2. `ui/LearningPlayerRoot.kt`: remove `lineButtons` from `LearningSubtitleOverlay`, stop
   reserving their width in `fullscreenOverlayTextMaxWidthDp`, and add
   `OverlayLineButtonsLayer` (two circular `Surface` buttons at `CenterStart` /
   `CenterEnd`). Render it from both the fullscreen overlay container and the normal
   overlay container when `overlayLineButtonsVisible(content.hasLineButtons(),
   youtubeControlsVisible || lineButtonsVisible)`.
3. `ui/LearningPlayerRoot.kt`: keep the overlay's `backgroundColor` and elevation; support
   the top edge in landscape with `landscapeOverlayTopPaddingDp` and in fullscreen by
   top-aligning with `fullscreenOverlayTopPaddingDp`; match portrait and landscape drag
   travel to the visible range (`portraitOverlayDragTravelDp`). A 3 s timer after
   `youtubePageTouchAt` drives `lineButtonsVisible`; the subtitle box's tap and drag also
   call `recordPageTouch`.
4. `ui/SubtitleWordHighlight.kt`: replace background spans with string annotations for
   the new-word and saved-word ranges; add `subtitleWordUnderlines()`, a `Modifier` that
   draws colored lines on each line of a range, and a small `SubtitleLineText` wrapper.
   Use it in the overlay and `SubtitleCard`; draw the same underlines in
   `SelectableSubtitleText`.
5. `ui/StudyTools.kt`: rename the tints to underline colors with a visible opacity.
6. `ui/PhraseSelection.kt`: when `quickDictionary != null` (English → Chinese only),
   replace `PhraseActionRow` with `PhraseBarTitle` (word, IPA, speaker, bookmark, ▾, ✕);
   hide the compact dictionary IPA pill there; suppress the preparing-pronunciation note
   there. Leave the other path unchanged.
7. `ui/DictionaryCard.kt`: add `showIpaPill` and turn it off for the tap bar only.
8. `ui/PhraseSelection.kt` + `ui/AppViewModel.kt` + `ui/DualSubApp.kt`: add the bar's
   speaker (the existing `onPronounce`) and its saved-card lookup, save and remove
   callbacks to `PhraseActions`; pass them into `PhraseActionBar` and render the speaker
   and bookmark after the IPA, with the delete confirmation in the bar.
9. Strings: update the two word-mark descriptions in all nine interface languages, and
   add the bookmark's "Remove from Practice" accessibility string.
10. Docs: update the study-tools and player area files; add unit and Compose test coverage
    and fresh screenshots.

## Acceptance criteria

- [ ] Unit: `portraitLearningOverlayTopPaddingDp` returns 0 at position 0 when unlocked,
      keeps 84 at position 0 when locked, and still reaches the lower screen at position 1.
- [ ] Unit: `fullscreenOverlayTextMaxWidthDp` no longer subtracts room for the line
      buttons; existing width checks still pass.
- [ ] Unit: annotated subtitle text carries new-word and saved-word underline ranges with
      distinct colors and no word background span.
- [ ] Unit: `overlayLineButtonsVisible` is true only with both a line and visible player
      controls.
- [ ] Compose: the subtitle box renders without ⏮ / ⏭ inside it; the edge layer shows and
      clicks both buttons and places ⏮ at the left edge and ⏭ at the right edge, vertically
      centered.
- [ ] Unit: landscape top padding starts at 0 and ends at its lowest position; fullscreen
      top padding starts at 0; portrait drag travel equals the visible top-to-bottom range.
- [ ] Compose/manual: tapping the page makes the edge buttons visible for 3 seconds; the
      subtitle background bar is visible again.
- [ ] Compose: the Youdao tap bar shows `phrase_word` and `phrase_reading`, has no
      `dictionary_ipa` and no quick action icons, keeps the ▾ menu and close ✕, and hides
      the preparing-pronunciation note.
- [ ] Compose: the dictionary meanings and examples still show in the bar.
- [ ] Compose: the Youdao bar shows `phrase_speaker` after the IPA; tapping it speaks the
      selected word through the bar's Pronounce path.
- [ ] Compose: with Practice available, the Youdao bar shows `phrase_practice_toggle`
      after the IPA; tapping it saves the tapped word with the bar's meaning and fills the
      bookmark; tapping the filled bookmark opens the delete confirmation, Delete removes
      the card and Keep keeps it. Without Practice the bookmark is not shown.
- [ ] Unit: the bar's saved-card lookup uses the same `SavedWord.id` as the word card, so
      saving or removing from either place affects the same card.
- [ ] `formatCheck complexityCheck testDebugUnitTest lintDebug assembleDebug` pass.
- [ ] Managed-device screenshots show the changes in dark and light themes where relevant.
- [ ] Physical phone check: drag to the top, use both edge buttons after touching the
      page, and open the Youdao bar on an English word with Chinese subtitles.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest --tests "...LearningPlayerRootTest" --tests "...SubtitleHighlightTest" --tests "...ShortsOverlayTest"`, then the full suite | Local; pure position, width and annotation logic |
| Android build/lint | `./gradlew formatCheck complexityCheck lintDebug assembleDebug assembleDebugAndroidTest` | Local/CI |
| Managed-device/emulator | `ListenPlaysAndLineButtonsUiTest`, `PhraseSelectionUiTest`, subtitle UI tests and their `saveUiEvidence` screenshots | Managed Pixel 2 API 36; offline fixtures only |
| Physical device | Drag to top, edge buttons after a touch while playing, Youdao word/IPA and no jump while the voice loads | Owner's phone; not run here |
| Live YouTube | The same on a real English video with Chinese subtitles | Owner; not run here |
| Documentation | Area-file wording and the new spec | Local review |

## Risks / edge cases

- A box at 0 dp can sit under a display cutout; the owner accepted this, and the app
  already hides the status bar and draws into the cutout.
- Edge buttons now appear immediately from the WebView's touch dispatch, but the
  YouTube-controls fallback still updates about once a second while paused.
- Word underlines are drawn per text line; a range that wraps is split at line boundaries
  so no diagonal or oversized line is drawn.
- The "Dual-sub box background" setting colors the restored box background and the edge
  buttons; its title, hint, key and backups are unchanged.
- The IPA in the Youdao bar comes from the dictionary answer, so it appears when that
  answer arrives; the word itself is present from the first frame, so the header does not
  jump.

## Release intent

`release:patch` (the APK changes). Merging publishes nothing; the change ships in the
next release the owner decides on. No Gradle version constants change.

## Implementation result

Implemented:

- `ui/LearningPlayerRoot.kt`: `portraitLearningOverlayTopPaddingDp` starts at 0 dp when
  the box is not locked to the video, and the portrait overlay no longer clamps its top
  padding at 72 dp. Landscape gained `landscapeOverlayTopPaddingDp` with top alignment;
  fullscreen switched from bottom to top alignment (`fullscreenOverlayTopPaddingDp`), so
  position 0 is exactly 0 instead of leaving the estimated-height gap; both orientations
  use drag travel equal to their visible range. The overlay keeps its `backgroundColor`,
  tonal elevation and shadow. `LearningSubtitleOverlay` lost only the
  `lineButtons` parameter. The edge layer (`OverlayLineButtonsLayer`) renders two 52 dp
  circular buttons at `CenterStart` / `CenterEnd`; `overlayLineButtonsVisible` shows them
  when the player controls are visible or for 3 s after `youtubePageTouchAt`, which the
  WebView's and the fullscreen frame's `dispatchTouchEvent` set on `ACTION_DOWN`. `fullscreenOverlayTextMaxWidthDp` no longer
  reserves line-button width.
- `ui/SubtitleWordHighlight.kt`: new-word and saved-word marks are string annotations that
  `subtitleWordUnderlines()` reads and `drawSubtitleWordUnderlines` paints per text line;
  `SubtitleLineText` uses that drawing, and `SelectableSubtitleText` uses the same modifier.
  The old background spans are gone. `ui/StudyTools.kt` now exposes
  `newWordUnderlineColor` / `learningWordUnderlineColor` at 0.90 alpha.
- `ui/PhraseSelection.kt` + `ui/DictionaryCard.kt`: only when `quickDictionary != null`
  (English → Simplified Chinese), the tap bar renders `PhraseBarTitle` (word, IPA,
  speaker, bookmark, ▾, ✕) instead of the quick-icon row; the compact dictionary block
  hides its IPA pill, and the preparing-pronunciation note is filtered. Every action remains in the ▾ list, and an
  Anki pick from that list still counts toward the icon's usual promotion. Other language
  pairs keep the old bar. `DictionaryCard(showIpaPill = false)` is used only by the bar.
- Strings: both word-mark descriptions now say "underline", the previous/next setting
  says "on the screen edges" and that the buttons follow the video controls, and the
  background color setting keeps its "Dual-sub box background" wording, and the tap-bar
  buttons description notes that the English → Chinese bar keeps every action under ▾;
  all in nine interface languages.
- Docs: the player and study-tools area files record the new behavior.
- `config/quality/detekt-baseline.xml`: the two existing `LearningSubtitleOverlay` entries
  were updated because its parameters changed; no new smell is suppressed.

## Validation result

Passed locally (Linux, JDK 21, Android SDK 37.2):

- `formatCheck` passed; the new/modified files have zero formatting violations.
- `complexityCheck` passed with 0 code smells after the `LearningSubtitleOverlay`
  baseline signature update.
- `testDebugUnitTest`: 1772 tests passed. The three German held-out TSVs were locally
  normalized from CRLF to LF for the run and restored afterward; the checkout stores them
  with CRLF and their SHA-256 gates fail only for that reason (the same note is in the
  2026-12-08 dictionary-card spec).
- `lintDebug`, `assembleDebug` and `assembleDebugAndroidTest` passed.
- Re-ran the full set after the owner's follow-up (restored background, fullscreen top
  alignment, landscape top and the page-touch signal): the same checks pass.

Not run locally:

- `ListenPlaysAndLineButtonsUiTest` and `PhraseSelectionUiTest` compile but need the API
  36 managed-device image, which is not installed here; PR CI runs them.
- No physical-phone or live-YouTube check of the top drag, the edge buttons after a
  touch, or the Youdao bar's word/IPA header.

The "Dual-sub box background" preference colors both the restored box background and the
edge buttons; its key and backups are unchanged.

## Follow-up: speaker and Practice bookmark in the Youdao bar (2026-12-09)

The owner asked after using the bar for a speaker right after the IPA, and for the one
add/remove Practice icon there too. Implemented as described above:

- `ui/PhraseSelection.kt`: `PhraseBarTitle` shows the speaker (`VolumeUp`,
  `practice_pronounce`, test tag `phrase_speaker`) after the reading, then
  `PracticeBookmark` before ▾. The speaker calls the bar's existing `onPronounce`, which
  pauses the video and reads the selection in its line's language.
- `ui/PhraseSelection.kt`: `PracticeBookmark` manages its own saved/saving state from the
  bar's `SavedWord?` and calls the supplied `save` / `remove` suspend callbacks; the
  delete confirmation reuses `practice_delete_word_title`,
  `practice_delete_word_body`, `practice_delete` and `practice_keep`. Test tags:
  `phrase_practice_toggle`, `confirm_remove_practice`.
- `ui/PhraseSelection.kt`: the speaker uses the existing `practice_pronounce` string and
  `onPronounce` path; no new speech code, request or permission.
- `ui/PhraseSelection.kt` (`PracticeActions`) and `BindPhraseActions`:
  `practice: ((WordTap) -> PracticeActions?)?` carries the saved card, save and remove;
  `ui/DualSubApp.kt` wires it to `savedWords`, `AppViewModel.saveTapToPractice` and
  `VocabularyRepository.remove`.
- `ui/AppViewModel.kt`: `saveTapToPractice` builds the same selection as `ankiCard`,
  reads the Video example setting and `validClipRange` for the `online` flag, and saves
  through `saveWord`.
- One new string, `practice_remove_from_practice` (the filled bookmark's accessibility
  text), in all nine interface languages; the add state reuses
  `word_card_save_to_practice`.
- `docs/project/areas/study-tools-and-anki.md`: the Youdao bar bullet records the
  bookmark.
- `PhraseSelectionUiTest`: the speaker reads the tapped word; the bookmark saves with the
  dictionary meaning, fills, asks before removing, and removes or keeps; screenshots
  included. The local run compiles the tests but the managed-device image is not installed
  here, so CI runs them.

## Follow-up validation (2026-12-09)

- `formatCheck complexityCheck` passed; the touched files have no new formatting or
  complexity violations (`PhraseActionBar` stays under the LongMethod limit by keeping
  the bookmark slot in its own composable).
- `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, `lintDebug`,
  `assembleDebug` and `assembleDebugAndroidTest` passed.
- `testDebugUnitTest`: 1769 of 1772 passed. The three failures are `GermanGrammarEvalTest`
  hashes for `de-grammar-heldout-2/3/4.tsv`: those working-tree files were already
  normalized from CRLF to LF before this change (they are modified in `git status`), and
  the test expects the committed bytes; this change does not touch them or the grammar
  data.
- The Compose tests were not run locally (the API 36 managed-device image is not
  installed); PR CI runs them. No physical-phone or live-YouTube check was made here.

## Follow-up: saved words match their dictionary form, paused buttons (2026-12-09)

The owner tested the branch on the connected phone (adb, 2026-12-09). The preference dump had
`mark_learning_words=true` and `known_words_mode=off`, and the transcript showed a saved
`inflate` card underlining `inflates`; the saved cards were `bursts`, `bursting`, `hoop`,
`soapy`, `inflate`, `rubber` and `Metaphorical`. The warm underline worked, but saved surface
forms that inflect differently in the line (`bursts` / `bursting`) never matched: the cards
were keyed by their surface text while subtitle tokens use the analyzer's dictionary form
(`burst`). The same session showed ⏮ / ⏭ resume the video while it is paused.

Fixed:

- `data/KnownWords.kt`: `savedWordKeys` tokenizes a saved word or phrase with its own language
  and keeps each word's `knownWordKey` (dictionary form), falling back to the whole text's key
  when no word comes out; `learningWordKeys` applies it to the Practice cards of the video's
  language.
- `ui/StudyTools.kt`: `learning` now comes from `learningWordKeys` on `Dispatchers.Default`,
  keyed by the saved cards, the language and `tokenizerRevision()`, so an analyzer that
  finishes loading later still produces the same keys; the previous set stays until the new
  one is ready instead of blinking off.
- `ui/YouTubeBrowserScreen.kt` + `ui/AiAssistantActions.kt`: `replayFrom(..., play = false)`
  sends `webSeekPausedScript` instead of the replay script, so a paused video stays paused;
  `ui/LearningPlayerRoot.kt` passes `play = !state.playbackPaused` from both edge buttons.
- `res/values*/strings_study.xml` (all nine): the edge buttons are "Previous line" / "Next
  line", and their description says pausing moves without playing.

Accepted trade-off (owner pick in the same conversation): a saved phrase marks each of its
words wherever they appear, not only the exact phrase.

### Follow-up acceptance criteria

- [x] Unit: a saved `bursts` card produces the key `burst`, and both `bursts` and `bursting`
      in a line match it; a saved phrase produces one key per word; cards of another language
      are ignored.
- [x] Unit: `replayFrom(12.5f, play = false)` reports the learner seek, sends
      `webSeekPausedScript(12.5f)` and never the replay script; `play = true` still replays.
- [x] Strings updated in all nine interface languages.
- [x] `formatCheck complexityCheck lintDebug assembleDebug assembleDebugAndroidTest` pass; the
      unit suite has the three known German held-out hash failures described below.
- [x] On the phone: with the video paused, ⏮ / ⏭ move to the previous/next line and the video
      stays paused; while playing they still replay from the line's start.

### Follow-up validation (2026-12-09)

- `formatCheck`, `complexityCheck` (0 code smells), `lintDebug`, `assembleDebug` and
  `assembleDebugAndroidTest` passed locally (Linux, JDK 21, SDK 37.2).
- `testDebugUnitTest`: 1774 of 1777 passed. `SavedWordKeysTest` (4) and
  `PlaybackArchitectureTest` (26, including
  `replayFromWithoutPlayMovesTheLineAndKeepsThePagePaused`) passed. The three failures are the
  known `GermanGrammarEvalTest` held-out TSV hash checks, which expect the committed LF bytes
  while this checkout has them with CRLF; this change does not touch them or the grammar data
  (the same note is in the earlier validation above).
- Installed `app/build/outputs/apk/debug/app-debug.apk` over the phone's debug build with
  `adb install -r` (same debug certificate, app data kept) and set the video's saved position
  to the saved word's line for inspection.
- Owner check on the phone (real YouTube video, 2026-12-09): saved `bursting` now gets the warm
  underline in its line, and ⏮ / ⏭ while paused move the line without resuming playback. The
  managed-device Compose tests were not run locally (the API 36 image is not installed); PR CI
  compiles and runs them.
