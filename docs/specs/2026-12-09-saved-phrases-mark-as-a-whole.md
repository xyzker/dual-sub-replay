# Saved phrases mark as a whole in subtitles

## Status

Implemented. Owner request in conversation on 2026-12-09: "短语应该作为一个整体匹配" (a phrase should be
matched as a whole). It follows the owner's report that `and` and `the` were underlined as saved words
even though they were not in Practice. Checking the owner's phone (debug build) found the cause: the
saved phrases `hit and miss` and `on the fence` contributed every one of their words to the learning
key set, so `and` and `the` were marked on every line, not only inside those phrases.

## Context / problem

`learningWordKeys` flattened every saved card into a set of dictionary-form keys. That is right for a
single saved word (`bursts` marks `bursting`) but wrong for a phrase: each word of `on the fence`
counted as a saved word everywhere, so unrelated `on`, `the` and `fence` tokens got the saved-word
underline. The owner read those marks as function words being in Practice.

## Goals

- A saved phrase gets one underline where its words occur together, in order, including its articles
  and conjunctions.
- Its individual words do not get the saved-word underline elsewhere.
- A single saved word keeps matching all its inflected forms in any line.
- Phrase matching uses the same dictionary forms as the line, so an inflected phrase word still
  matches (`take care` marks `takes care`).
- Keep comprehension and Automatic known words unchanged: the flattened key set still counts a
  phrase's words as learning.

## Non-goals

- No separate underline per phrase word or a new underline color.
- No change to how words are saved, decks, Practice review, Anki or the word card.
- No grammar-word blacklist: `and` and `the` are underlined when they are part of a saved phrase.
- No change to new-word marks, Known % or the Key words tab.
- No browser-extension change: the extension has no saved-word underline in the page.

## User-visible behavior

- With **Mark saved words in subtitles** on and `hit and miss` in Practice, "it's very hit and miss"
  shows one underline under `hit and miss`; another line's `and` has none.
- With `on the fence` saved, only the whole phrase is underlined; the `on` and `the` in other lines
  are not.
- A saved word still marks its inflections (`bursts` → `bursting`).
- If every word of the saved phrase is known, or one of its words is ignored, the phrase is not
  underlined (no half phrase).

## Technical constraints / invariants

- `data/KnownWords.kt`: `learningWordPatterns` returns one ordered list of dictionary-form keys per
  Practice card of the video language; `learningWordKeys` remains the flattened set used by
  `videoComprehension` and `countEncounters`.
- `savedLearningRanges` scans the line's analyzed tokens, finds each pattern at every position
  (longest first), and returns merged character ranges. It runs once per line and pattern set inside
  `rememberAnnotatedSubtitleText`'s `remember`, over that line's analyzed tokens; saved words and
  their patterns are built off the main thread.
- `StudyTools` carries both `learning` (keys, counts) and `learningPatterns` (marks); both are
  rebuilt together off the main thread.
- `ui/SubtitleWordHighlight.kt` draws the learning ranges through the existing
  `LEARNING_WORD_UNDERLINE_TAG`; no new composable, setting or string.
- Function-word POS parts are now shared as `FUNCTION_WORD_PARTS` with the Key words extractor; the
  phrase marks themselves are not filtered by part of speech.

## Proposed approach / plan

1. Add `learningWordPatterns` and `savedLearningRanges` (plus a range merger) to
   `data/KnownWords.kt`; keep `learningWordKeys` as the flattened view.
2. Carry `learningPatterns` in `StudyTools`/`rememberStudyTools` with the existing key set.
3. Replace the per-token `isLearning` range in `ui/SubtitleWordHighlight.kt` with
   `savedLearningRanges(tokens, patterns, known, ignored)`.
4. Add unit tests with the owner's exact phrases and lines, an inflected phrase, and known/ignored
   phrase handling.
5. Update the study-tools invariant paragraph and this spec.

## Acceptance criteria

- [x] `learningWordPatterns` keeps phrase word order (`hit and miss` → `hit, and, miss`; `on the fence`
      → `on, the, fence`), while `learningWordKeys` still flattens them for comprehension.
- [x] `savedLearningRanges` returns one range for `hit and miss` in "So, it's very hit and miss." and
      one for `on the fence` in "And the answer is on the fence.", with no range on an unrelated line.
- [x] A saved phrase matches inflected words by dictionary form (`take care` marks `takes care`).
- [x] A single saved word still marks every inflection, and a phrase is skipped when all its words
      are known or any word is ignored.
- [x] `formatCheck`, `complexityCheck` and the targeted unit tests pass; no new user-visible strings.
- [ ] Owner's phone with the preview APK: the `hit and miss` and `on the fence` phrases mark only
      themselves; `and`/`the` elsewhere have no saved-word underline.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `testDebugUnitTest --tests com.kienhoang.dualsubreplay.data.SavedWordKeysTest --tests com.kienhoang.dualsubreplay.data.VideoKeyWordsTest`: phrase ranges, inflections, known/ignored, key-word regression | Local JVM |
| Android lint/build | `formatCheck complexityCheck lintDebug assembleDebug assembleDebugAndroidTest` | Local / PR CI |
| Managed-device/emulator | Existing subtitle and Study tools UI tests; no new UI flow | PR CI |
| Physical-device/manual | Open the video with `hit and miss` / `on the fence` saved, with Mark saved words on; only whole phrases underline | Owner's phone |
| Live YouTube | Same physical-device scenario on `euGma2JV5Vw` (the owner's saved phrases' video) | Owner's phone |

## Risks / edge cases

- Overlapping saved phrases merge into one underline; the color is the same.
- Punctuation between a phrase's words does not break the match; the underline covers the span.
- A word of a phrase that is known does not shorten the phrase; only all words known or any ignored
  skips it.
- A phrase written with a different word order does not match, as requested.
- Languages without a part-of-speech tagger still match by offset words; no phrase is filtered.

## Release intent

`release:patch` (the APK changes; owner rule: patch releases only). Nothing is released until the
owner asks.

## Implementation result

As planned. `learningWordKeys` now delegates to `learningWordPatterns`; `StudyTools` holds both the
flat set and the ordered patterns; `SubtitleWordHighlight` asks `savedLearningRanges` for the line's
phrase ranges. The shared `FUNCTION_WORD_PARTS` set moved out of `VideoKeyWords` so the Key words
extractor and the tokenizer agree on function-word parts; phrase marking itself is not filtered by
part of speech.

## Validation result

Local JVM 2026-12-09: `SavedWordKeysTest` 7/7 passed (including the owner's `hit and miss` and
`on the fence` lines), `VideoKeyWordsTest` passed, and `formatCheck`, `complexityCheck`, `lintDebug`
and `assembleDebug` passed. The full `testDebugUnitTest` run passed 1788 of 1791 tests; the three
failures are `GermanGrammarEvalTest`'s held-out-file hashes, which fail on this Linux checkout because
the TSV files are checked out with CRLF while the expected hashes are for LF (not related to this
change). Not run locally: `assembleDebugAndroidTest` and device tests. The debug APK was installed
over the owner's debug build with data kept, but the phone's screen was locked, so the visual check
is still open on the owner's phone.
