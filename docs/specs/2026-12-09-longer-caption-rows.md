# Longer caption rows without one-word lines

## Status

Implemented — owner request 2026-12-09, with a screenshot of the transcript panel and
Language Reactor's transcript as the reference. Code and offline checks are done; the owner's
phone and Live YouTube checks remain.

## Context / problem

The transcript panel and the subtitle box often show very short rows that pass in under a
second: `on`, `eggs.`, `But,` (owner screenshot, Luke's English Podcast #988 around 09:03).
The words are hard to catch, and each tiny row is translated and laid out on its own.

Two causes are visible in the current code:

- `SubtitleMerger.merge` decides gaps and the 6 s line limit with each cue's **display** end.
  YouTube auto-caption cues stay on screen after the next cue starts, so a cue with a long
  display tail is flushed as a one-word line even though the speech continues immediately.
  With the owner's screenshot this is what leaves `on` alone between two longer rows.
- Short-phrase rows are cut at 48 characters, and a long clause is cut at commas before it is
  wrapped. A 45-character row followed by `eggs.`, or `But,` followed by its clause, becomes a
  one-word row instead of a readable two-line row.

Language Reactor's transcript in the same place keeps rows of roughly one spoken phrase
(about 35–40 Latin characters) and never splits a phrase down to a single word.

## Goals

- Keep one caption line on screen long enough to read: rows hold a spoken phrase, usually
  one line and up to two lines on a phone.
- Never split a phrase into a one-word row when the words belong together.
- Keep the ordinary pause and sentence rules: a real silence still starts a new row, and a
  sentence end still ends a translation unit.
- Apply to both the transcript panel and the subtitle box, which share the display store.

## Non-goals

- No new setting; this changes the default Short paired phrases presentation.
- No change to the caption provider, translation engine, word highlighting, or the
  Whole sentence format.
- No hard two-line clamp: long CJK or translation text is not truncated.

## User-visible behavior

Before: after a long display tail, a cue such as `on` is its own row for a fraction of a
second; `eggs.` and `But,` can be isolated by the 48-character cut.

After: those words join the phrase they belong to. Latin rows can reach 64 characters
(about two lines at the default font size); Japanese and Chinese keep their 24-character
rows. When a phrase must be cut, the cut stays at a word boundary and the last row keeps
at least a short phrase rather than one word. Rows still start and end at the same spoken
times, and a new sentence still starts a new row.

## Technical constraints / invariants

- `data/SubtitleMerger.kt` remains the only caption grouping/splitting code; display rows are
  exact slices of the sentence (`withSentenceSlices` in `ui/CaptionFormat.kt`).
- Word timings and karaoke highlighting must stay attached to the moved words; `words` are
  reassigned from the same source rows.
- The store stays bounded; this only changes how many rows a merged segment becomes.
- Caption provider extraction, translation requests and page scripts are untouched.
- Area context: [captions](../project/areas/captions.md), [player](../project/areas/player.md).

## Proposed approach / plan

1. `SubtitleMerger.merge`: track the current row's **speech** end (the existing
   `cueSpeechEnds` value) and use it for the line-duration and gap decisions. Keep the display
   end for `endMs` and word estimates.
2. Short-phrase splitting:
   - Raise `SPLIT_SENTENCE_MAX_CHARACTERS` to 64; keep the 24-character Japanese/Chinese
     limit from 2026-10-06 (the half rule must not widen those rows).
   - For spaced languages, wrap the whole sentence at word boundaries instead of cutting at
     every comma first; prefer a clause boundary only when the prefix is already long enough
     to stand on its own.
   - When the final wrapped row is tiny, move words back from the previous row until it reads
     as a phrase.
   - Keep the CJK clause and kana-to-kanji rules.
3. Tests: a one-word cue with a long display tail merges with the next cue; the screenshot's
   `eggs.`/`But,` cases do not become one-word rows; random overlapping auto-captions still
   preserve every word.
4. Docs: this spec and the captions area file.

## Acceptance criteria

- [x] Unit: overlapping cues whose display tail reaches 6 s keep a two-word cue attached to
      the following speech (`…on special because…`, not `on` alone).
- [x] Unit: the screenshot sentence produces rows of two or more words; `eggs.` and `But,`
      are not alone, and every row is at most 64 characters.
- [x] Unit: existing sentence-end, pause, karaoke, CJK and text-preservation tests pass
      (the three German held-out TSV hash checks noted in the transcript-panel spec still fail in this CRLF checkout).
- [x] Android lint/build pass. The full CI-parity command was run as its separate tasks; only
      the pre-existing German unit failures above are red.
- [ ] Visual check of the transcript panel and subtitle box at the default font on a phone
      (or Compose evidence) shows one-to-two-line rows.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest --tests "...SubtitleMergerTest" --tests "...CaptionFormatTest" --tests "...CaptionTextPreservationTest" --tests "...TranslationCoordinatorTest"` all pass | Local |
| Android lint/build | `./gradlew formatCheck complexityCheck testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest` | Local/CI |
| Managed-device/emulator | Existing subtitle panel UI tests compile and run | Managed Pixel 2 API 36; optional |
| Physical device | Play the owner's video around 09:03 and check row length | Owner's phone; not available here |
| Live YouTube | Not run here; caption data is the same store the fixtures cover | Owner |
| Documentation | This spec and `docs/project/areas/captions.md` | Local review |

## Risks / edge cases

- Using speech end for the 6 s limit can merge more speech into one store segment. The
  96-character store cap still bounds it, and the display split keeps rows at 64.
- The clause-preference wrapper can still cut mid-clause when no comma fits; rows are shorter
  than the old clause design only when the clause itself is long.
- A genuinely one-word utterance (`Yes.`) stays alone; it has no following words to join.

## Release intent

`release:patch` — `app/src/main/**` changes, so the APK can change. Merging publishes
nothing; the change ships in the next release the owner decides on. No Gradle version
constants change.

## Implementation result

- `data/SubtitleMerger.kt`: `merge` now measures the gap and the 6 s line limit with the
  current row's speech end (`cueSpeechEnds`) while keeping the display end for `endMs` and
  word estimates. `SPLIT_SENTENCE_MAX_CHARACTERS` is 64; `cjkMaxCharacters` keeps Japanese and
  Chinese at 24 (or 12 at the smallest test width). For spaced languages the splitter wraps
  the whole sentence at word edges instead of cutting at every comma; it may cut after a
  clause mark when the prefix is at least a third of the row, and `balanceTrailingChunk`
  moves words back from the previous row when the last row is tiny. CJK clause and kana-to-kanji cutting are unchanged, and
  their row width stays 24.
- Tests: new cases for the long display tail, the `eggs.`/`But,` rows, a narrow row and the
  owner's screenshot cues. Three translation tests use a longer French Revolution sentence
  (the old 61-character sentence now fits one row).
- `docs/project/areas/captions.md` records the new row rule.

## Validation result

| Check | Result |
| --- | --- |
| `./gradlew testDebugUnitTest` | 1788 tests, 3 failures: `GermanGrammarEvalTest` held-out TSV hashes. These files are CRLF in this checkout and were untouched; the same failures are recorded in the 2026-12-09 transcript-panel spec. Every caption, splitting, slicing and translation test passes. |
| `./gradlew formatCheck complexityCheck` | Pass (formatting ratchet, 0 new complexity smells). |
| `./gradlew lintDebug` | Pass. |
| `./gradlew assembleDebug assembleDebugAndroidTest` | Pass; debug APK at `app/build/outputs/apk/debug/app-debug.apk`. |
| Managed-device/emulator tests | Not run here (no managed-device setup in this environment). |
| Physical phone / Live YouTube | Not run here; the owner's video around 09:03 still needs a visual check. |
