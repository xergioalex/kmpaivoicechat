# KMP AI Voice Chat — App Overview

A small Kotlin Multiplatform + Compose Multiplatform demo app that connects to OpenAI and provides a minimal ChatGPT-style assistant — by **text, by voice message, and via a live realtime voice session**. The UI is written **once in `commonMain`** and deployed to **Android, iOS, Desktop (JVM), Web (Wasm), and Web (JS)**. The point of this project is to exercise the real bondades of Kotlin Multiplatform — shared domain, shared UI, shared networking, **plus a thin per-platform audio bridge** — on a small but realistic product.

> Looking for the runtime story (gradle commands, IDE setup, troubleshooting)? See [Development Commands](DEVELOPMENT_COMMANDS.md), [Running the App](getting-started/RUNNING_THE_APP.md), and [Troubleshooting](getting-started/TROUBLESHOOTING.md).

> **Demo-only:** this MVP calls OpenAI (HTTP and websocket) directly from the client. **Do not ship this approach to production.** A production version must route requests through a backend proxy. See [Security](SECURITY.md).

## What the app does

### 1. Text chat (the original feature)

| Feature | Where it lives | Notes |
|---|---|---|
| **Send a chat message** | `chat/ChatViewModel`, `ui/ChatScreen` | Appends a user message to state, suspends on the OpenAI call, appends the reply |
| **Render the conversation** | `ui/ChatScreen`, `ui/ChatBubble` | `LazyColumn` of bubbles; user vs assistant distinguished by role + alignment + color |
| **Loading state** | `chat/ChatUiState` | Disabled send button + a loading indicator while a request is in flight |
| **Error state** | `chat/ChatUiState`, `chat/OpenAIException` | API failures, network errors, and missing-key cases mapped to localized strings |
| **OpenAI request** | `chat/OpenAIChatService` | `POST /v1/responses` with the model from `OpenAIConfig.OPENAI_MODEL` and a system instruction |
| **DTO serialization** | `chat/OpenAIModels.kt` | `@Serializable` request/response types decoded by Ktor + kotlinx-serialization |
| **HTTP client** | `chat/HttpClientFactory.createHttpClient()` | Constructed in `commonMain`; engine resolved from the per-target dependency (OkHttp / Darwin / CIO / JS); installs `WebSockets` for the realtime feature |
| **API key plumbing** | `composeApp/build.gradle.kts` → `BuildConfig.kt` | Read from `.env` or the `OPENAI_API_KEY` env var; written into a generated file on the `commonMain` srcDir |
| **i18n: English + Spanish** | `composeResources/values{,-es}/` | Picked from system locale via Compose Multiplatform resources |
| **Material 3 theming** | `ui/theme/AppTheme.kt` | Light/dark color schemes from `MaterialTheme.colorScheme.*` |
| **No persistence (v1)** | — | Conversation lives in `ChatViewModel` only; lost on restart. Persistence is a documented follow-up |

### 2. Voice messages (push-to-talk → transcription → text reply)

A microphone button in the chat composer captures audio and sends it through the existing chat pipeline.

| Feature | Where it lives | Notes |
|---|---|---|
| **Mic button replaces send when input is blank** | `ui/ChatScreen` | Visible only when an `AudioRecorder` was wired in `AppContainer` |
| **Press-and-hold recording UI** | `ui/ChatScreen` (recording bar) | Replaces the composer while `ChatUiState.isRecording` is true; shows elapsed millis |
| **Audio capture** | `voice/AudioRecorder` (interface) + per-platform implementations | Android = `AudioRecord` PCM16 16 kHz → WAV; iOS = `AVAudioRecorder` AAC `.m4a`; Desktop = `javax.sound.sampled.TargetDataLine` PCM16 → WAV; Web = unsupported stub |
| **Transcription request** | `chat/OpenAITranscriptionService` | Multipart `POST /v1/audio/transcriptions` with model `gpt-4o-mini-transcribe` |
| **Hand-off to chat** | `chat/ChatViewModel.stopRecordingAndSend()` | Posts the transcript through the existing `OpenAIChatService` flow; the assistant replies as a normal text bubble |
| **Permission handling** | `voice/MicrophonePermission` (interface) + per-platform implementations | Android uses `ActivityResultContracts.RequestPermission`; iOS uses `AVAudioSession.requestRecordPermission`; Desktop and Web fall back to `AlwaysGrantedMicrophonePermission` |

`ChatViewModel` exposes three intents — `startRecording()`, `stopRecordingAndSend()`, `cancelRecording()` — and three new `ChatUiState` fields: `isRecording`, `isTranscribing`, `recordingMillis`. The constructor's transcription / recorder / permission parameters are **nullable**, so a text-only build still works without wiring the voice stack.

### 3. Realtime voice chat (OpenAI Realtime API)

A button in the chat top bar opens `RealtimeVoiceScreen`, which streams microphone audio to OpenAI's Realtime API over a websocket and plays back the assistant's audio chunks as they arrive.

| Feature | Where it lives | Notes |
|---|---|---|
| **Top-bar button to open realtime** | `ui/ChatScreen` | Hidden when no `realtimeClient` is wired (e.g., on Web) |
| **Realtime screen** | `ui/RealtimeVoiceScreen` | Material 3 layout with an animated voice orb and transcript cards |
| **State machine** | `realtime/RealtimeVoiceViewModel` | `RealtimeUiState { status, transcript, lastUserUtterance, errorMessage }` with status `Idle / Connecting / Listening / AssistantSpeaking / Error` |
| **Websocket client** | `realtime/RealtimeVoiceClient` | Ktor `WebSockets` plugin against `wss://api.openai.com/v1/realtime?model=gpt-4o-realtime-preview` with header `OpenAI-Beta: realtime=v1` |
| **Event DTOs** | `realtime/RealtimeEvents.kt` | Outgoing event DTOs + a sealed `RealtimeEvent` interface for incoming events (`Connected`, `SessionReady`, `AssistantAudioChunk`, `AssistantTranscriptDelta`, `UserTranscript`, `AssistantDone`, `Failure`, `Disconnected`, …) |
| **Mic capture (PCM)** | `voice/PcmAudioStream` (interface) + per-platform implementations | Streams PCM16 24 kHz mono chunks; uploaded as `input_audio_buffer.append` events |
| **Audio playback** | `voice/PcmAudioPlayer` (interface) + per-platform implementations | Plays `response.audio.delta` PCM chunks live (Android `AudioTrack`, Desktop `SourceDataLine`) |
| **Server VAD** | session config sent by `RealtimeVoiceClient` | OpenAI server detects speech endpoints — no client-side VAD needed |

### Voice support matrix

| Feature | Android | iOS | Desktop | Web (JS / Wasm) |
|---|---|---|---|---|
| Text chat | ✅ | ✅ | ✅ | Compiles, blocked by CORS |
| Voice messages (transcription) | ✅ (PCM → WAV) | ✅ (AAC m4a) | ✅ (PCM → WAV) | Stub |
| Realtime voice chat | ✅ | ✅ (AVAudioEngine) | ✅ | Stub |

> iOS realtime ships in v1: `IosPcmAudioStream` taps `AVAudioEngine.inputNode` and uses `AVAudioConverter` to deliver PCM16 LE mono 24 kHz chunks to `RealtimeVoiceClient`; `IosPcmAudioPlayer` uses an `AVAudioEngine` + `AVAudioPlayerNode` pair to play `response.audio.delta` chunks back-to-back. The 🎙 button in the chat top bar appears on iOS just like Android and Desktop.

## Networking per target

`OpenAIChatService`, `OpenAITranscriptionService`, `RealtimeVoiceClient`, and the `HttpClient` they consume all live in `commonMain`. The HTTP engine is the only thing that varies per platform — Ktor resolves it automatically from the dependency declared in the matching source set. The same engine powers regular HTTP requests **and** the realtime websocket because `HttpClientFactory.createHttpClient()` installs the `WebSockets` plugin.

| Target | Ktor engine | Wired in |
|---|---|---|
| Android | `ktor-client-okhttp` | `androidMain.dependencies` |
| iOS (arm64 + simulatorArm64) | `ktor-client-darwin` | `iosMain.dependencies` |
| Desktop JVM | `ktor-client-cio` | `jvmMain.dependencies` |
| Web (JS) | `ktor-client-js` | `jsMain.dependencies` |
| Web (Wasm) | `ktor-client-js` | `wasmJsMain.dependencies` |

Web builds compile and render the UI but **the OpenAI request fails at runtime** because the browser blocks cross-origin requests to `api.openai.com` (CORS) and would expose the key in dev tools anyway. The other three targets reach the API directly. To make web functional, add a same-origin backend proxy and point `OpenAIChatService` (and the realtime URL) at it. See [Security](SECURITY.md).

## API key plumbing

There is no `.env` reader at runtime — keys are baked in at build time:

1. `.env.example` is committed; copy it to `.env` and set `OPENAI_API_KEY=sk-...`.
2. `composeApp/build.gradle.kts` reads the value (or falls back to the `OPENAI_API_KEY` environment variable).
3. A Gradle task writes `composeApp/build/generated/buildconfig/commonMain/kotlin/com/xergioalex/kmpaivoicechat/config/BuildConfig.kt`, registered as a `commonMain` srcDir.
4. Every entry point (`MainActivity`, `MainViewController`, `jvmMain/main.kt`, `jsMain/main.kt`, `wasmJsMain/main.kt`) reads `BuildConfig.OPENAI_API_KEY` from the same call site and injects it into `OpenAIChatService`, `OpenAITranscriptionService`, and `RealtimeVoiceClient` via the `AppContainer`.

`.env` stays git-ignored. The generated file is rewritten on every build and is also git-ignored (it lives under `build/`).

## Source set layout

```
composeApp/src/
├── commonMain/                         ← all UI, ViewModels, networking, voice contracts — shared by every target
│   ├── kotlin/com/xergioalex/kmpaivoicechat/
│   │   ├── App.kt                      ← single shared root composable
│   │   ├── AppContainer.kt             ← DI-lite holder (chat + transcription + audio + realtime)
│   │   ├── Platform.kt                 ← interface Platform + expect fun getPlatform()
│   │   ├── chat/
│   │   │   ├── ChatRole.kt
│   │   │   ├── ChatMessage.kt
│   │   │   ├── ChatUiState.kt          ← + isRecording, isTranscribing, recordingMillis
│   │   │   ├── ChatViewModel.kt        ← + startRecording / stopRecordingAndSend / cancelRecording
│   │   │   ├── HttpClientFactory.kt    ← createHttpClient() in commonMain (installs WebSockets)
│   │   │   ├── OpenAIChatService.kt    ← POST /v1/responses
│   │   │   ├── OpenAITranscriptionService.kt  ← multipart POST /v1/audio/transcriptions
│   │   │   ├── OpenAIConfig.kt         ← BASE_URL, RESPONSES_PATH, TRANSCRIPTIONS_PATH,
│   │   │   │                             REALTIME_WS_URL, model + instruction constants
│   │   │   └── OpenAIModels.kt         ← @Serializable request/response DTOs
│   │   ├── realtime/
│   │   │   ├── RealtimeEvents.kt       ← outgoing/incoming DTOs + sealed RealtimeEvent
│   │   │   ├── RealtimeVoiceClient.kt  ← Ktor websocket wrapper for /v1/realtime
│   │   │   └── RealtimeVoiceViewModel.kt
│   │   ├── voice/
│   │   │   ├── AudioRecorder.kt        ← interface (per-platform concrete classes)
│   │   │   ├── RecordedAudio.kt
│   │   │   ├── PcmAudioStream.kt       ← interface for the realtime mic stream
│   │   │   ├── PcmAudioPlayer.kt       ← interface for realtime playback
│   │   │   ├── MicrophonePermission.kt ← interface + AlwaysGrantedMicrophonePermission
│   │   │   ├── WavWriter.kt
│   │   │   └── Base64Audio.kt
│   │   └── ui/
│   │       ├── ChatScreen.kt
│   │       ├── ChatBubble.kt
│   │       ├── RealtimeVoiceScreen.kt
│   │       └── theme/AppTheme.kt
│   └── composeResources/values{,-es}/strings.xml
│
├── commonTest/kotlin/com/xergioalex/kmpaivoicechat/chat/
│   ├── ChatMessageTest.kt
│   ├── ChatUiStateTest.kt
│   ├── OpenAIResponseParsingTest.kt
│   └── ChatViewModelTest.kt            ← uses kotlinx-coroutines-test
│
├── androidMain/                        ← MainActivity (binds MicrophonePermission), Platform.android.kt;
│                                         AndroidAudioRecorder, AndroidPcmAudioStream, AndroidPcmAudioPlayer,
│                                         AndroidMicrophonePermission; ktor-client-okhttp
├── iosMain/                            ← MainViewController + Platform.ios.kt;
│                                         IosAudioRecorder (.m4a AAC), IosMicrophonePermission, IosAudioSession;
│                                         IosPcmAudioStream (AVAudioEngine tap + AVAudioConverter → PCM16 24 kHz)
│                                         and IosPcmAudioPlayer (AVAudioEngine + AVAudioPlayerNode);
│                                         ktor-client-darwin
├── jvmMain/                            ← Window { App() } + Platform.jvm.kt;
│                                         JvmAudioRecorder (WAV), JvmPcmAudioStream, JvmPcmAudioPlayer;
│                                         ktor-client-cio
├── jsMain/                             ← ComposeViewport { App() } + Platform.js.kt;
│                                         WebAudioRecorder + Web*PcmAudio* throw friendly errors;
│                                         ktor-client-js
└── wasmJsMain/                         ← ComposeViewport { App() } + Platform.wasmJs.kt;
                                          same Web*Audio* stubs as jsMain;
                                          ktor-client-js
```

The five active source sets — `androidMain`, `iosMain`, `jvmMain`, `jsMain`, `wasmJsMain` — share `commonMain` directly. There are **no intermediate source sets** (no `nonWebMain`, no `webMain`); each platform brings its own Ktor engine and its own audio implementations in its own dependency block / Kotlin folder.

## Architecture in three layers

```
                    ┌──────────────────────────────────────────────┐
   commonMain  →    │  ui/ (ChatScreen, RealtimeVoiceScreen, …)    │  collectAsStateWithLifecycle
                    └────────┬───────────────────────┬─────────────┘
                             │ reads                 │ reads
                             ▼                       ▼
            ┌────────────────────────┐    ┌──────────────────────────────┐
            │  chat/ChatViewModel    │    │  realtime/                    │
            │  StateFlow<ChatUiState>│    │  RealtimeVoiceViewModel       │
            └────────┬───────────────┘    └──────────┬───────────────────┘
                     │ calls                          │ calls
                     ▼                                ▼
   ┌─────────────────────────────────────┐  ┌──────────────────────────────┐
   │  chat/OpenAIChatService             │  │  realtime/RealtimeVoiceClient│
   │  + OpenAITranscriptionService       │  │  (Ktor WebSockets)            │
   │  + voice/AudioRecorder (mic capture)│  │  + voice/PcmAudioStream       │
   │  + OpenAIModels (kotlinx-json)      │  │  + voice/PcmAudioPlayer       │
   └────────────────┬────────────────────┘  └──────────────┬───────────────┘
                    │ engine per target                     │ engine + audio per target
                    ▼                                       ▼
   androidMain (OkHttp + AudioRecord)  |  iosMain (Darwin + AVAudioRecorder + AVAudioEngine)  |
   jvmMain (CIO + javax.sound.sampled) |  jsMain & wasmJsMain (JS + voice stubs)
```

- **`chat/`, `realtime/`, and `voice/` are mostly platform-free Kotlin.** ViewModels, services, DTOs, and the audio interfaces use only kotlinx-coroutines, kotlinx-serialization, and Ktor — all multiplatform. No `expect` is needed for HTTP because Ktor handles it; no `expect` is needed for the audio classes either — see [Architecture → Voice subsystem](ARCHITECTURE.md#voice-subsystem).
- **`ui/` reads the ViewModels.** `ChatScreen` and `RealtimeVoiceScreen` collect their state via `collectAsStateWithLifecycle()` and dispatch user input back through the ViewModels.
- **The platform source sets only contain entry-point glue, the Ktor engine dependency, and the audio implementations.** No business logic lives there.

## How the KMP tools are exercised here

| Pattern | Where to look |
|---|---|
| **Shared composables** | `App.kt`, `ui/ChatScreen.kt`, `ui/ChatBubble.kt`, `ui/RealtimeVoiceScreen.kt`, `ui/theme/AppTheme.kt` — all in `commonMain` |
| **`expect fun` / `actual fun`** | `Platform.kt` (`expect fun getPlatform()`); `actual` in each platform source set |
| **Plain interfaces wired through DI** (instead of `expect/actual`) | `voice/AudioRecorder`, `voice/PcmAudioStream`, `voice/PcmAudioPlayer`, `voice/MicrophonePermission` — see [Standards → Audio classes](STANDARDS.md#audio-classes-plain-interfaces-not-expectactual) |
| **Multiplatform networking via library, not `expect`** | Ktor + per-target engines — see [Architecture → Networking](ARCHITECTURE.md) |
| **Multiplatform websockets via library** | Ktor `WebSockets` plugin powers `RealtimeVoiceClient` — see [Architecture → Realtime websocket](ARCHITECTURE.md#realtime-websocket) |
| **Multiplatform serialization** | `chat/OpenAIModels.kt` and `realtime/RealtimeEvents.kt` use `kotlinx-serialization-json`'s `@Serializable` |
| **Compose Multiplatform resources** | `composeResources/values/strings.xml` + `values-es/strings.xml`; consumed via `Res.string.*` from the generated `kmpaivoicechat.composeapp.generated.resources` package |
| **`androidx.lifecycle` ViewModels in common code** | `ChatViewModel` and `RealtimeVoiceViewModel` extend the multiplatform `ViewModel`; use `viewModelScope` for OpenAI requests and the websocket loop |
| **Build-time configuration injection** | `composeApp/build.gradle.kts` generates `BuildConfig.kt` from `.env`; the generated dir is added to `commonMain` srcDirs |
| **Coroutine testing** | `commonTest` uses `kotlinx-coroutines-test`'s `runTest` to exercise `ChatViewModel` |

## DI-lite via `AppContainer`

There's no Koin / Kodein / Dagger — just a small data class:

```kotlin
data class AppContainer(
    val chatService: OpenAIChatService,
    val transcriptionService: OpenAITranscriptionService?,
    val audioRecorder: AudioRecorder?,
    val microphonePermission: MicrophonePermission?,
    val pcmAudioStream: PcmAudioStream?,
    val pcmAudioPlayer: PcmAudioPlayer?,
    val realtimeClient: RealtimeVoiceClient?,
)
```

Every voice / realtime field is **nullable**. A text-only build wires only `chatService`; `ChatScreen` checks each field before showing the matching button.

Each entry point builds its own `AppContainer` from the build-time API key, the platform's HTTP engine, and the platform's audio implementations, then hands it to `App(container)`:

```kotlin
// Android entry point — MainActivity.kt (sketch)
private val microphonePermission = AndroidMicrophonePermission()

override fun onCreate(savedInstanceState: Bundle?) {
    microphonePermission.bind(this)        // Must run BEFORE super.onCreate
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val httpClient = createHttpClient()
    val container = AppContainer(
        chatService = OpenAIChatService(BuildConfig.OPENAI_API_KEY, httpClient),
        transcriptionService = OpenAITranscriptionService(BuildConfig.OPENAI_API_KEY, httpClient),
        audioRecorder = AndroidAudioRecorder(applicationContext),
        microphonePermission = microphonePermission,
        pcmAudioStream = AndroidPcmAudioStream(applicationContext),
        pcmAudioPlayer = AndroidPcmAudioPlayer(),
        realtimeClient = RealtimeVoiceClient(BuildConfig.OPENAI_API_KEY, httpClient),
    )
    setContent { App(container) }
}
```

```kotlin
// Desktop entry point — jvmMain/main.kt (sketch)
val httpClient = createHttpClient()
val container = AppContainer(
    chatService = OpenAIChatService(BuildConfig.OPENAI_API_KEY, httpClient),
    transcriptionService = OpenAITranscriptionService(BuildConfig.OPENAI_API_KEY, httpClient),
    audioRecorder = JvmAudioRecorder(),
    microphonePermission = AlwaysGrantedMicrophonePermission,
    pcmAudioStream = JvmPcmAudioStream(),
    pcmAudioPlayer = JvmPcmAudioPlayer(),
    realtimeClient = RealtimeVoiceClient(BuildConfig.OPENAI_API_KEY, httpClient),
)
application { Window(...) { App(container) } }
```

iOS uses the same shape behind a `lazy` initializer in `MainViewController.kt`. The container is fully populated — `IosAudioRecorder`, `IosPcmAudioStream`, `IosPcmAudioPlayer`, and `RealtimeVoiceClient` are all constructed eagerly, so iOS reaches feature parity with Android and Desktop. The web entry points (`jsMain/main.kt` and `wasmJsMain/main.kt`) build a text-only container — voice / realtime fields stay null.

When the app grows enough to justify a real DI framework, the swap is local to those five entry points.

## Build & run

| Target | Command |
|---|---|
| Desktop (with Compose Hot Reload) | `./gradlew :composeApp:run` |
| Android (debug install) | `./gradlew :composeApp:installDebug` |
| iOS | open `iosApp/iosApp.xcodeproj` in Xcode → ⌘R |
| Web (Wasm, recommended — UI loads, OpenAI call blocked by CORS) | `./gradlew :composeApp:wasmJsBrowserDevelopmentRun` |
| Web (JS, fallback — same CORS limitation) | `./gradlew :composeApp:jsBrowserDevelopmentRun` |
| All Kotlin compiles | `./gradlew :composeApp:assemble` |
| JVM tests | `./gradlew :composeApp:jvmTest` |
| `ChatViewModelTest` only | `./gradlew :composeApp:jvmTest --tests "com.xergioalex.kmpaivoicechat.chat.ChatViewModelTest"` |

> Use Java 21 — `export JAVA_HOME="/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"` on macOS. The bundled Kotlin compiler in Gradle 8.14 doesn't recognize Java 26 yet.

> First time you tap the mic button on Android or iOS, the OS asks for microphone permission. Accept it once — see [Running the App → Microphone permission](getting-started/RUNNING_THE_APP.md#first-time-you-tap-the-mic-button) and [Security](SECURITY.md) for what the app does with the recording.

## What's next

Hooks intentionally left for follow-ups:

- **Streaming text responses** — set `stream: true` on the Responses API request and consume the SSE chunks; render tokens as they arrive
- **Persistence** — keep conversation history (and voice transcripts) across launches (SQLDelight on Android/iOS/JVM, IndexedDB on web)
- **Multiple conversations** — sidebar with a list of chats; each chat has its own message history
- **Markdown rendering** — render assistant replies with code blocks, lists, links via a multiplatform markdown renderer
- **System-prompt / realtime-instruction customization** — UI to edit the `instructions` field of each request type
- **Backend proxy** — the production fix; route HTTP and websocket requests through your own server and remove the client-side key entirely
- **Tool calling** — wire the OpenAI tools / function-calling API and handle round-trips (same hooks for chat and realtime)
- **CORS-friendly web target** — once a backend proxy exists, point the web target at it so chat (and possibly realtime via the proxy) is functional in the browser too

None of these need new cross-platform plumbing — they're product decisions waiting for a product owner.
