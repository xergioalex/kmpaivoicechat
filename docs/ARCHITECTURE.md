# Architecture

This document explains the **big picture** of KMP AI Voice Chat so a new contributor (human or agent) can be productive quickly. For day-to-day commands see [Development Commands](DEVELOPMENT_COMMANDS.md). For language-specific rules see [Standards](STANDARDS.md).

## High-level model

```
                          ┌──────────────────────────────────────────────┐
                          │  composeApp/commonMain                       │
                          │  ──────────────────────────────────────────  │
                          │  • App.kt              (root @Comp.)         │
                          │  • AppContainer.kt     (DI-lite, nullable    │
                          │                         voice fields)        │
                          │  • Platform.kt         (expect)              │
                          │  • chat/               (text chat + voice    │
                          │                         message hooks)       │
                          │  • realtime/           (RealtimeVoiceClient, │
                          │                         RealtimeVoiceVM,     │
                          │                         RealtimeEvents)      │
                          │  • voice/              (AudioRecorder,       │
                          │                         PcmAudioStream/Player│
                          │                         MicrophonePermission)│
                          │  • ui/                 (ChatScreen,          │
                          │                         RealtimeVoiceScreen) │
                          │  • composeResources/                         │
                          └────────────┬─────────────────────────────────┘
                                       │ same Kotlin code
   ┌──────────────┬──────────────┬────┴────┬──────────────┬──────────────┐
   ▼              ▼              ▼         ▼              ▼              ▼
androidMain    iosMain        jvmMain   jsMain         wasmJsMain
  ↓              ↓              ↓         ↓              ↓
MainActivity   MainView-     application  ComposeViewport ComposeViewport
.setContent    Controller    { Window }   { App() }       { App() }
  { App() }    { App() }       App()
   ↓              ↓              ↓         ↓              ↓
ktor-okhttp    ktor-darwin    ktor-cio    ktor-js        ktor-js
+ AudioRecord  + AVAudio      + javax.    + stubs         + stubs
+ AudioTrack   Recorder         sound.     (voice         (voice
+ PCM stream   (m4a) +         sampled    unsupported)   unsupported)
               AVAudio
               Engine
               (PCM16 24 kHz
               in + out)
   ↓              ↓              ↓         ↓              ↓
Android APK    ComposeApp    Desktop      Web JS bundle  Web Wasm bundle
                .framework   installer    (CORS blocks   (CORS blocks
                (consumed    (Dmg/Msi/    OpenAI call)   OpenAI call)
                 by Xcode)    Deb)
```

Every platform mounts the **same** `App(container)` composable. Platform source sets only contain the entry-point glue, the matching Ktor engine, the `actual` for `Platform.kt`, and the per-platform audio implementations.

## Project structure

```
KMPAIVoiceChat/
├── AGENTS.md                          # Single source of truth for AI agents
├── CLAUDE.md → AGENTS.md              # Symlink (do not edit directly)
├── README.md                          # Human-facing intro
├── build.gradle.kts                   # Root build script (declares plugins, applies none)
├── settings.gradle.kts                # rootProject.name = "KMPAIVoiceChat"; module list; TYPESAFE_PROJECT_ACCESSORS
├── gradle.properties                  # JVM args, configuration cache, AndroidX flags
├── gradle/
│   ├── libs.versions.toml             # Single version catalog — pin all deps here
│   └── wrapper/                       # Gradle wrapper jar + properties
├── gradlew, gradlew.bat               # Wrapper launchers
├── local.properties                   # Android SDK path (gitignored)
├── .env                                # OPENAI_API_KEY for the demo (gitignored)
├── .env.example                        # Committed template; copy to .env
├── .env.example           # Committed template
│
├── composeApp/                        # The only Gradle subproject
│   ├── build.gradle.kts               # KMP target list, source-set deps, Android config,
│   │                                  # BuildConfig.kt generation from .env
│   └── src/
│       ├── commonMain/
│       │   ├── kotlin/com/xergioalex/kmpaivoicechat/
│       │   │   ├── App.kt             # @Composable App(container) — mounts ChatScreen
│       │   │   ├── AppContainer.kt    # data class with nullable voice/realtime fields
│       │   │   ├── Platform.kt        # interface Platform + expect fun getPlatform()
│       │   │   ├── chat/
│       │   │   │   ├── ChatRole.kt                       # enum User / Assistant
│       │   │   │   ├── ChatMessage.kt                    # data class
│       │   │   │   ├── ChatUiState.kt                    # + isRecording, isTranscribing, recordingMillis
│       │   │   │   ├── ChatViewModel.kt                  # + startRecording / stopRecordingAndSend / cancel
│       │   │   │   ├── HttpClientFactory.kt              # createHttpClient() — installs WebSockets
│       │   │   │   ├── OpenAIChatService.kt              # POST /v1/responses
│       │   │   │   ├── OpenAITranscriptionService.kt     # multipart POST /v1/audio/transcriptions
│       │   │   │   ├── OpenAIConfig.kt                   # BASE_URL, RESPONSES_PATH, TRANSCRIPTIONS_PATH,
│       │   │   │   │                                       REALTIME_WS_URL, OPENAI_MODEL,
│       │   │   │   │                                       OPENAI_TRANSCRIPTION_MODEL,
│       │   │   │   │                                       OPENAI_REALTIME_MODEL, REALTIME_INSTRUCTIONS
│       │   │   │   └── OpenAIModels.kt                   # @Serializable Responses API DTOs
│       │   │   ├── realtime/
│       │   │   │   ├── RealtimeEvents.kt                 # outgoing/incoming DTOs + sealed RealtimeEvent
│       │   │   │   ├── RealtimeVoiceClient.kt            # Ktor websocket against /v1/realtime
│       │   │   │   └── RealtimeVoiceViewModel.kt         # status state machine (Idle/Connecting/Listening/…)
│       │   │   ├── voice/
│       │   │   │   ├── AudioRecorder.kt                  # interface — mic capture for voice messages
│       │   │   │   ├── RecordedAudio.kt                  # bytes + mime type + filename
│       │   │   │   ├── PcmAudioStream.kt                 # interface — PCM16 24 kHz mic stream for realtime
│       │   │   │   ├── PcmAudioPlayer.kt                 # interface — PCM playback for assistant audio
│       │   │   │   ├── MicrophonePermission.kt           # interface + AlwaysGrantedMicrophonePermission
│       │   │   │   ├── WavWriter.kt                      # PCM16 → WAV header writer
│       │   │   │   └── Base64Audio.kt                    # base64 helper for input_audio_buffer payloads
│       │   │   └── ui/
│       │   │       ├── ChatScreen.kt
│       │   │       ├── ChatBubble.kt
│       │   │       ├── RealtimeVoiceScreen.kt
│       │   │       └── theme/AppTheme.kt
│       │   └── composeResources/
│       │       └── values{,-es}/strings.xml              # + chat_record_*, realtime_*, error_microphone_permission
│       ├── commonTest/kotlin/com/xergioalex/kmpaivoicechat/chat/
│       │   ├── ChatMessageTest.kt
│       │   ├── ChatUiStateTest.kt
│       │   ├── OpenAIResponseParsingTest.kt
│       │   └── ChatViewModelTest.kt    # uses kotlinx-coroutines-test
│       │
│       ├── androidMain/
│       │   ├── kotlin/com/xergioalex/kmpaivoicechat/
│       │   │   ├── MainActivity.kt          # microphonePermission.bind(this) before super.onCreate
│       │   │   ├── Platform.android.kt
│       │   │   ├── voice/AndroidAudioRecorder.kt        # AudioRecord PCM16 16 kHz → WAV
│       │   │   ├── voice/AndroidPcmAudioStream.kt       # 24 kHz mic stream for realtime
│       │   │   ├── voice/AndroidPcmAudioPlayer.kt       # AudioTrack
│       │   │   └── voice/AndroidMicrophonePermission.kt # ActivityResultContracts.RequestPermission
│       │   ├── AndroidManifest.xml          # + RECORD_AUDIO, INTERNET, microphone uses-feature
│       │   └── res/                         # Android-only resources (icons, themes)
│       │
│       ├── iosMain/kotlin/com/xergioalex/kmpaivoicechat/
│       │   ├── MainViewController.kt        # ComposeUIViewController { App(container) }
│       │   ├── Platform.ios.kt
│       │   ├── voice/IosAudioRecorder.kt    # AVAudioRecorder → AAC m4a
│       │   ├── voice/IosMicrophonePermission.kt  # AVAudioSession.requestRecordPermission
│       │   ├── voice/IosAudioSession.kt     # AVAudioSession PlayAndRecord + setActive(true)
│       │   ├── voice/IosPcmAudioStream.kt   # AVAudioEngine input tap + AVAudioConverter → PCM16 24 kHz
│       │   └── voice/IosPcmAudioPlayer.kt   # AVAudioEngine + AVAudioPlayerNode (PCM16 24 kHz playback)
│       │
│       ├── jvmMain/kotlin/com/xergioalex/kmpaivoicechat/
│       │   ├── main.kt                      # application { Window { App(container) } }
│       │   ├── Platform.jvm.kt
│       │   ├── voice/JvmAudioRecorder.kt    # javax.sound.sampled.TargetDataLine PCM16 16 kHz → WAV
│       │   ├── voice/JvmPcmAudioStream.kt   # 24 kHz TargetDataLine
│       │   └── voice/JvmPcmAudioPlayer.kt   # SourceDataLine
│       │
│       ├── jsMain/
│       │   ├── kotlin/com/xergioalex/kmpaivoicechat/
│       │   │   ├── main.kt                  # ComposeViewport { App(container) }
│       │   │   ├── Platform.js.kt
│       │   │   ├── voice/WebAudioRecorder.kt        # throws AudioRecorderException
│       │   │   ├── voice/WebPcmAudioStream.kt       # throws
│       │   │   └── voice/WebPcmAudioPlayer.kt       # throws
│       │   └── resources/index.html         # Web shell (loads composeApp.js)
│       │
│       └── wasmJsMain/
│           ├── kotlin/com/xergioalex/kmpaivoicechat/
│           │   ├── main.kt                  # ComposeViewport { App(container) }
│           │   ├── Platform.wasmJs.kt
│           │   ├── voice/WebAudioRecorder.kt        # throws
│           │   ├── voice/WebPcmAudioStream.kt       # throws
│           │   └── voice/WebPcmAudioPlayer.kt       # throws
│           └── resources/index.html
│
├── iosApp/                            # Xcode project — consumes the ComposeApp framework
│   ├── iosApp.xcodeproj/
│   ├── iosApp/
│   │   ├── iOSApp.swift               # @main SwiftUI App
│   │   ├── ContentView.swift          # ComposeView wraps MainViewControllerKt.MainViewController()
│   │   ├── Info.plist
│   │   └── Assets.xcassets/
│   └── Configuration/                 # Build configurations (Config.xcconfig: PRODUCT_NAME=KMPAIVoiceChat)
│
├── docs/                              # This documentation
└── tmp/                               # Git-ignored scratch space
```

## Source sets and the Kotlin Multiplatform hierarchy

KMP AI Voice Chat uses the default Compose Multiplatform source-set hierarchy with **no intermediate source sets** — `commonMain` plus the five active platform sets is enough because Ktor (and every other dependency we use) is multiplatform.

| Source set | Compiled for | Sees | Used for |
|---|---|---|---|
| `commonMain` | every active target | only multiplatform deps (Compose, Ktor core, kotlinx-serialization, lifecycle) | All shared logic, UI, and `expect` declarations |
| `commonTest` | every test-capable target | `commonMain` + `kotlin.test` + `kotlinx-coroutines-test` | Shared tests for `chat/` |
| `androidMain` | Android target | Android SDK + `commonMain` | `MainActivity`, manifest, `Platform.android.kt`, `ktor-client-okhttp` |
| `iosMain` | `iosArm64` + `iosSimulatorArm64` | `commonMain` + Apple Foundation/UIKit | `MainViewController`, `Platform.ios.kt`, `ktor-client-darwin` |
| `jvmMain` | Desktop JVM target | Java SE + `commonMain` | `Window { App() }`, `Platform.jvm.kt`, `ktor-client-cio` |
| `jsMain` | JS target only | `commonMain` + Kotlin/JS DOM | `ComposeViewport { App() }`, `Platform.js.kt`, `ktor-client-js` |
| `wasmJsMain` | Wasm target only | `commonMain` + Kotlin/Wasm DOM | `ComposeViewport { App() }`, `Platform.wasmJs.kt`, `ktor-client-js` |

> The two web targets each carry their own `main.kt` and Platform actual. They share `commonMain` and the same Ktor engine declaration (`ktor-client-js`), but there is no `webMain` intermediate source set in this repo.

## Platform abstraction

The canonical pattern is the contract in `commonMain` plus an `actual` per target:

```kotlin
// commonMain/Platform.kt
interface Platform {
    val name: String
}
expect fun getPlatform(): Platform
```

```kotlin
// androidMain/Platform.android.kt
class AndroidPlatform : Platform {
    override val name: String = "Android ${android.os.Build.VERSION.SDK_INT}"
}
actual fun getPlatform(): Platform = AndroidPlatform()
```

```kotlin
// iosMain/Platform.ios.kt
import platform.UIKit.UIDevice
class IOSPlatform : Platform {
    override val name: String =
        UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
}
actual fun getPlatform(): Platform = IOSPlatform()
```

**When to add a new `expect`:**

- A piece of code in `commonMain` needs a value or behavior that only the platform can provide (clock, file system, secure storage, push token, etc.)
- The cross-platform abstraction is small (one or two functions / a tight interface)

**When NOT to:**

- The behavior is identical on every platform — just write it in `commonMain`
- The abstraction would balloon — prefer composing from a multiplatform library (Ktor, kotlinx-coroutines, kotlinx-datetime, kotlinx-serialization) that already provides cross-platform actuals
- The need is one-off in a single platform's entry point — keep it in that platform source set

## Networking: library over `expect`

The HTTP layer is the canonical "use a library instead of `expect`" example.

`commonMain/chat/HttpClientFactory.kt`:

```kotlin
fun createHttpClient(): HttpClient = HttpClient {
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    install(Logging) { level = LogLevel.INFO }
    // ... timeouts, default headers, etc.
}
```

The `HttpClient` constructor here is a multiplatform Ktor API. **Ktor resolves the engine at runtime** based on which engine artifact is on the classpath:

```kotlin
// composeApp/build.gradle.kts (excerpt)
sourceSets {
    commonMain.dependencies {
        implementation(libs.ktor.client.core)
        implementation(libs.ktor.client.contentNegotiation)
        implementation(libs.ktor.serialization.json)
        implementation(libs.ktor.client.logging)
    }
    androidMain.dependencies { implementation(libs.ktor.client.okhttp) }
    iosMain.dependencies     { implementation(libs.ktor.client.darwin) }
    jvmMain.dependencies     { implementation(libs.ktor.client.cio) }
    jsMain.dependencies      { implementation(libs.ktor.client.js) }
    wasmJsMain.dependencies  { implementation(libs.ktor.client.js) }
}
```

`OpenAIChatService` accepts the constructed `HttpClient` and posts to `/v1/responses`:

```kotlin
class OpenAIChatService(
    private val apiKey: String,
    private val httpClient: HttpClient,
) {
    suspend fun send(messages: List<ChatMessage>): String {
        val response = httpClient.post("${OpenAIConfig.BASE_URL}${OpenAIConfig.RESPONSES_PATH}") {
            header(HttpHeaders.Authorization, "Bearer $apiKey")
            contentType(ContentType.Application.Json)
            setBody(/* OpenAIRequest */)
        }
        return response.body<OpenAIResponse>().outputText()
    }
}
```

DTOs in `OpenAIModels.kt` are plain `@Serializable` classes — kotlinx-serialization works on every target.

`HttpClientFactory.createHttpClient()` also installs `io.ktor.client.plugins.websocket.WebSockets` so the same `HttpClient` powers the realtime feature — see [Realtime websocket](#realtime-websocket) below.

## Voice subsystem

The voice features (push-to-talk transcription **and** the realtime websocket) need real platform APIs — `AudioRecord` on Android, `AVAudioRecorder` / `AVAudioEngine` on iOS, `javax.sound.sampled` on Desktop, `MediaRecorder` / `AudioContext` on Web. These APIs cannot live in `commonMain`.

Instead of reaching for `expect`/`actual`, the voice layer uses **plain interfaces in `commonMain` plus per-platform concrete classes** wired through `AppContainer`:

```kotlin
// commonMain/voice/AudioRecorder.kt
interface AudioRecorder {
    suspend fun start()
    suspend fun stop(): RecordedAudio
    fun cancel()
}

// commonMain/voice/PcmAudioStream.kt
interface PcmAudioStream {
    suspend fun start(): Flow<ByteArray>   // PCM16 24 kHz mono chunks
    suspend fun stop()
}

// commonMain/voice/PcmAudioPlayer.kt
interface PcmAudioPlayer {
    suspend fun playChunk(pcm: ByteArray)  // PCM16 24 kHz mono
    suspend fun stop()
}

// commonMain/voice/MicrophonePermission.kt
interface MicrophonePermission {
    suspend fun ensureGranted(): Boolean
}

object AlwaysGrantedMicrophonePermission : MicrophonePermission {
    override suspend fun ensureGranted(): Boolean = true
}
```

Per-platform implementations:

| Interface | androidMain | iosMain | jvmMain | jsMain / wasmJsMain |
|---|---|---|---|---|
| `AudioRecorder` | `AndroidAudioRecorder` (AudioRecord PCM16 16 kHz → WAV) | `IosAudioRecorder` (AVAudioRecorder → AAC `.m4a`) | `JvmAudioRecorder` (TargetDataLine PCM16 → WAV) | `WebAudioRecorder` — throws `AudioRecorderException` |
| `PcmAudioStream` | `AndroidPcmAudioStream` (AudioRecord 24 kHz) | `IosPcmAudioStream` (`AVAudioEngine.inputNode.installTapOnBus` + `AVAudioConverter` → PCM16 LE mono 24 kHz, `MutableSharedFlow` `BufferOverflow.DROP_OLDEST`) | `JvmPcmAudioStream` (TargetDataLine 24 kHz) | `WebPcmAudioStream` — throws |
| `PcmAudioPlayer` | `AndroidPcmAudioPlayer` (AudioTrack) | `IosPcmAudioPlayer` (`AVAudioEngine` + `AVAudioPlayerNode`, `scheduleBuffer` per chunk) | `JvmPcmAudioPlayer` (SourceDataLine) | `WebPcmAudioPlayer` — throws |
| `MicrophonePermission` | `AndroidMicrophonePermission` (`ActivityResultContracts.RequestPermission`; `MainActivity` calls `microphonePermission.bind(this)` before `super.onCreate`) | `IosMicrophonePermission` (`AVAudioSession.requestRecordPermission`; `IosAudioSession` configures `AVAudioSessionCategoryPlayAndRecord` for full-duplex) | `AlwaysGrantedMicrophonePermission` | `AlwaysGrantedMicrophonePermission` (recorder still throws — stub by design) |

**Why interfaces and not `expect`/`actual`?** The Android implementations need a `Context` in their constructor. With `expect class`, the constructor signature must match across every target — and `Context` doesn't exist in `commonMain`. Hand-rolling `expect fun createAudioRecorder(...): AudioRecorder` would still leak the per-platform parameter shape into `commonMain`. The interface approach lets each platform construct its concrete class with whatever parameters it needs, then inject the resulting `AudioRecorder` into `AppContainer`. The `commonMain` consumer (`ChatViewModel`, `RealtimeVoiceViewModel`) only ever sees the interface.

This is documented in [Standards → Audio classes (plain interfaces, not expect/actual)](STANDARDS.md#audio-classes-plain-interfaces-not-expectactual).

`AppContainer` holds every voice / realtime field as **nullable** — a text-only build (or the Web target, where the recorder throws) constructs the container with `audioRecorder = null`, and `ChatScreen` simply hides the mic button.

### Voice message data flow

```
User holds mic button
        │
        ▼
ChatViewModel.startRecording()
        │
        ├─ MicrophonePermission.ensureGranted()
        ▼
AudioRecorder.start()
        │
        │  (state: ChatUiState.isRecording = true, recordingMillis ticks)
        │
User releases mic button
        │
        ▼
ChatViewModel.stopRecordingAndSend()
        │
        ├─ AudioRecorder.stop() → RecordedAudio(bytes, mime, filename)
        │  (state: isRecording = false, isTranscribing = true)
        ▼
OpenAITranscriptionService.transcribe(RecordedAudio)
        │  (multipart POST /v1/audio/transcriptions, model gpt-4o-mini-transcribe)
        ▼
OpenAIChatService.send(messages + transcript)
        │  (the existing /v1/responses flow)
        ▼
Assistant reply appended as a regular text bubble
```

The transcript becomes a normal user message in `ChatViewModel` — the assistant doesn't know whether the input came from the keyboard or the microphone.

## Realtime websocket

`realtime/RealtimeVoiceClient` opens a Ktor websocket against `wss://api.openai.com/v1/realtime?model=gpt-4o-realtime-preview` with the `OpenAI-Beta: realtime=v1` header (and the `Authorization: Bearer <key>` header from `BuildConfig`). The client streams microphone PCM16 24 kHz mono chunks as `input_audio_buffer.append` events and consumes the assistant's `response.audio.delta` events back through `PcmAudioPlayer`.

```kotlin
// realtime/RealtimeVoiceClient.kt (sketch)
class RealtimeVoiceClient(
    private val apiKey: String,
    private val httpClient: HttpClient,
) {
    suspend fun connect(): Flow<RealtimeEvent> = flow {
        httpClient.webSocket(
            urlString = OpenAIConfig.REALTIME_WS_URL,
            request = {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
                header("OpenAI-Beta", "realtime=v1")
            },
        ) {
            // emit RealtimeEvent.Connected
            // send session.update with REALTIME_INSTRUCTIONS + server VAD
            for (frame in incoming) {
                val event = parse(frame)              // sealed RealtimeEvent
                emit(event)
            }
        }
    }

    suspend fun sendAudio(pcm: ByteArray) { /* input_audio_buffer.append */ }
    suspend fun close() { /* graceful WS close */ }
}
```

Server VAD is enabled in the session config so OpenAI detects when the user stops speaking — no client-side voice-activity detection needed.

### Event model

`RealtimeEvent` is a sealed interface in `realtime/RealtimeEvents.kt`:

| Event | Meaning |
|---|---|
| `Connected` | Websocket opened |
| `SessionReady` | Server accepted the `session.update` config |
| `UserTranscript(text)` | Server-side transcription of the user's last utterance |
| `AssistantTranscriptDelta(text)` | Assistant text chunk (for the on-screen transcript) |
| `AssistantAudioChunk(pcm)` | Assistant audio chunk to play through `PcmAudioPlayer` |
| `AssistantDone` | End of the assistant's response |
| `Failure(message)` | Server error or websocket failure |
| `Disconnected` | Websocket closed |

`RealtimeVoiceViewModel` collects this flow on `viewModelScope`, mutates `RealtimeUiState`, and forwards `AssistantAudioChunk` payloads to `pcmAudioPlayer.playChunk(...)`. The status enum (`Idle / Connecting / Listening / AssistantSpeaking / Error`) drives the animated voice orb in `RealtimeVoiceScreen`.

### Realtime data flow

```
User taps "Start" on RealtimeVoiceScreen
        │
        ▼
RealtimeVoiceViewModel.start()
        │
        ├─ MicrophonePermission.ensureGranted()
        │
        ├─ RealtimeVoiceClient.connect()  ──── wss://api.openai.com/v1/realtime
        │      ▲                                  │
        │      │ AssistantAudioChunk              │ session.update
        │      │ AssistantTranscriptDelta         │ input_audio_buffer.append
        │      │ UserTranscript / Done / Failure  │
        │      └────────────────────────────────────────────────┐
        │                                                        │
        ├─ PcmAudioStream.start() ── Flow<ByteArray> ──── PCM16 24 kHz to WS ──┘
        │
        └─ Incoming AssistantAudioChunk → PcmAudioPlayer.playChunk(pcm)
```

When the user taps "Stop", the ViewModel calls `RealtimeVoiceClient.close()`, `PcmAudioStream.stop()`, and `PcmAudioPlayer.stop()` — all on `viewModelScope`, all idempotent.

## Build-time API key plumbing

`composeApp/build.gradle.kts` generates a small Kotlin file at build time:

```
composeApp/build/generated/buildconfig/commonMain/kotlin/com/xergioalex/kmpaivoicechat/config/BuildConfig.kt
```

```kotlin
package com.xergioalex.kmpaivoicechat.config

internal object BuildConfig {
    const val OPENAI_API_KEY: String = "<value-from-.env-or-env-var>"
}
```

The generator:

1. Reads `OPENAI_API_KEY` from `.env` (the `Properties` API), falling back to the `OPENAI_API_KEY` environment variable
2. Writes the file via a Gradle task (`generateBuildConfig`) wired into every Kotlin compilation
3. Adds the generated directory to `commonMain` srcDirs (`kotlin.srcDir(generatedConfigDir)`)

Every platform entry point reads `BuildConfig.OPENAI_API_KEY` from the same call site:

```kotlin
val container = AppContainer(
    chatService = OpenAIChatService(
        apiKey = BuildConfig.OPENAI_API_KEY,
        httpClient = createHttpClient(),
    ),
)
```

This keeps the key out of source control. It does **not** keep the key out of the shipped binary — see [Security](SECURITY.md).

## Compose Multiplatform integration

- `commonMain` declares `compose-runtime`, `compose-foundation`, `compose-material3`, `compose-ui`, `compose-components-resources`, `compose-uiToolingPreview`, `compose-materialIconsCore`, and the AndroidX Lifecycle Compose libraries — so the same composables compile for every target
- `compose.desktop.currentOs` is added in `jvmMain` for the desktop window APIs
- The `compose-uiTooling` debug dependency is Android-only (Layout Inspector / preview)
- The Compose Compiler plugin is applied via `libs.plugins.composeCompiler` (matched to the Kotlin version)

### Resources

Compose Multiplatform compiles `composeApp/src/commonMain/composeResources/` into a generated `kmpaivoicechat.composeapp.generated.resources.Res` object. Subfolder conventions:

- `drawable/` — vector and raster images, accessed via `Res.drawable.<name>`
- `values/strings.xml` — base locale strings, accessed via `Res.string.<name>` (qualifiers like `values-es/` add localized variants)
- `font/` — bundled fonts
- `files/` — arbitrary files (read with `Res.readBytes("files/foo.json")`)

Generated identifiers strip the file extension. For details see [I18N Guide](I18N_GUIDE.md).

### iOS framework bridge

The Kotlin/Native iOS targets emit a static framework named `ComposeApp`. The Xcode project links against it and the Swift side does:

```swift
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
}
```

`MainViewControllerKt` is the auto-generated Objective-C class corresponding to `MainViewController.kt` (Kotlin top-level functions in a file `Foo.kt` are exposed under `FooKt`). If you rename the file or the function, update the Swift call site.

### Web entry split

`jsMain` and `wasmJsMain` each carry their own `main.kt` and `index.html`. They share `commonMain` (and therefore the same `App` composable, the same `OpenAIChatService`, the same DTOs) but have no shared web-only intermediate source set. If you find yourself duplicating non-trivial code between the two, create a `webMain` source set manually via `applyDefaultHierarchyTemplate` overrides.

## Build configuration highlights

`composeApp/build.gradle.kts`:

- Targets enabled: `androidTarget()`, `iosArm64()`, `iosSimulatorArm64()`, `jvm()`, `js { browser() }`, `wasmJs { browser() }` — all with executables
- iOS framework name `ComposeApp`, `isStatic = true`
- Android: `compileSdk 36`, `minSdk 24`, `targetSdk 36`, Java 11; release build `isMinifyEnabled = false` (flip on for production — see [Performance](PERFORMANCE.md))
- Desktop: target formats `Dmg`, `Msi`, `Deb`; main class `com.xergioalex.kmpaivoicechat.MainKt`
- Adds `kotlinx-serialization` plugin for `@Serializable` codegen
- Generates `BuildConfig.kt` in `commonMain` from `.env` / env var

`gradle.properties`:

- `kotlin.code.style=official`
- `org.gradle.configuration-cache=true` and `org.gradle.caching=true` — fast builds, but be careful not to capture environment-dependent values in build logic
- `android.nonTransitiveRClass=true`, `android.useAndroidX=true`

`settings.gradle.kts`:

- `rootProject.name = "KMPAIVoiceChat"` (drives the generated resources package: `kmpaivoicechat.composeapp.generated.resources`)
- `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")` — reference modules as `projects.composeApp` instead of `project(":composeApp")`
- Foojay toolchain resolver for automatic JDK provisioning

## Mental model summary

1. **Shared by default.** New code goes in `commonMain`; you only descend into a platform source set when forced (entry-point, Ktor engine, `actual`, audio implementation).
2. **One UI tree.** The same `App(container)` composable runs on all five targets — there is no platform-specific UI graph. `ChatScreen` and `RealtimeVoiceScreen` both live in `commonMain`.
3. **Single version catalog.** All dependency versions live in `gradle/libs.versions.toml`; never inline a literal version string.
4. **Library before `expect`.** Use Ktor for HTTP and websockets, kotlinx-serialization for JSON, kotlinx-coroutines for async. `expect`/`actual` is the escape hatch for things no library covers.
5. **Plain interfaces for stateful platform integrations.** When `expect class` would force the constructor signature to leak `Context` (or other platform types) into `commonMain`, define an interface and inject the per-platform implementation through `AppContainer`. The voice subsystem is the canonical example — see [Voice subsystem](#voice-subsystem).
6. **Nullable `AppContainer` fields for optional features.** Voice / realtime fields default to `null`; UI checks for null before showing the matching button. Web is the canonical "text-only" build.
7. **The iOS framework name is load-bearing.** `ComposeApp` is referenced from Swift code in `iosApp/`; renaming requires updating both sides.
8. **The OpenAI key flows through `BuildConfig`.** Reading it anywhere else (manifest, runtime resource, hardcoded string) is wrong. The realtime websocket uses the same key — `RealtimeVoiceClient` reads `BuildConfig.OPENAI_API_KEY` at construction.
