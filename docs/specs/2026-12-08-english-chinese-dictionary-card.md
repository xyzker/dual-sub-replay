# English → Chinese dictionary card

## Status

Implemented. On 2026-12-08 the owner picked the Android app, the youtube-language-reactor
card layout plus Youdao data, English → Chinese (Simplified) only, and an always-dark card.
Existing authorization covers this work; it does not authorize merge or release.

## Context / problem

The word card shows one translated meaning, grammar and character details. For English
words explained in Chinese, youtube-language-reactor shows a richer card: the word, a
US IPA pill with pronunciation, meanings grouped by part of speech, and bilingual
example sentences with recorded audio. The owner wants that card in DualSub Replay for
English → Chinese.

Checked in `/mnt/d/project/youtube-language-reactor`: its card data comes from Youdao's
`dict.youdao.com/jsonapi` (meanings, IPA, examples) and its pronunciation from recorded
dictionary audio (`api.dictionaryapi.dev`, then Youdao `dictvoice`), with
`speechSynthesis` as the fallback. Its subtitle translation is Google
`translate_a/single`, the same Google family the app already uses. The reference project
has **no LICENSE file**, so this change reimplements the behavior and look; it does not
copy its JavaScript or CSS.

## Goals

- For an English word or phrase whose meaning language is Simplified Chinese, the word
  card gets a youtube-language-reactor-style dictionary block: a large word title, a US
  IPA pill with a speaker, Chinese meanings grouped by part of speech, and up to two
  bilingual example sentences with the target word highlighted and a speaker.
- The English → Chinese card is navy/blue and dark on every app theme, like the video
  overlay. Other language pairs keep the app's theme and current card.
- Meanings, IPA and examples come from Youdao's dictionary endpoint. A word's recorded
  voice comes from Youdao `dictvoice` (US), then dictionaryapi.dev's US audio, then the
  app's existing Google voice, then the phone's voice. The `Use the phone's voice`
  setting still means no online dictionary audio.
- Keep every existing card feature below the new block: meaning in this sentence (AI),
  grammar, character details, deck, word by word, and the 2026-11-17 action bar (Save to
  Practice, Ask AI, Anki, More). The rich block is additive, not a replacement.
- A Youdao failure or slow answer falls back to the current translated meaning card in
  the dark card; it never blocks the card or loses Save/Anki.
- Cache lookups for the app run and reuse the existing pronunciation cache.

## Non-goals

- No change to subtitle translation: Google stays the default, ML Kit the switch, and
  YouTube's translated track plus on-device translation the fallback. youtube-language-
  reactor's MyMemory subtitle fallback is not adopted: the app's existing fallback works
  offline and is stronger, and MyMemory adds a third-party host with a 5,000-character
  daily limit.
- No English card for Chinese (Traditional) or other language pairs; Youdao writes
  Simplified Chinese.
- No UK accent or accent setting in this change. Youdao's UK voice is one parameter
  (`type=1`) away, but the bundled IPA is American and the reference screenshot shows
  US. A UK accent needs UK IPA data and its own decision.
- No new setting, study tool, Anki note type, disc cache or project server.
- No duplicate save control: the screenshot's star is left out because Save to Practice
  in the action bar is the one save control (owner design 2026-11-17). The screenshot's
  desktop hints (click to pin, `R` to save) do not apply on Android.

## User-visible behavior

- **The tap bar itself** (owner request 2026-12-08, after the first preview) shows the dictionary
  block as soon as a word is tapped, in the same dark navy look: the IPA pill and speaker, the
  POS-grouped meanings and up to two examples, capped at 320 dp and scrolling only after that, so a
  typical word needs no scrolling. The icons stay above the block. The plain translation is asked
  only when the dictionary has nothing.
- Tapping Translate (文A) still opens the full card for Save to Practice, Anki, AI meaning, grammar
  and characters; its dictionary block is the compact one too.
- Tapping an English word with Simplified Chinese subtitles opens a wide, dark navy card:
  - the word (or phrase) and the close X;
  - a bordered pill with a speaker, the localized US label and the IPA, when known;
  - one block per part of speech: a blue chip (`adj.`, `n.`, `v.`, or no chip for a
    phrase) and the Chinese meanings, split at `；`;
  - an "Examples" heading and up to two example cards. Each card has a speaker, the
    English sentence with the target word in blue, and the Chinese translation;
  - a subdued "Dictionary: Youdao" line;
  - then the existing blocks: meaning in this sentence (AI, when on and found), grammar,
    character details, deck, word by word, and the action bar.
- The IPA comes from Youdao, else the bundled American IPA. A phrase has no IPA pill; the
  speaker moves beside the title.
- The word speaker plays Youdao's US recorded voice, else dictionaryapi.dev's US audio,
  else Google's voice, else the phone's. Example speakers read the English sentence
  through the same chain; Youdao `dictvoice` accepts the sentence. Playback is cached by
  text and language.
- Repeat opens of the same word in one app run reuse the cached dictionary data and
  audio. There is no prefetch of dictionary audio for the line's other words.
- If Youdao is slow or unavailable, the card keeps its dark style and shows the normal
  translated-meaning panel and the rest of the card. The word still saves.
- `Save to Practice` saves the meaning in the sentence plus the dictionary summary, as
  the card does today. A saved word opened again still gets the rich block, but its saved
  meaning is not overwritten. The AI meaning-in-sentence and grammar are unchanged.
- Other language pairs, Chinese (Traditional), and the browser extension are unchanged.

## Technical constraints / invariants

- [Translation](../../AGENTS.md#architecture-rules): Google is still the default
  subtitle engine, ML Kit the switch, no key required. This change adds a dictionary
  lookup for the word card, not a subtitle engine.
- [Study tools](../../AGENTS.md#architecture-rules): one word card, one action bar, no
  button per app. The rich block only adds reading material; Save, Anki, known words,
  deck, grammar and character details keep their existing behavior.
- Defaults: no new setting and no key. A new user can open an English word with Chinese
  and get the card without changing anything. `phone_voice` is respected: when on, no
  online dictionary audio is fetched.
- Network: only HTTPS, `dict.youdao.com` and `api.dictionaryapi.dev`; no redirects to
  other hosts, bounded response size and timeouts. The word or phrase is sent, never the
  sentence. The Youdao endpoint is unofficial; the owner picked it on 2026-12-08 with
  its published non-commercial/automated-extraction terms in view. The card does one
  lookup per tap and caches it; it never bulk-scrapes.
- The dictionary audio from dictionaryapi.dev is Wiktionary data under CC BY-SA 3.0/4.0;
  attribution is added to `THIRD_PARTY_NOTICES.md`. No dictionary data or examples are
  shipped in the APK; only the word requested is fetched.
- Theme: the card's navy/blue roles live in `ui/theme/Theme.kt`; no new hex literals in
  UI files. The nested dark scheme applies only to the English → Chinese card.
- Strings: user-visible text goes in `res/values/strings_practice.xml` with the same keys
  in every translated `values-*` file; `AppLanguageTest`/lint must pass.
- No code, CSS or assets copied from youtube-language-reactor (it has no license).
- `docs/project/areas/study-tools-and-anki.md` and
  `docs/project/areas/translation.md` describe the new dictionary source.

## Proposed approach / plan

1. Write this spec, the strings in all interface languages, and the privacy/notices/docs
   updates.
2. `translation/YoudaoDictionary.kt`: `DictionaryEntry`, `DictionaryMeaning`,
   `DictionaryExample`; URL for `jsonapi`; a testable `parseYoudaoWord`; `ec.trs`,
   `web_trans` and `blng_sents_part` parsing; POS grouping and meaning splitting outside
   parentheses; HTML entity/tag handling; US IPA; at most two examples; a 200-entry
   in-memory LRU. OkHttp with an 8 s timeout, a 512 KiB response cap, no redirects.
3. `translation/DictionarySpeech.kt`: Youdao `dictvoice?audio=…&type=2` first, then
   dictionaryapi.dev's `-us` audio (`api.dictionaryapi.dev` only), with an MP3/size
   check, a short timeout and a per-run "audio API unavailable" rest so a broken host is
   not asked on every word. Record into the existing `PronunciationCache` file.
4. `ui/theme/Theme.kt`: a navy/blue `dictionaryCardColorScheme` (surface, containers,
   primary, outline, error roles; no Material defaults).
5. `ui/DictionaryCard.kt`: the always-dark `DictionaryCard` composable: title, IPA pill,
   POS groups, dashed divider, examples, source line, and a small progress line while
   Youdao answers. `ui/WordLearningSheet.kt` keeps the dialog, adds the rich state and
   the conditional width/height/dark scheme, and hides the old dictionary panel when the
   rich block is shown.
6. `AppViewModel`/`DualSubApp`: `dictionaryEntry(selection)` (English → Simplified
   Chinese only) and `onSpeakText`; pass them to the card. `WordMeaningState` loads the
   dictionary and the AI context in parallel; only if the dictionary has no entry does it
   call the existing translation.
7. `WordPronouncer`/`WordAudioRecorder`: for English and `phone_voice` off, try the
   recorded dictionary audio before Google/phone; skip the line's Google prefetch for
   English so the tapped word gets the recorded voice; Anki word sound uses the same
   source.
8. Unit tests for parsing, meaning splitting, examples, URL building, host allowlists
   and the English → Chinese check. Add an offline Compose test or UI evidence for the
   card; run the checks in the validation plan.

## Acceptance criteria

- [ ] Tapping an English word with Simplified Chinese shows the dark dictionary block in the tap
      bar itself (IPA pill, POS meanings, examples), without a second tap, and without asking a
      plain translation.
- [ ] An English word tapped with Simplified Chinese opens a dark card showing the word,
      its US IPA (Youdao or bundled), parts of speech, Chinese meanings and up to two
      bilingual examples; the target word is highlighted; no POS/IPA is shown twice.
- [ ] The word speaker plays Youdao's US audio; with Youdao unavailable it tries
      dictionaryapi.dev's US audio, then Google, then the phone; with `Use the phone's
      voice` on it does not fetch online dictionary audio. Example speakers work and
      failures fall back without an error dialog.
- [x] Save to Practice stores the meaning in this sentence plus the dictionary summary;
      the AI meaning, grammar, characters, deck, known words, Anki and the action bar
      still work. Saving is not duplicated by a star.
- [ ] Youdao timing out or answering without meanings shows the existing translated
      meaning panel in the dark card, and the word still saves.
- [x] Other language pairs and Chinese (Traditional) are unchanged; subtitle
      translation, its Google/ML Kit/YouTube fallbacks and existing tests are unchanged.
- [x] New strings exist in all nine interface languages; lint has no missing
      translations; no new hex literals outside `Theme.kt`; the card uses only roles.
- [ ] Unit tests for the Youdao parser, example highlight, URL builders and
      `isEnglishToChinese` pass; the card has offline UI evidence matching the reference.
- [x] `PRIVACY.md`, `THIRD_PARTY_NOTICES.md`, the study-tools and translation area files
      describe Youdao, dictionaryapi.dev and their limits.

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest --tests "com.kienhoang.dualsubreplay.translation.YoudaoDictionaryTest" --tests "com.kienhoang.dualsubreplay.translation.DictionarySpeechTest"` — parser, POS, examples, URLs, English→Chinese check pass | Local/JDK |
| Android lint/build | `./gradlew formatCheck complexityCheck testDebugUnitTest lintDebug assembleDebug` | Local/CI |
| Managed-device/emulator | Offline Compose fixture: dark card with a fake `DictionaryEntry`; word/IPA/POS/examples/speakers visible; no live Youdao. `./gradlew pixel2Api36DebugAndroidTest` if the API 36 image is available | Managed Pixel 2 API 36 |
| Physical-device/manual | Real video, English subtitles, Simplified Chinese: tap a word; hear the US audio; open examples; save; reopen; turn on `Use the phone's voice` and confirm no dictionary audio; check Light and Dark themes | Physical Android phone; not run here |
| Live YouTube | Captions and tapping on a real video | Live network; not established by offline tests |
| Documentation/process | Spec links, strings, privacy and notices; no leftover placeholders | Local review |

## Risks / edge cases

- Youdao is an unofficial endpoint and its terms restrict non-commercial use and
  automated extraction. It can change, throttle or block; the card falls back, but the
  rich block disappears. The owner accepted the risk on 2026-12-08. If it is rejected
  later, removing the source leaves the existing card.
- dictionaryapi.dev's audio files can answer 502 or HTML (observed 2026-12-08); it is a
  fallback only, its content is validated, and a failed host is rested for the run.
- The card is wider than the current dialog; very small screens need the scroll and the
  action bar still in view. The dark card on a light theme is deliberate.
- The saved dictionary summary can be long; `Practice` and Anki keep accepting it. The
  existing meaning editor and the AI meaning are unchanged.
- Youdao writes Simplified Chinese; Traditional Chinese and other pairs are excluded.
- No LICENSE in the reference: no code, CSS or asset copying. The design is
  reimplemented with Compose and Material roles.

## Release intent

`release:patch` (the APK changes). Merging publishes nothing; the change ships in the
next release the owner decides on. No Gradle version constants change.

## Implementation result

Implemented on the Android app only:

- `translation/YoudaoDictionary.kt`: the `jsonapi` request (no redirects, 8 s call, 512 KiB
  cap), a testable parser for `ec.trs`, `web_trans` and `blng_sents_part`, POS grouping,
  semicolon splitting outside brackets, HTML entity/tag handling, US IPA and at most two
  examples, and a 200-entry in-memory cache. No Youdao code was copied.
- `translation/DictionarySpeech.kt`: Youdao `dictvoice` (`type=2`) first, then the Free
  Dictionary API's `-us` audio (only `api.dictionaryapi.dev`), MP3/size validation and a
  2-minute rest after both fail. The chain then falls to Google's voice and the phone's.
- `ui/DictionaryCard.kt`: the IPA pill, POS chips, meanings, dashed divider, example cards,
  blue target-word highlight and the "Dictionary: Youdao" line. `ui/theme/Theme.kt` has the
  navy/blue `dictionaryCardColorScheme`, used only for the English → Simplified Chinese card.
- `ui/PhraseSelection.kt`: the tap bar shows the same block first (`QuickDictionary` bound only
  on an English → Simplified Chinese screen, `quickDictionaryLanguages` reading the languages as
  the word card does, a 320 dp cap with scrolling, the dark scheme, and the plain translation
  asked only when the dictionary has nothing). The AI meaning in the sentence stays under it.
- `ui/WordLearningSheet.kt`: the rich block, wide dark dialog, IPA fallback to the bundled
  American IPA, hidden old dictionary panel when Youdao answered, read-only saved meaning
  for an existing word, and the existing AI/grammar/character/deck/Anki/action-bar blocks.
- `AppViewModel.dictionaryEntry` (online translation only) and `DualSubApp`'s word/example
  speakers. `WordPronouncer`/`WordAudioRecorder` try the recorded dictionary voice first for
  English unless the phone's voice is chosen; English line words are no longer prefetched
  from Google, so the tapped word gets the recorded voice.
- Strings in all nine interface languages; `PRIVACY.md`, `THIRD_PARTY_NOTICES.md`, the
  translation licence asset, the translation/study-tools area files and the new spec.

Deviations from the plan, recorded deliberately:

- Youdao is tried before dictionaryapi.dev because Youdao answered with a valid MP3 when
  checked on 2026-12-08 while dictionaryapi.dev's media host answered with HTML. The
  dictionaryapi source remains the fallback, not a dependency.
- US only; no UK accent setting and no UK IPA table in this change.
- No MyMemory fallback for the card or subtitles. The card uses Youdao and then the app's
  existing translated meaning; subtitles keep Google/ML Kit/YouTube. YLR's MyMemory subtitle
  fallback is weaker than the app's existing one.
- The screenshot's star is omitted; Save to Practice is the one save control (owner design
  2026-11-17). The desktop hover/pin/R hints do not apply on Android.
- Previous/next line buttons are handled in the separate
  [2026-12-08 spec](2026-12-08-previous-and-next-on-by-default.md), not duplicated in the card.

## Validation result

Passed locally (Linux/WSL, JDK 21, Android SDK 37.2 installed for the build):

- `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`.
- `:app:testDebugUnitTest --tests "...YoudaoDictionaryTest" --tests "...DictionarySpeechTest"`:
  parser, POS, examples, URL/allowlist and English → Chinese checks pass.
- The full `:app:testDebugUnitTest` suite (1768 tests) passes after the three pre-existing
  German held-out test resources were locally normalized from CRLF to LF; the WSL checkout
  stores them with CRLF and their SHA-256 gates fail only for that reason. The resources were
  restored; CI checks out LF.
- `formatCheck`, `complexityCheck` (0 code smells), `lintDebug`, `assembleDebug` and
  `assembleDebugAndroidTest`.

Not run locally: the API 36 managed-device image is not installed, so
`WordCardDictionaryUiTest` (offline screenshot `word-card-youdao`) and
`ListenPlaysAndLineButtonsUiTest` remain for PR CI. No physical-phone or live-YouTube check
was made; those are the remaining manual checks. The Youdao endpoints were checked once with
curl on 2026-12-08 (`ultimate`: dictionary JSON with IPA/meanings/examples, `dictvoice` MP3;
dictionaryapi.dev media answered HTML, which is why it is only a fallback).
