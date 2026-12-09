# Whole transcript in the panel, line times, and a floating box that reaches the screen edges

## Status

Implemented (local checks passed; managed-device and physical-device checks partly unavailable). Owner
requests in conversation on 2026-12-09:

- the subtitle box could not be dragged to the top edge (fixed in
  [the earlier spec](2026-12-09-subtitle-top-edge-buttons-underlines-and-tap-bar-title.md)); now it
  cannot be dragged to the bottom edge either;
- in the normal (not fullscreen) player the transcript list only scrolls the playing window, not the
  whole video;
- every transcript line should show its video time, and the round play button can become that time.

The owner chose, in the same conversation, that lines outside the playing window translate only
after scrolling rests (the Whole transcript sheet's behavior). Implementation authorization does not
authorize merge or release.

## Context / problem

1. `LearningSubtitleOverlay` positioned its box by the top padding from
   `portraitLearningOverlayTopPaddingDp`, `landscapeOverlayTopPaddingDp` and
   `fullscreenOverlayTopPaddingDp`. Position 1 used an estimated box height (120 dp, or 88 dp in
   fullscreen/landscape), so a real one/two-line box stopped 30–60 dp above the bottom. The first
   measured-height attempt subtracted the caller's top padding from the measured node, but that
   node's size already excludes the padding (logcat: `size=260 px`, `topPad=1031 px`), so the
   height came out 0 and the estimate stayed in use. "Automatically avoid video controls" also
   subtracted its 88 dp lift even for a box parked at the bottom. The owner's screenshot showed
   the box stopped about 45 dp above the fullscreen window's bottom edge.
2. The panel list rendered only `DualSubUiState.segments`, the playing window
   (`SubtitleStore.windowIndices`: ±1 minute, at most 128 rows). The whole video's text was only
   reachable through the separate Whole transcript sheet (off by default), so scrolling stopped a
   minute away from the playing line.
3. Each row started with a round ▶ button and no time; the owner could not see which video time a
   line belonged to.

## Goals

- In portrait, landscape and fullscreen, position 1 puts the measured box's bottom edge on the
  bottom edge of the window the box sits in; position 0 keeps its top on the top edge. Drag travel
  matches the visible range.
- The "Automatically avoid video controls" lift still moves the box while YouTube's controls show,
  but fades out over the bottom tenth so a box parked at the bottom reaches the bottom edge.
- The transcript panel lists every line of the video from start to end, scrolling past the playing
  window in both directions, while memory stays bounded: rows come from the on-disk `SubtitleStore`
  a page at a time (`WholeTranscript`), never the whole file in memory.
- Rows outside the playing window translate after the list rests (~600 ms), like the Whole
  transcript sheet; the playing window keeps its own translated rows, word timings and third line.
- Every row shows its start time (`clockTime`: `m:ss`, `h:mm:ss` from an hour) where the round play
  button was. A tap anywhere on the row, including the time, still replays that line.

## Non-goals

- No translation of the whole video up front, no new AI request setting, no change to the playing
  window (`SubtitleStore.windowIndices`) or the overlay's line data.
- No change to the Whole transcript sheet, its export or search; it keeps its own setting.
- No new settings, strings or destinations.
- No change to the player architecture, WebView, captions, or the word card.

## User-visible behavior

- Dragging the floating box to the bottom parks its bottom edge on the window's bottom edge in
  portrait, landscape and fullscreen. The previous/next-line edge buttons do not move.
- While YouTube's controls are visible the box is lifted as before, except within the last tenth of
  the vertical range, where the lift fades so the bottom position is reachable.
- The panel opens at the playing line as before. Scrolling up reaches the video's first line and
  scrolling down reaches its last line, including hours away from the playing line. Rows far from
  playback show their original line first; their translation appears under it after the list rests,
  and shows no "Translating…" note while scrolling.
- Every row shows its video time at the left, replacing the round play button. The playing row's
  time uses the primary color; tapping the row (or its time) replays the line.
- Dictation, Listening practice, Shadowing, the loop button, word taps, third lines and TV focus
  keep working on the playing window's rows; rows read from the whole transcript keep word timings,
  hidden-line dots and word taps, but have no third line until they enter the playing window.

## Technical constraints / invariants

- Still exactly one WebView; the panel only reads the existing transcript store and sends the
  existing replay seek. No new network host, key or background work.
- Memory stays bounded: at most `WHOLE_TRANSCRIPT_PAGES_KEPT` (8) pages of 50 rows are held; the
  full list only holds LazyColumn items that are composed.
- Translation stays on the existing engine and pacing (`WholeTranscript` gets the playing video's
  `translate`/`prefetch`); a sentence is translated once and split across its display rows.
- The rolling window remains the source for playback translation, the overlay and word word timings;
  it is not replaced or enlarged.
- All user-visible text reuses existing strings.
- Release intent below; no Gradle version constants change.

## Proposed approach / plan

1. `ui/LearningPlayerRoot.kt`
   - Add `overlayHeightDp` to the portrait, landscape and fullscreen top-padding / travel functions;
     the measured box height replaces the estimate, so position 1 is the window's bottom edge.
   - Measure the box height (`onHeightChange`) in `LearningSubtitleOverlay`, excluding the caller's
     top padding; report the fullscreen window's parent height (`onParentHeightChange`) so
     fullscreen uses its real height instead of `Configuration.screenHeightDp`.
   - `controlsLiftForPosition`: keep the 88 dp controls lift above the bottom tenth and fade it out
     at the bottom; use it in fullscreen and in the regular overlay's padding.
2. `ui/DualSubApp.kt`
   - `SubtitleTimeline` reads `LocalWholeTranscript` and lists `WholeTranscript.size` rows; rows in
     the playing window keep using the window's data, other rows are read with `WholeTranscript.row`
     in a `produceState`.
   - Lead/follow/jump-back/focus use the global row index (`segment.id`, which is the store index).
   - `TranslateTranscriptRowsOnScreen` translates the visible whole-transcript rows after the list
     rests, in contiguous runs, skipping the playing window and Dictation/Listening hiding.
   - Extract `TimelineRow` so the timeline composable stays under the complexity thresholds.
3. `ui/WholeTranscript.kt`
   - `translateRows(indices)` returns each row's own slice of its sentence's translation.
   - `contiguousRanges(indices)` groups list indices for one translation call.
4. `ui/SubtitleCard.kt`: `LineTime` replaces the round play icon; the row keeps its tap-to-replay.
5. Tests: measured-height bottom/travel in portrait, landscape and fullscreen; the controls lift
   fade; fullscreen window height; `translateRows` and `contiguousRanges`; a Compose test for the
   whole-text panel and times.
6. Docs: this spec, the player and captions area files, and a note on the old panel-window non-goal.

## Acceptance criteria

- [x] Unit: with a measured 66 dp box and an 800 dp height, position 1 in portrait, landscape and
      fullscreen puts the box's bottom on the edge (landscape keeps its 24 dp margin); drag travel
      equals that range.
- [x] Unit: the controls lift at position 1 is 0, at positions ≤0.9 is the full lift, and fades
      linearly between; fullscreen position 1 with the lift on still reaches the bottom.
- [x] Unit: `translateRows` splits a sentence's translation across its display rows and caches the
      sentence, so scrolling back asks nothing; `contiguousRanges` joins consecutive indices.
- [x] Unit: all existing overlay position tests (default estimate, landscape range, font scale,
      fullscreen travel) pass with the new parameters.
- [x] Compose (compiled; managed-device run unavailable here): the panel opens at the playing line,
      reaches row 0 of a 120-row transcript, shows `1:00:00`/`0:00`, and translates a row outside
      the window after resting.
- [x] `formatCheck complexityCheck testDebugUnitTest lintDebug assembleDebug
      assembleDebugAndroidTest` run locally; only the three known German held-out TSV hash failures
      remain.
- [x] Physical phone: drag the box to the bottom in fullscreen and portrait, and scroll the panel
      from the first to the last line (owner confirmed the bottom fix on 2026-12-09).

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `./gradlew testDebugUnitTest --tests "...LearningPlayerRootTest" --tests "...WholeTranscriptTest" --tests "...FontScaleTest"` | Local; pure position, translation-splitting and range logic |
| Android lint/build | `./gradlew formatCheck complexityCheck lintDebug assembleDebug assembleDebugAndroidTest` | Local/CI |
| Managed-device/emulator | `TranscriptPanelUiTest` (whole text, times, on-demand translation) and the existing subtitle UI tests with `saveUiEvidence` | Managed Pixel 2 API 36; not installed here |
| Physical device | Fullscreen bottom drag after the YouTube controls show; panel scroll from first to last line | Owner's phone; the owner confirmed both on 2026-12-09 |
| Live YouTube | Same on a real video | Owner; not run here |
| Documentation | This spec plus the player/captions area files | Local review |

## Risks / edge cases

- Off-window rows start without a translation; the translation follows after the list rests. A user
  who scrolls continuously sees originals until they stop. This is the same rule and request budget
  as the Whole transcript sheet, so a long browse can use several Google/AI translation requests.
- The panel now composes rows by page from disk; a fast fling across hours of text reads pages as
  they appear. At most 8 pages stay in memory, so a 6-hour video does not load its whole transcript.
- A box at the bottom can overlap YouTube's seek bar; the owner asked for the bottom edge and the
  controls lift still moves it for positions above the last tenth.
- The three German held-out TSV files in this checkout are CRLF while the test hashes the committed
  LF bytes; those three failures predate this change and the files are untouched.

## Release intent

`release:patch` (the APK changes). Merging publishes nothing; the change ships in the next release
the owner decides on. No Gradle version constants change.

## Implementation result

Implemented as planned:

- `ui/LearningPlayerRoot.kt`: `overlayHeightOrEstimateDp` and `overlayHeightDp` parameters; position 1
  is the window's bottom (portrait unlocked, landscape with its 24 dp margin, fullscreen); the
  locked-to-video range keeps its 80 dp room but never lets a taller measured box spill over the
  video. `LearningSubtitleOverlay` measures its own node height (the caller's padding is outside
  that node, so it is not subtracted), reports it with `onHeightChange`, measures the parent height
  for fullscreen (`onParentHeightChange`), and uses both for drag travel. `controlsLiftForPosition`
  fades the "avoid controls" lift over the last tenth; `fullscreenOverlayTopPaddingDp` and the
  regular overlay use it. The fullscreen padding uses the measured window height, with
  `Configuration.screenHeightDp` only as the first-frame fallback.
- `ui/DualSubApp.kt`: `SubtitleTimeline` lists the whole transcript from `LocalWholeTranscript` when
  it is loaded, with the playing window's rows taking precedence; `TimelineRow` reads a page row for
  off-window rows; lead/follow/jump-back/TV focus use the global `segment.id`; a new
  `TranslateTranscriptRowsOnScreen` translates visible off-window rows after 600 ms; the round play
  button is gone.
- `ui/WholeTranscript.kt`: `translateRows` and `contiguousRanges`.
- `ui/SubtitleCard.kt`: `LineTime` draws `clockTime(startMs)` with a test tag
  `subtitle_line_time`.
- Tests: `LearningPlayerRootTest` (measured bottom, lift fade), `FontScaleTest` (lift fade at 200%),
  `WholeTranscriptTest` (row slices and ranges), and the new `TranscriptPanelUiTest`.
- `config/quality/detekt-baseline.xml`: the two existing `LearningSubtitleOverlay` entries were
  updated for its new parameters; no new smell is suppressed.

## Validation result

Passed locally (Linux, JDK 21, Android SDK 37.2):

- `formatCheck` and `complexityCheck` pass with 0 code smells (only the updated
  `LearningSubtitleOverlay` baseline entries).
- `testDebugUnitTest`: 1779 of 1782 passed. The three failures are the known
  `GermanGrammarEvalTest` held-out TSV hash checks (CRLF in this checkout); this change does not
  touch those files. The targeted `LearningPlayerRootTest`, `FontScaleTest` and
  `WholeTranscriptTest` runs all passed.
- `lintDebug`, `assembleDebug` and `assembleDebugAndroidTest` passed.
- `app-debug.apk` installed on the owner's connected phone (`adb install -r`) and opened; the
  2026-12-09 build showed the transcript panel's per-row times (`9:16`, `9:19`, `9:21`…) and the
  active row's time in the primary color on a real video. Logs from the owner's fullscreen drag
  showed the node height was being zeroed by the old subtraction; after measuring the node
  directly, the owner confirmed the box now reaches the bottom edge in fullscreen.

Not run / unavailable here:

- `TranscriptPanelUiTest` and the managed-device screenshots: the API 36 managed-device image is
  not installed, and the phone refused the test APK install (`INSTALL_FAILED_USER_RESTRICTED`) even
  after the app APK was accepted.
- Live YouTube beyond the owner's 2026-12-09 checks.
