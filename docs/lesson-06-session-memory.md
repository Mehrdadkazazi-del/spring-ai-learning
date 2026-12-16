# Lesson 06 · Session memory

Each OpenAI-compatible Chat Completions request carries the messages the model can use for that call. The original `POST /api/v1/ai/chat` sends Fiat's system instructions and the current user message every time. The memory endpoint uses a separate ChatClient that also inserts recent conversation messages. The application's conversation ID selects a Spring AI session. It is passed in the advisor context and is not a provider conversation identifier.

## Try it in Postman

Open **Lesson 06 — Session Memory**. With **Spring AI Learning - Local** (`dev`), history and deletion work without a provider. The **OpenAI** run configuration (`dev,openai`) adds inference, which may use provider credits. Without `dev`, all three routes are unavailable.

| Method and path | Contract |
| --- | --- |
| `POST /api/v1/ai/memory/chat` | Send `{"conversationId":"conversation-A","message":"My name is Mehrdad."}`. Returns the ID, `answer`, `model`, `usage`, `finishReason`, and `latencyMs`. The app invokes the model once and extracts metadata from that same response. Omitted metadata can be null. |
| `GET /api/v1/ai/memory/history/{conversationId}` | Returns `conversationId` and `messages` in append order. Each entry has `role` and `text`. An unknown or deleted ID returns an empty list. Only user and assistant messages are exposed. |
| `DELETE /api/v1/ai/memory/history/{conversationId}` | Deletes the session and its log. Returns 204 for existing and absent IDs. A later chat with the same ID creates an empty session. |

Conversation IDs are case-sensitive and use 1–64 ASCII letters, digits, hyphens, or underscores, starting with a letter or digit. The message uses the existing chat limit of 10,000 UTF-16 code units and must be nonblank. Invalid input returns 400. Disabled inference returns 503. History and deletion make zero model calls.

Send the two `conversation-A` requests in order, then ask the same follow-up in `conversation-B` and on ordinary chat. Repeat the two-turn experiment in Persian with `fiat-demo`. The prompt asks Fiat to avoid fabricated financial statistics and claims of database access. Delete `conversation-A` and repeat its follow-up to see how the request changes. Mock responses in the automated tests verify request content and storage behavior. Model answers during a live run can vary.

## What Spring AI 2.1.0 does

1. `MemoryConfig` builds an `InMemorySessionRepository` and a `DefaultSessionService`. `SessionRepository` stores and retrieves session records and event logs. `SessionService` manages their lifecycle, appends events and serves filtered reads.
2. `SessionAdvisors.builder(sessions).memory(...).build()` installs `SessionTurnAdvisor` followed by `SessionMemoryAdvisor` on the separate client. `SessionAdvisors.session(id)` puts the explicit ID into the per-call advisor context. The turn advisor establishes the session and wraps the turn. No compaction is configured.
3. `SessionMemoryAdvisor.before` reads prior events, assembles the prompt with the current system and user messages, and appends the current user event before invoking the model. `after` appends assistant messages that have content. Fiat's system prompt is supplied by the ChatClient each turn.
4. The prompt uses `EventFilter.lastN(2)`. A normal completed turn has two events, so the third call usually sees only the second turn plus the new question and system instructions. This is a turn-aware event window. If the requested slice would start in the middle of a turn, Spring AI can extend the slice to its start. Older events remain stored and appear in `GET /history`. The window counts events, so it does not guarantee a token budget. [Spring AI event filter](https://docs.spring.io/spring-ai/reference/api/session/event-filter.html) · [ChatClient session integration](https://docs.spring.io/spring-ai/reference/api/session/chat-client.html)

## Failure, concurrency and storage

A provider exception can leave a stored user message because it was appended before the call. There is no assistant entry for a failed provider call, and later calls can receive that unanswered user message. The endpoint keeps the app's existing sanitized provider errors and transport retry settings. An HTTP success with blank assistant content can have a null answer and leave the user as the latest stored event.

Within one app instance, the app returns 409 when a second chat or delete overlaps a chat or delete for the same ID. This protects the sequence of reading history, calling the provider, and appending the reply. Different IDs can proceed independently. History remains readable during an in-flight chat and can show the user entry before the answer is available.

The in-memory log lives in one process, is lost on restart, and has no automatic pruning in this lesson. Limiting prompt context does not bound storage. Conversation IDs are lookup keys. Anyone who can reach the dev endpoints and knows an ID can read or delete its history. Use fictional messages on the local interface.

## Legacy API

In the deprecated API, `ChatMemory` read, added and cleared messages by conversation ID. `MessageWindowChatMemory` kept a bounded message history in a `ChatMemoryRepository`. `MessageChatMemoryAdvisor` pulled that history into the prompt and saved turns. In 2.1.0 the session API stores an event log and applies the prompt window on reads. `SessionService`, `SessionRepository`, and `SessionAdvisors` are the corresponding entry points. [Spring AI migration guide](https://docs.spring.io/spring-ai/reference/2.1-SNAPSHOT/upgrading/session-memory.html)

## IntelliJ source study

Start with `MemoryController` for the HTTP contract, then read `MemoryConfig` and `MemoryService`. Attach the resolved `spring-ai-session` and `spring-ai-session-advisor` 2.1.0 sources. Debug `MemoryEndpointsTests.sameIdCarriesHistoryWhileAnotherIdAndPlainChatAreStateless` to see the following sequence without network calls.

| Breakpoint | Inspect |
| --- | --- |
| `MemoryController.chat` → `MemoryService.chat` → `SessionAdvisors.session` | Validated ID, selected client, and per-call advisor context. |
| `SessionTurnAdvisor.adviseCall` → `SessionMemoryAdvisor.before` | Session lookup or creation, filtered history, and the user append. |
| `DefaultSessionService.getEvents` → `InMemorySessionRepository.findEvents` → `EventFilter.applyWindow` | How the repository selects prior events and keeps a turn whole. |
| `PromptHistory.prompt` → `OpenAiChatModel.createRequest` → `ChatEndpointsTests.ProviderStub.intercept` | The ordered prompt and the serialized provider request. |
| `SessionMemoryAdvisor.after` → `InMemorySessionRepository.appendEvent` → `ChatResponses.describe` | Assistant persistence and the metadata returned from that same call. |
| `MemoryService.history` or `delete` → `DefaultSessionService.getEvents` or `delete` | A local history read or deletion with no provider call. |
