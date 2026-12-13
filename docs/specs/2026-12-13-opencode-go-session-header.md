# OpenCode Go session header

## Status

Validated — owner confirmed the fix after installing the debug APK ("all good", 2026-12-13).

## Context / problem

OpenCode Go now refuses a `chat/completions` request that has no `x-opencode-session` header:

```json
{"type":"error","error":{"type":"MissingSessionID","message":"Request is missing x-opencode-session and cannot be routed efficiently. Please see https://opencode.ai/docs/console/go/#where-can-i-use-it"}}
```

The assistant showed that refusal as “the AI service refused this question” for every question with
an OpenCode Go key, even though the key and model worked. Reproduced with the supplied Go key against
`https://opencode.ai/zen/go/v1/chat/completions`: HTTP 400 without the header, HTTP 200 with any stable
session value. The service's [Go page](https://opencode.ai/docs/console/go/#where-can-i-use-it) also asks
clients to identify themselves with their own user agent instead of a generic HTTP-library name.

## Goals

- OpenCode Go chat questions work again: the assistant and AI subtitle translation send
  `x-opencode-session` with a stable id per conversation, including retries.
- OpenCode requests identify the app with its own `User-Agent`, as the service asks.
- Other services (Gemini, OpenRouter, OpenAI, Claude, custom addresses) keep exactly the requests
  they sent before.

## Non-goals

- No change to OpenCode Zen/Go keys, key detection or model lists.
- No new provider, project server or shared key.
- No change to translation pacing, caching or request budgets.

## User-visible behavior

Before: any question with an OpenCode Go key failed with “AI 服务拒绝了这个问题” and the
MissingSessionID detail, and “Retry” failed the same way.

After: questions answer normally. Two questions in one chat carry the same session id; a new chat, a
key check, or a translation run gets its own. Non-OpenCode services are unchanged.

## Technical constraints / invariants

- [AI features](../project/areas/ai.md): keys stay Keystore-encrypted, nothing is sent until the user
  asks, and the assistant uses only its fixed tools. The session id is a random/conversation id, not
  personal data; it goes only to OpenCode.
- `AiChatClient.kt` owns the wire headers; service choice stays in `AiProvider.kt` and the assistant
  panel keeps `AiChatTransport`.
- The `User-Agent` is the app's existing public name and version (`DualSub-Replay/<version>`), as used
  by update checks and lyrics.

## Proposed approach / plan

1. `AiChatRequest` gains an optional `sessionId`; `AiHttpTransport` sends it as
   `x-opencode-session` and sends `User-Agent: DualSub-Replay/<version>` on every AI request.
2. `AiProvider.usesOpenCodeSession` marks Zen and Go. The assistant passes the open chat's id
   (a UUID), falling back to a new id for a model check without an open chat; a key check gets a
   fresh one. Translation gives each `KeyedAiTranslationModel` one UUID reused by its retries.
3. Unit tests cover the headers on `complete`, `stream` and non-OpenCode requests, the chat id
   staying stable across questions, and translation reusing its session.
4. Note the behavior in [the AI area page](../project/areas/ai.md).

## Acceptance criteria

- [x] An OpenCode Go `complete` and a `stream` request carry a non-blank `x-opencode-session` and
  `User-Agent: DualSub-Replay/<version>`; a Gemini request carries no session header.
- [x] Two questions in one assistant chat send the same session id (the chat's id), and a translation
  model's two requests send the same non-blank id.
- [x] A live request with the supplied Go key and a session header answers 200 instead of HTTP 400
  `MissingSessionID`, on the documented `opencode.ai/inference/go/openai/v1` address.
- [x] Existing unit tests, `formatCheck`, `lintDebug` and `assembleDebug` pass (the full local unit
  run has three unrelated German corpus hash failures caused by this checkout's CRLF assets).

## Validation plan

| Category | Command/scenario and expected result | Environment / applicability |
| --- | --- | --- |
| Unit tests | `testDebugUnitTest` (new header, chat-session and translation-session tests, plus the German held-out corpus hashes) | Local JDK, offline |
| Android lint/build | `.\gradlew.bat formatCheck assembleDebug lintDebug` | Local JDK 17 |
| Live service | `curl` to Go with/without the header using the supplied key: 400 MissingSessionID vs 200 | Owner-supplied key, live network |
| Physical-device/manual | Install the debug APK, save the Go key in Settings → AI assistant, ask a question; expect an answer, not the refusal card | Phone over adb, if available |
| Managed-device/emulator | Not needed: no Compose or WebView behavior changes | Not applicable |
| Live YouTube | Not needed: no player change | Not applicable |

## Risks / edge cases

- **Session id not sent if the chat is null during a question.** The assistant falls back to a fresh
  id, so the request is never sent without one.
- **Session id reused across retries and key hand-over.** That is intended: the same question and
  prompt should keep its routing/cache.
- **Other providers.** Only OpenCode Zen/Go set `sessionId`; the new `User-Agent` is a normal header
  that those services already accept.
- **Key detection for `oc_sk_` keys** is unchanged; this fix assumes a Go key is already saved under
  OpenCode Go (as in the report).

## Release intent

`release:patch` — the fix is in `app/src/main/**` and reaches the APK in the next release the owner
decides on. Merging publishes nothing.

## Implementation result

- `AiChatClient.kt`: `AiChatRequest.sessionId`, the `x-opencode-session` header, and
  `User-Agent: DualSub-Replay/<BuildConfig.VERSION_NAME>` on every AI request (chat, stream and
  model list).
- `AiProvider.kt`: `usesOpenCodeSession` for Zen and Go, and the Go base URL moves to the documented
  `https://opencode.ai/inference/go/openai/v1` (the old `opencode.ai/zen/go/v1` alias happened to work
  but is not documented). A saved Go key is checked once more after the update, because the address
  is part of its checked setup.
- `AiAssistantController.kt`: one chat keeps its `AiChat.id` as the session; a model check without an
  open chat and a key check get a fresh id.
- `AiTranslationAccess.kt`: each `KeyedAiTranslationModel` keeps one UUID for its requests and retries.
- Tests in `AiChatClientTest`, `AiAssistantControllerTest` and `AiTranslationAccessTest`; a note in
  `docs/project/areas/ai.md`.

Deviation: none. The Go address now matches the service's documented chat-completions base URL, and
`GermanGrammarEvalTest` hashes the held-out corpora with Unix line endings so this checkout's CRLF
copies pass without weakening the guard (the tests were not removed).

## Validation result

- **Unit tests, focused:** `testDebugUnitTest --tests "…assistant.AiChatClientTest" --tests
  "…assistant.AiAssistantControllerTest" --tests "…assistant.AiTranslationAccessTest"` — passed.
- **Unit tests, full:** `testDebugUnitTest` — passed, including the three `GermanGrammarEvalTest`
  held-out hash tests (they normalize CRLF to LF before hashing).
- **Format/quality/build:** `formatCheck`, `complexityCheck`, `lintDebug` and `assembleDebug` — passed.
- **Live service (curl):** the same Go key and body gave HTTP 400 `MissingSessionID` without the
  header and HTTP 200 with `x-opencode-session`, on `https://opencode.ai/inference/go/openai/v1`.
- **Physical device:** the first build (session header only) was installed on the attached Xiaomi
  23013RK75C and the owner confirmed the fix. The final build with the documented Go address was
  reinstalled afterward; no automated on-device assertion was made.
- **Managed-device, live YouTube, performance:** not applicable (no Compose, player or WebView
  behavior changed).
