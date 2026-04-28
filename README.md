# KMP AI Voice Chat

KMP AI Voice Chat is a Kotlin Multiplatform + Compose Multiplatform demo app that pairs OpenAI's text, transcription, and Realtime APIs into a single ChatGPT-like assistant experience — typing, voice messages, or live spoken conversation, all from one shared codebase. The app runs on Android, iOS, Desktop, and Web (text only on the browser).

**This MVP calls OpenAI directly from the client for demo purposes only.** A production version should use a backend proxy to keep the API key secure. See [Security warning](#security-warning) below and [`docs/SECURITY.md`](docs/SECURITY.md) for the full guidance.

![KMP AI Voice Chat running on the Android emulator alongside the source tree in Android Studio. The chat UI shows the empty-state prompt, a text composer with the microphone button, and the realtime voice action in the top bar.](assets/android_studio_setup.png)

## Features

- **Text chat** — message bubbles for user and assistant turns, an input field, and a send button. Calls `POST https://api.openai.com/v1/responses` via Ktor.
- **🎤 Voice messages** — push-to-talk mic button records a clip, uploads it to `POST /v1/audio/transcriptions` (`gpt-4o-mini-transcribe`), then routes the transcript through the same chat flow so the assistant replies as a regular bubble.
- **🎙 Realtime voice chat** — a button in the top bar opens a dedicated screen that connects to `wss://api.openai.com/v1/realtime`, streams microphone PCM16 24 kHz audio, and plays back the assistant's audio deltas live with server-side voice activity detection.
- **Loading / recording / transcribing / error states** — surfaced through `ChatUiState` and `RealtimeUiState`, rendered in Compose with an animated voice orb and a recording bar.
- **API key plumbing** — read from a project-root `.env` file (or the `OPENAI_API_KEY` environment variable) at build time and baked into a generated `BuildConfig.kt`.
- **i18n** — English + Spanish via Compose Multiplatform resources; locale follows the system.
- **Material 3 theming** — shared `AppTheme` works on every target with light/dark color schemes.
- **No persistence in v1** — conversations live in the `ChatViewModel` / `RealtimeVoiceViewModel` only; restarting the app clears them.

### Voice support matrix

| Feature | Android | iOS | Desktop | Web (JS / Wasm) |
|---|---|---|---|---|
| Text chat | ✅ | ✅ | ✅ | Compiles, blocked by CORS |
| Voice messages (transcription) | ✅ | ✅ (AAC m4a) | ✅ (PCM → WAV) | Stub |
| Realtime voice chat | ✅ | ✅ (AVAudioEngine) | ✅ | Stub |

> **Want the full story** — source-set layout, OpenAI request/event shapes, voice subsystem design, and which KMP patterns each piece exercises? Read **[`docs/APP_OVERVIEW.md`](docs/APP_OVERVIEW.md)** and **[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)**.

## Architecture at a glance

```
commonMain   ui/ ── ChatScreen          RealtimeVoiceScreen
                       │                        │
                       ▼                        ▼
                 ChatViewModel          RealtimeVoiceViewModel
                       │                        │
                       ▼                        ▼
        ┌──────────────────────────┐  ┌────────────────────────┐
        │ OpenAIChatService        │  │ RealtimeVoiceClient    │
        │ OpenAITranscriptionSvc   │  │ (Ktor WebSockets)      │
        └──────────────────────────┘  └────────────────────────┘
                       ▲                        ▲
                       │            voice/      │
                       │  AudioRecorder · PcmAudioStream · PcmAudioPlayer · MicrophonePermission
                       │  (interfaces in commonMain, concrete classes per platform)
                       │
   androidMain (OkHttp + AudioRecord/AudioTrack)
   iosMain     (Darwin + AVAudioRecorder for messages,
                AVAudioEngine + AVAudioConverter + AVAudioPlayerNode for realtime)
   jvmMain     (CIO + javax.sound.sampled)
   jsMain & wasmJsMain (JS engine; voice stubs)
```

- All UI, both `ViewModel`s, every OpenAI service, and the DTOs in `chat/OpenAIModels.kt` + `realtime/RealtimeEvents.kt` live in `commonMain` — no per-platform clones.
- The Ktor `HttpClient` is created in `commonMain` via `HttpClientFactory.createHttpClient()` with `ContentNegotiation` + `WebSockets` installed. Per-target engines are wired through `*Main.dependencies`; Ktor resolves the engine automatically at runtime.
- Audio capture/playback uses plain Kotlin **interfaces** in `commonMain` (`voice/`); each platform implements them with native APIs. We chose interfaces over `expect class` because Android needs a `Context` in the constructor.
- The `AppContainer` is built at each platform's entry point with `BuildConfig.OPENAI_API_KEY`, `createHttpClient()`, and the platform-specific audio classes, then handed to `App(container)`.

See [App Overview](docs/APP_OVERVIEW.md) and [Architecture](docs/ARCHITECTURE.md) for the long version.

## Tech stack

| What | Version | Why |
|---|---|---|
| **Kotlin Multiplatform** | 2.3.20 | Shared language across all targets |
| **Compose Multiplatform** | 1.10.3 | Shared declarative UI on every target |
| **Material 3** | 1.10.0-alpha05 | Design system, theming, chat bubbles |
| **AndroidX Lifecycle (KMP)** | 2.10.0 | `ViewModel` + `viewModelScope` in `commonMain` |
| **Ktor** | 3.3.1 | Multiplatform HTTP client (core + content-negotiation + json + logging + **websockets** for the Realtime API) |
| **kotlinx-serialization** | 1.9.0 | JSON for the OpenAI Responses API DTOs |
| **kotlinx-coroutines** | 1.10.2 | Core + Swing dispatcher (Desktop) + `coroutines-test` (commonTest) |
| **Compose Hot Reload** | 1.0.0 | Live reload while iterating on Desktop |

Full catalog with rationale: [`docs/TECHNOLOGIES.md`](docs/TECHNOLOGIES.md).

## Configure `OPENAI_API_KEY`

The app reads the OpenAI key at build time and bakes it into a generated `BuildConfig.kt`. The key is **never** hardcoded in source and **never** committed.

1. Copy the template at the project root:

   ```bash
   cp .env.example .env
   ```

2. Edit `.env` and set:

   ```env
   OPENAI_API_KEY=sk-your-real-key
   ```

3. Rebuild — the value lands in `composeApp/build/generated/buildconfig/commonMain/kotlin/com/xergioalex/kmpaivoicechat/config/BuildConfig.kt` and is read by every target's entry point.

`.env` is git-ignored (see `.gitignore`); only `.env.example` is committed. For CI, set the `OPENAI_API_KEY` environment variable instead — `composeApp/build.gradle.kts` falls back to it when `.env` is absent or doesn't define the key.

> **Reminder:** even with this plumbing, the key is still embedded in the shipped binary. Treat it as demo-only. See [Security warning](#security-warning).

## How to run

> Use **Java 21** for Gradle. The bundled Kotlin compiler in Gradle 8.14 doesn't yet handle newer JDKs. On macOS:
> ```bash
> export JAVA_HOME="/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"
> ```
> When you run from Android Studio's Run config, the IDE supplies its own JDK and you don't need this export.

```bash
# Desktop (with Compose Hot Reload — fastest UI loop)
./gradlew :composeApp:run

# Android (needs an emulator/device booted; uses ktor-client-okhttp)
./gradlew :composeApp:installDebug

# iOS — open in Xcode and ⌘R (uses ktor-client-darwin)
open iosApp/iosApp.xcodeproj

# Web (Wasm — preferred). Compiles and renders, but the OpenAI call will fail (CORS).
./gradlew :composeApp:wasmJsBrowserDevelopmentRun

# Web (JS — legacy fallback). Same CORS limitation.
./gradlew :composeApp:jsBrowserDevelopmentRun
```

Full command reference: [`docs/DEVELOPMENT_COMMANDS.md`](docs/DEVELOPMENT_COMMANDS.md).

### First time you tap the mic

The first push-to-talk recording or realtime session triggers the OS microphone prompt:

- **Android** — system dialog from `ActivityResultContracts.RequestPermission` (declared via `RECORD_AUDIO` in the manifest). If you tap "Don't allow" once, future taps are silently denied; re-grant from **Settings → Apps → KMP AI Voice Chat → Permissions → Microphone**.
- **iOS** — uses `NSMicrophoneUsageDescription` from `iosApp/iosApp/Info.plist`. Re-grant from **Settings → Privacy & Security → Microphone**.
- **macOS Desktop** — the JVM inherits Terminal/IDE microphone access. The first time, macOS shows a system prompt for the parent app (Android Studio, IntelliJ, or Terminal); allow it and re-run.
- **iOS realtime** uses `AVAudioEngine` with an input tap + `AVAudioConverter` for PCM16 24 kHz conversion, and an `AVAudioPlayerNode` for low-latency playback. Same `NSMicrophoneUsageDescription` covers both voice messages and realtime.
- **Web** is text-only and even text is blocked by CORS — voice features are unsupported.

## Security warning

This demo calls the OpenAI API directly from the client app and uses a local development API key. **This is only acceptable for local demos and learning. Do not ship this approach to production.** For production, route OpenAI requests through a backend — Cloudflare Worker, Supabase Edge Function, Ktor server, Django API, or another trusted server-side component. **Never expose your OpenAI API key in a public client app.**

Anything embedded in a mobile/web app can be reverse-engineered out: an Android APK can be decompiled, an iOS framework inspected, the Wasm/JS bundle read line by line. The only correct production architecture is:

```
client app  →  your backend (holds the OpenAI key)  →  api.openai.com
```

See [`docs/SECURITY.md`](docs/SECURITY.md) for the full guidance, including proxy patterns and how to handle key rotation.

## Web limitations

The web targets (Wasm and JS) compile and render the chat UI exactly like the other platforms, but **direct calls to `https://api.openai.com` are blocked by the browser**:

- **CORS** — OpenAI does not send `Access-Control-Allow-Origin` for browser origins. The request is rejected before it leaves the browser.
- **Visible API key** — even if CORS were open, the key would be visible in browser dev tools (Network tab, source maps, Wasm strings).

Until you add a backend proxy, the chat will load on the web target but every send returns a network error. The other platforms (Android, iOS, Desktop) reach the API directly because OS-level HTTP clients aren't subject to browser CORS.

## Next steps

Improvements left as exercises (and the natural follow-ups when this stops being a demo):

- **Browser voice** — wire `MediaRecorder`/`AudioWorklet` for voice messages and `WebSocket` for realtime, behind a backend proxy (CORS + key safety)
- **Streaming text responses** — switch the Responses API call to `stream: true` and consume the SSE chunks; render tokens as they arrive
- **Persistence** — keep conversation history across launches (SQLDelight on Android/iOS/JVM, IndexedDB or `localStorage` on web)
- **Multiple conversations** — sidebar with a list of chats, each with its own message history
- **Markdown rendering** — render assistant replies with code blocks, lists, links (a multiplatform markdown renderer like `multiplatform-markdown-renderer`)
- **System prompt customization** — UI to edit the `instructions` field of the Responses API and Realtime sessions
- **Backend proxy** — the production fix; route every OpenAI request (including the realtime websocket) through your own server and remove the client-side key entirely
- **Tool calling** — wire the OpenAI tools/function-calling API and handle round-trips, including realtime function calls
- **Image input** — extend the Responses API call with multimodal image input

## Getting started (new to KMP?)

If this is your first Kotlin Multiplatform project on macOS, walk these in order:

1. [`docs/getting-started/ENVIRONMENT_SETUP.md`](docs/getting-started/ENVIRONMENT_SETUP.md) — install Android Studio, Xcode, the KMP plugin, and Java 21
2. [`docs/getting-started/RUNNING_THE_APP.md`](docs/getting-started/RUNNING_THE_APP.md) — run on Android (emulator + real device), iOS (simulator + real iPhone), Desktop, and Web
3. [`docs/getting-started/TROUBLESHOOTING.md`](docs/getting-started/TROUBLESHOOTING.md) — every issue we actually hit during setup, with fixes
4. [`docs/getting-started/FLUTTER_BONUS.md`](docs/getting-started/FLUTTER_BONUS.md) — optional Flutter setup + KMP-vs-Flutter comparison

## What's inside

- `composeApp/` — the only Gradle subproject. Shared UI, `ChatViewModel`, and `OpenAIChatService` in `commonMain`; per-platform Ktor engines and entry points in `androidMain` / `iosMain` / `jvmMain` / `jsMain` / `wasmJsMain`
- `iosApp/` — Xcode project that consumes the `ComposeApp` framework
- `gradle/libs.versions.toml` — single version catalog (every dependency pinned here)
- `.env.example` — committed template for the API key plumbing (copy to `.env`)
- `docs/` — full documentation set (see below)
- `.claude/` — Claude Code skills and agents tuned for KMP work
- `AGENTS.md` — single source of truth for AI assistants (Claude, Cursor, Codex, Gemini, Copilot)

## Documentation

| Topic | File |
|---|---|
| **App overview, features, architecture** | [`docs/APP_OVERVIEW.md`](docs/APP_OVERVIEW.md) |
| Getting started (macOS, from zero) | [`docs/getting-started/`](docs/getting-started/) |
| Architecture & source sets | [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) |
| Stack and versions | [`docs/TECHNOLOGIES.md`](docs/TECHNOLOGIES.md) |
| Coding standards | [`docs/STANDARDS.md`](docs/STANDARDS.md) |
| Gradle commands | [`docs/DEVELOPMENT_COMMANDS.md`](docs/DEVELOPMENT_COMMANDS.md) |
| Testing | [`docs/TESTING_GUIDE.md`](docs/TESTING_GUIDE.md) |
| Per-platform notes | [`docs/PLATFORMS.md`](docs/PLATFORMS.md) |
| Build & deploy | [`docs/BUILD_DEPLOY.md`](docs/BUILD_DEPLOY.md) |
| Internationalization | [`docs/I18N_GUIDE.md`](docs/I18N_GUIDE.md) |
| Performance | [`docs/PERFORMANCE.md`](docs/PERFORMANCE.md) |
| Accessibility | [`docs/ACCESSIBILITY.md`](docs/ACCESSIBILITY.md) |
| Security (READ FIRST for production) | [`docs/SECURITY.md`](docs/SECURITY.md) |
| Fork rebrand checklist | [`docs/FORK_CUSTOMIZATION.md`](docs/FORK_CUSTOMIZATION.md) |
| AI agent onboarding | [`docs/AI_AGENT_ONBOARDING.md`](docs/AI_AGENT_ONBOARDING.md) |

## Project history

Bootstrapped from [`xergioalex/kmpstarter`](https://github.com/xergioalex/kmpstarter), then pivoted from a Todo app demo to this OpenAI chat demo. Renameable identifiers from the upstream starter are flagged in source with `// FORK-RENAME:` comments — `grep -rn 'FORK-RENAME' .` to list them.

## License

Released under the [MIT License](LICENSE) — free to use, modify, and distribute.

## Credits

Bootstrapped from the JetBrains [Kotlin Multiplatform / Compose Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html) project wizard.
