# Testing Guide

How to write and run tests in KMP AI Voice Chat. The starter ships with `kotlin.test` plus `kotlinx-coroutines-test` — that's enough for shared logic, the OpenAI DTOs, and the `ChatViewModel`. Add UI testing libraries when you start needing them.

## Where tests live

| Source set | Compiled for | Use |
|---|---|---|
| `composeApp/src/commonTest/` | every test-capable target | Logic that lives in `commonMain` (recommended default) |
| `composeApp/src/jvmTest/` | JVM only | Tests that need Java/Swing APIs |
| `composeApp/src/androidUnitTest/` | Android unit (JVM, Robolectric-style) | Android-specific actuals, manifest-aware tests |
| `composeApp/src/androidInstrumentedTest/` | Android instrumented | Tests that need a device/emulator (UI tests) |
| `composeApp/src/iosTest/` | iOS targets | iOS-specific actuals or UIKit-touching code |
| `composeApp/src/jsTest/`, `wasmJsTest/` | JS / Wasm browser runner | Browser-specific actuals |

The starter currently has `commonTest` only. Add the others on demand — the source set hierarchy is automatic, you just need to create the directory.

## What's in `commonTest` today

```
composeApp/src/commonTest/kotlin/com/xergioalex/kmpaivoicechat/chat/
├── ChatMessageTest.kt              # data class invariants
├── ChatUiStateTest.kt              # state transitions (loading, error, message append)
├── OpenAIResponseParsingTest.kt    # kotlinx-serialization round-trips for the Responses API DTOs
└── ChatViewModelTest.kt            # uses runTest to exercise send/loading/error paths
```

These are the canonical examples to follow when writing tests.

## Running tests

```bash
./gradlew :composeApp:allTests                                                # Everything
./gradlew :composeApp:jvmTest                                                 # Fastest — recommended default
./gradlew :composeApp:testDebugUnitTest                                       # Android unit
./gradlew :composeApp:iosSimulatorArm64Test                                   # iOS simulator
./gradlew :composeApp:jvmTest --tests "com.xergioalex.kmpaivoicechat.chat.ChatViewModelTest"
./gradlew :composeApp:jvmTest --continuous                                    # Watch mode
```

Reports land at `composeApp/build/reports/tests/<task>/index.html`.

## Conventions

1. **Mirror the production package** — `commonMain/kotlin/com/xergioalex/kmpaivoicechat/chat/ChatViewModel.kt` becomes `commonTest/kotlin/com/xergioalex/kmpaivoicechat/chat/ChatViewModelTest.kt`
2. **Class name = production class + `Test`** (`ChatViewModel` → `ChatViewModelTest`)
3. **Method name describes the behavior** — `appendsUserMessageOnSend`. Keep them in `camelCase` for portability across Native/Wasm runners.
4. **Arrange / Act / Assert** structure with a blank line between sections
5. **One behavior per test method.** If a test name needs "and", split it.
6. **No shared mutable state** between tests — tear down or use fresh instances each test

```kotlin
package com.xergioalex.kmpaivoicechat.chat

import kotlin.test.Test
import kotlin.test.assertEquals

class ChatMessageTest {

    @Test
    fun storesRoleAndContent() {
        // Arrange
        val message = ChatMessage(role = ChatRole.User, content = "Hello")

        // Act
        val role = message.role

        // Assert
        assertEquals(ChatRole.User, role)
    }
}
```

## What `kotlin.test` gives you

```kotlin
import kotlin.test.Test
import kotlin.test.BeforeTest
import kotlin.test.AfterTest
import kotlin.test.Ignore
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertContains
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.fail
```

That covers most logic tests. For coroutine code, use `kotlinx-coroutines-test`'s `runTest { ... }` (already wired in `commonTest.dependencies`).

## Suspending / coroutine tests

`kotlinx-coroutines-test` is already in the catalog and wired into `commonTest.dependencies`:

```toml
# gradle/libs.versions.toml
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "kotlinx-coroutines" }
```

```kotlin
// commonTest — ChatViewModelTest example
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ChatViewModelTest {

    @Test
    fun appendsAssistantReplyOnSuccess() = runTest {
        val service = FakeOpenAIChatService(reply = "Hi there")
        val vm = ChatViewModel(service)

        vm.send("Hello")
        // advance virtual time / collect once if needed

        val messages = vm.uiState.value.messages
        assertEquals(2, messages.size)
        assertEquals(ChatRole.Assistant, messages.last().role)
        assertEquals("Hi there", messages.last().content)
    }
}
```

`runTest` provides a `TestDispatcher` so virtual time advances instantly — your tests don't actually wait for delays.

## OpenAI DTO round-trips

`OpenAIResponseParsingTest` exercises the kotlinx-serialization codecs. The pattern:

```kotlin
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class OpenAIResponseParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesAssistantOutputText() {
        val raw = """{"output":[{"content":[{"type":"output_text","text":"Hi there"}]}]}"""

        val response = json.decodeFromString<OpenAIResponse>(raw)

        assertEquals("Hi there", response.outputText())
    }
}
```

Add a test for every new field you read from the response or send in the request.

## Compose UI tests (when you need them)

Compose Multiplatform offers `compose-ui-test-junit4` (JVM/Android) and `compose-ui-test` for non-JVM targets. The starter doesn't wire them — when you add UI tests, declare:

```kotlin
commonTest.dependencies {
    implementation(libs.compose.ui.test)              // multiplatform
}
jvmTest.dependencies {
    implementation(compose.desktop.uiTestJUnit4)
}
```

Then write tests with `runComposeUiTest` (multiplatform) or `createComposeRule()` (JVM/Android):

```kotlin
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ChatScreenTest {
    @Test
    fun showsEmptyState() = runComposeUiTest {
        setContent { ChatScreen(viewModel = stubViewModel()) }
        onNodeWithText("Ask anything to start the conversation.").assertIsDisplayed()
    }
}
```

Document the addition in [Technologies](TECHNOLOGIES.md).

## Mocking

The starter has no mocking framework. For multiplatform code, prefer **fakes** (hand-rolled implementations) over mocks — they work in every target and survive refactors better. `ChatViewModelTest` uses a fake `OpenAIChatService` rather than mocking Ktor.

If you must mock, MockK is JVM-only; for KMP use `mockative` or pass interfaces and write fakes.

## What to test

**Always:**

- Pure logic in `commonMain` (mappers, validators, formatters, state reducers like `ChatUiState`)
- ViewModels — their public state should be deterministic for a given input (`ChatViewModelTest`)
- Serialization round-trips for any DTO you ship (`OpenAIResponseParsingTest`)
- `expect`/`actual` boundaries — at minimum a smoke test per platform that the `actual` doesn't throw

**Sometimes:**

- Composable layouts — only when the layout is non-trivial; UI tests are expensive
- The `OpenAIChatService` HTTP path — with `MockEngine` from Ktor, when behavior depends on status codes / response shape

**Rarely:**

- Pure Material 3 wrappers without state — they break on every Material upgrade and rarely catch real bugs

### Coverage gaps worth filling

The voice features landed without new tests. These are the highest-value targets to add next:

- **`ChatViewModel` voice state machine.** The new `startRecording()` / `stopRecordingAndSend()` / `cancelRecording()` intents drive `isRecording`, `isTranscribing`, and `recordingMillis` on `ChatUiState`. Use a fake `AudioRecorder` (returns a canned `RecordedAudio`), a fake `OpenAITranscriptionService` (returns a canned transcript), and a fake `MicrophonePermission` to exercise: permission denied → error state; happy path → transcript becomes a user message → existing chat flow appends an assistant reply; cancel mid-recording → state resets without calling the transcription service
- **`RealtimeEvent` JSON parsing.** `realtime/RealtimeEvents.kt` decodes a sealed family of incoming events. Mirror the `OpenAIResponseParsingTest` pattern: drive `Json.decodeFromString<RealtimeEvent>(...)` against canned JSON for each variant (`session.created`, `response.audio.delta`, `response.audio_transcript.delta`, `error`, …) and assert the right `RealtimeEvent` subtype + payload
- **`RealtimeVoiceViewModel` status transitions.** The status enum (`Idle / Connecting / Listening / AssistantSpeaking / Error`) reacts to events from a `RealtimeVoiceClient`. Use a fake client that emits a canned `Flow<RealtimeEvent>` — assert the state machine traverses the expected statuses and forwards `AssistantAudioChunk` payloads to a fake `PcmAudioPlayer`

These are pure `commonTest` work — no platform audio APIs needed because the audio classes are interfaces.

## Coverage

No coverage tool is wired. To add Kover (multiplatform-friendly):

```kotlin
// composeApp/build.gradle.kts
plugins {
    id("org.jetbrains.kotlinx.kover") version "0.9.0"
}
```

Then `./gradlew koverHtmlReport`. Update [Technologies](TECHNOLOGIES.md) and [Development Commands](DEVELOPMENT_COMMANDS.md) when you add it.

## Speed tips

- Keep `:composeApp:jvmTest` as your inner loop — it's typically <1s per change after the first run
- Use `--continuous` to re-run on save
- Don't run `:composeApp:allTests` on every save — reserve it for pre-push
- iOS test tasks are slow because they boot a simulator; only run them when touching `iosMain`

## Pre-push checklist

```bash
./gradlew :composeApp:assemble :composeApp:allTests
```

If both pass, you can push. Configure CI to run the same.
