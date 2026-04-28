# Technologies

A complete inventory of every tool, plugin, and library shipped with KMP AI Voice Chat, with **versions, role, and where it's wired**. Every version is pinned in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml) — change versions there, not in `build.gradle.kts`.

## Languages and runtimes

| Tool | Version | Role |
|---|---|---|
| Kotlin | **2.3.20** | Multiplatform language; compiles to JVM bytecode (Android, Desktop), Apple frameworks (iOS), JS, and Wasm |
| Java | **11** (source/target) | JVM bytecode level for Android and Desktop |
| JDK at build time | **21 (Temurin LTS)** | Required to run Gradle 8.14 / Kotlin 2.3.20 — Java 26 is too new |
| Gradle Wrapper | shipped (`./gradlew`) | Builds the project — pinned per-repo so you don't depend on a system Gradle install |
| Android NDK / SDK | compileSdk **36**, minSdk **24**, targetSdk **36** | Android platform target |
| iOS | `iosArm64` + `iosSimulatorArm64` | Real devices and Apple Silicon simulators |
| Web | `js { browser() }` + `wasmJs { browser() }` | Browser execution targets |

## Gradle plugins

All plugins are declared in `gradle/libs.versions.toml` and applied per module via `alias(libs.plugins.*)`.

| Plugin | Version | Purpose |
|---|---|---|
| `org.jetbrains.kotlin.multiplatform` | 2.3.20 | KMP target configuration (`androidTarget`, `iosArm64`, `jvm`, `js`, `wasmJs`) |
| `com.android.application` | 8.11.2 | Build the Android APK from `composeApp` |
| `com.android.library` | 8.11.2 | (Declared, not yet applied — useful when extracting submodules) |
| `org.jetbrains.compose` | 1.10.3 | Compose Multiplatform — runtime, foundation, material3, ui, resources |
| `org.jetbrains.kotlin.plugin.compose` | 2.3.20 | Compose Compiler plugin — version-matched to Kotlin |
| `org.jetbrains.kotlin.plugin.serialization` | 2.3.20 | `@Serializable` codegen for kotlinx-serialization |
| `org.jetbrains.compose.hot-reload` | 1.0.0 | Hot reload of composables on Desktop JVM |
| `org.gradle.toolchains.foojay-resolver-convention` | 1.0.0 | Auto-provisions a matching JDK for the toolchain |

## Compose Multiplatform stack

Wired in `commonMain.dependencies { ... }` (see `composeApp/build.gradle.kts`).

| Library | Version (`composeMultiplatform`) | Role |
|---|---|---|
| `compose-runtime` | 1.10.3 | Composition runtime, `@Composable`, state, recomposer |
| `compose-foundation` | 1.10.3 | Layout (`Row`, `Column`, `LazyColumn`), gesture, scroll |
| `compose-material3` | **1.10.0-alpha05** | Material 3 components (`Button`, `MaterialTheme`, `Scaffold`, `TextField`) — alpha because Material3 lags behind core Compose |
| `compose-ui` | 1.10.3 | Modifiers, drawing, semantics, low-level UI primitives |
| `compose-components-resources` | 1.10.3 | Generated `Res` for `composeResources/` |
| `compose-uiToolingPreview` | 1.10.3 | `@Preview` annotation surface — multiplatform safe |
| `compose-materialIconsCore` | 1.7.3 | Core Material icons used in the chat UI |
| `compose-uiTooling` (debug, Android-only) | 1.10.3 | Layout inspector / preview rendering inside Android Studio |

> Material 3 is on an `alpha` channel because the multiplatform port follows the AndroidX Material 3 release cadence with a slight delay. Treat alpha versions like any other dependency — pin and review release notes before bumping.

## AndroidX Lifecycle (multiplatform)

| Library | Version (`androidx-lifecycle`) | Role |
|---|---|---|
| `androidx-lifecycle-viewmodel-compose` | 2.10.0 | `ViewModel` + `viewModel()` available across all KMP targets — used by `ChatViewModel` |
| `androidx-lifecycle-runtime-compose` | 2.10.0 | `collectAsStateWithLifecycle()` and lifecycle-aware Compose helpers |

These are the **multiplatform** ports published by JetBrains under `org.jetbrains.androidx.lifecycle` — not the Android-only AndroidX artifacts. The same `ViewModel` works on iOS, Desktop, and Web.

## Networking — Ktor

Ktor is the multiplatform HTTP client used by `OpenAIChatService` (text chat), `OpenAITranscriptionService` (voice messages), and `RealtimeVoiceClient` (realtime websocket). The core is wired in `commonMain`; each platform brings its own engine.

| Library | Version (`ktor`) | Source set | Role |
|---|---|---|---|
| `ktor-client-core` | 3.3.1 | `commonMain` | Multiplatform `HttpClient`, request building, suspend semantics |
| `ktor-client-content-negotiation` | 3.3.1 | `commonMain` | Pluggable response/request body codecs |
| `ktor-serialization-kotlinx-json` | 3.3.1 | `commonMain` | JSON codec via kotlinx-serialization |
| `ktor-client-logging` | 3.3.1 | `commonMain` | HTTP request/response logging (configurable level) |
| `ktor-client-websockets` | 3.3.1 | `commonMain` | Multiplatform websocket support — installed by `HttpClientFactory.createHttpClient()` and consumed by `RealtimeVoiceClient` for `wss://api.openai.com/v1/realtime` |
| `ktor-client-okhttp` | 3.3.1 | `androidMain` | Android engine (and the canonical JVM engine) |
| `ktor-client-darwin` | 3.3.1 | `iosMain` | iOS engine on top of `NSURLSession` |
| `ktor-client-cio` | 3.3.1 | `jvmMain` | Pure-Kotlin coroutine-based engine for Desktop |
| `ktor-client-js` | 3.3.1 | `jsMain` + `wasmJsMain` | Browser engine (uses `fetch`) — note CORS limitation, see [Security](SECURITY.md) |

`HttpClientFactory.createHttpClient()` lives in `commonMain`. Ktor resolves the right engine at runtime from whichever artifact is on the classpath for the current target.

### OpenAI endpoints in use

| Endpoint | Purpose | Service / client |
|---|---|---|
| `POST /v1/responses` | Text chat completion | `chat/OpenAIChatService` |
| `POST /v1/audio/transcriptions` | Voice-message transcription (model `gpt-4o-mini-transcribe`) | `chat/OpenAITranscriptionService` |
| `wss://api.openai.com/v1/realtime?model=gpt-4o-realtime-preview` | Realtime voice session (header `OpenAI-Beta: realtime=v1`) | `realtime/RealtimeVoiceClient` |

Endpoint URLs and model IDs live in `chat/OpenAIConfig.kt`.

## Serialization

| Library | Version (`kotlinx-serialization`) | Role |
|---|---|---|
| `kotlinx-serialization-json` | 1.9.0 | `@Serializable` JSON encode/decode for the OpenAI Responses API DTOs (`OpenAIModels.kt`) |

The Kotlin Serialization Gradle plugin (`org.jetbrains.kotlin.plugin.serialization`) is applied to enable codegen.

## Coroutines

| Library | Version (`kotlinx-coroutines`) | Where | Role |
|---|---|---|---|
| `kotlinx-coroutines-core` | 1.10.2 | `commonMain` | `CoroutineScope`, `StateFlow`, `viewModelScope` plumbing |
| `kotlinx-coroutines-swing` | 1.10.2 | `jvmMain` | Provides `Dispatchers.Main` backed by Swing's EDT for the Desktop window |
| `kotlinx-coroutines-test` | 1.10.2 | `commonTest` | `runTest` for `ChatViewModelTest` and other coroutine-using tests |

## Activity (Android-only)

| Library | Version | Role |
|---|---|---|
| `androidx-activity-compose` | 1.13.0 | `setContent { }`, `enableEdgeToEdge()`, integration with `ComponentActivity` |
| `androidx-core-ktx` | 1.18.0 | Kotlin extensions used by `AndroidMicrophonePermission` and other Android-only audio code in `androidMain` |

## Testing

| Library | Version | Role |
|---|---|---|
| `kotlin-test` | matches Kotlin (2.3.20) | Multiplatform `@Test`, `assertEquals`, etc. — works in `commonTest` |
| `kotlinx-coroutines-test` | 1.10.2 | `runTest` + virtual time for coroutine tests |
| `kotlin-test-junit` | matches Kotlin | JUnit 4 backend used implicitly on JVM/Android targets when running `commonTest` |
| `junit` | 4.13.2 | Underlying assertion runner on JVM targets (declared but not actively wired into a source set yet) |

> When you adopt more testing dependencies (Turbine, Truth, MockK, Compose UI test, Roborazzi, etc.) put them in the catalog and document them here.

## Tooling versions referenced (declared, not used)

These are present in `libs.versions.toml` for convenience when you start adding Android-specific test infrastructure. They are **not** wired into any source set yet:

- `androidx-appcompat` 1.7.1
- `androidx-testExt` 1.3.0 (`androidx-testExt-junit`)
- `androidx-espresso` 3.7.0 (`androidx-espresso-core`)

(`androidx-core-ktx` was previously in this list — it is now wired into `androidMain.dependencies`.)

## Build / Gradle settings

`gradle.properties`:

- `kotlin.code.style=official` — IDE-driven Kotlin formatting; **don't** check in code that violates this
- `kotlin.daemon.jvmargs=-Xmx3072M` — Kotlin compiler heap
- `org.gradle.jvmargs=-Xmx4096M -Dfile.encoding=UTF-8` — Gradle daemon heap
- `org.gradle.configuration-cache=true` — re-use the configured task graph between invocations (large speedup; be careful with build logic that captures environment variables)
- `org.gradle.caching=true` — task output caching
- `android.nonTransitiveRClass=true` — smaller R classes, faster Android builds
- `android.useAndroidX=true` — required for any modern Android dependency

`settings.gradle.kts`:

- `rootProject.name = "KMPAIVoiceChat"`
- `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")` — refer to modules as `projects.composeApp`
- Foojay toolchain resolver for automatic JDK download

## What this app does **not** ship

Deliberately omitted in v1:

- **Persistence** — conversation lives in memory. Add SQLDelight (Android/iOS/JVM), DataStore, or `localStorage` (web) when persistence is required
- **Logging library** — `println` and Ktor's `Logging` plugin are enough for a demo. Adopt Napier or Kermit when you need structured logging
- **DI framework** — `AppContainer` is wired by hand; adopt Koin or Kotlin-Inject if it grows
- **Lint / formatter** — no ktlint or detekt. Add either to enforce style — see [Standards](STANDARDS.md)
- **CI** — no GitHub Actions / Bitrise / Codemagic configs. Add per your hosting choice
- **Crash reporting** — no Sentry / Crashlytics
- **Streaming for the OpenAI Responses API** — v1 is a single non-streamed POST. The `/v1/responses` endpoint supports `stream: true` (SSE). See [README → Next steps](../README.md#next-steps)
- **iOS realtime audio** — `IosPcmAudioStream` and `IosPcmAudioPlayer` are stubs. Implementation will need `AVAudioEngine`. See [App Overview → What's next](APP_OVERVIEW.md#whats-next)
- **Browser voice** — the web targets ship with stubs that throw friendly errors. Implementation needs `MediaRecorder` (transcription) and `AudioContext` + `AudioWorkletNode` (realtime)
- **Backend proxy** — the demo calls OpenAI directly (HTTP **and** websocket). Production must add a server-side intermediary. See [Security](SECURITY.md)

When you add any of the above, **document the choice** in this file and link to the relevant guide.

## Upgrading

1. Edit only `gradle/libs.versions.toml` — never inline a version string in `build.gradle.kts`
2. Bump one library at a time when possible; multi-bumps mask which dependency broke a build
3. Compose Multiplatform and the Compose Compiler plugin (`org.jetbrains.kotlin.plugin.compose`) are tied to Kotlin version — read the [Compose Multiplatform compatibility table](https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-compatibility-and-versioning.html) before bumping Kotlin
4. Ktor major bumps occasionally rename engine artifacts (e.g., a dedicated Wasm engine). Check the [Ktor release notes](https://ktor.io/changelog/) before bumping
5. After bumping, run `./gradlew :composeApp:assemble :composeApp:allTests` and smoke-test each platform's run task
6. Use the `/bump-deps` skill (see [.claude/README.md](../.claude/README.md)) for a structured workflow
