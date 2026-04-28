# Platforms

Per-target reference: entry point, capabilities, gotchas. Read the section for the platform you're touching before writing platform-specific code.

## Summary

| Target | Source set | Entry point | Output | Min version | Ktor engine |
|---|---|---|---|---|---|
| Android | `androidMain` | `MainActivity.setContent { App(container) }` | APK / AAB | API 24 (Android 7.0) | `ktor-client-okhttp` |
| iOS | `iosMain` | `MainViewController()` (called from Swift) | Static framework `ComposeApp` | iOS 13 (Compose-MP minimum) | `ktor-client-darwin` |
| Desktop JVM | `jvmMain` | `application { Window { App(container) } }` | Dmg / Msi / Deb | Java 11 | `ktor-client-cio` |
| Web Wasm | `wasmJsMain` | `ComposeViewport { App(container) }` | Static bundle | Modern browsers (Wasm GC) | `ktor-client-js` |
| Web JS | `jsMain` | `ComposeViewport { App(container) }` | Static bundle | Older browsers (legacy) | `ktor-client-js` |

> **Web caveat:** the JS and Wasm targets compile and render the chat UI normally, but the OpenAI request fails at runtime because of CORS. See [Web (Wasm) → Gotchas](#web-wasm) and [Security → Web limitations](SECURITY.md).

### Voice support matrix

| Feature | Android | iOS | Desktop | Web (JS / Wasm) |
|---|---|---|---|---|
| Text chat | ✅ | ✅ | ✅ | Compiles, blocked by CORS |
| Voice messages (transcription) | ✅ (PCM → WAV) | ✅ (AAC m4a) | ✅ (PCM → WAV) | Stub |
| Realtime voice chat | ✅ | ✅ (AVAudioEngine) | ✅ | Stub |

The voice subsystem is implemented as plain interfaces in `commonMain/voice/` with per-platform concrete classes wired through `AppContainer`. See [Architecture → Voice subsystem](ARCHITECTURE.md#voice-subsystem) for the contract.

---

## Android

### Entry point

`composeApp/src/androidMain/kotlin/com/xergioalex/kmpaivoicechat/MainActivity.kt`:

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = AppContainer(
            chatService = OpenAIChatService(
                apiKey = BuildConfig.OPENAI_API_KEY,
                httpClient = createHttpClient(),
            ),
        )

        setContent { App(container) }
    }
}
```

### Manifest

`composeApp/src/androidMain/AndroidManifest.xml` declares:

- Application label `@string/app_name` (defined in `androidMain/res/values/strings.xml`)
- `MainActivity` with `android.intent.action.MAIN` / `android.intent.category.LAUNCHER`
- Theme: `@android:style/Theme.Material.Light.NoActionBar` (Compose draws its own UI; the system theme just sets the initial window background)
- `android:supportsRtl="true"` — keep this on
- `<uses-permission android:name="android.permission.INTERNET" />` — required for the OpenAI call
- `<uses-permission android:name="android.permission.RECORD_AUDIO" />` — required for voice messages and realtime voice chat
- `<uses-feature android:name="android.hardware.microphone" android:required="false" />` — declares optional hardware so the app still installs on devices without a mic

### Build configuration

In `composeApp/build.gradle.kts`:

- `applicationId` and `namespace`: `com.xergioalex.kmpaivoicechat`
- `compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`
- `versionCode = 1`, `versionName = "1.0"`
- `release { isMinifyEnabled = false }` — **change for production** (see [Performance](PERFORMANCE.md))
- Java 11 source/target

### Resources

Two pools:

- **Compose Multiplatform resources** in `commonMain/composeResources/` — preferred for anything shared (chat strings live here)
- **Android-only resources** in `androidMain/res/` — launcher icons (`mipmap-*`), the manifest label string, themes

### Capabilities

- All Android SDK APIs are reachable from `androidMain`
- For `Context`-dependent things in shared code, expose them via an `expect` and provide the `Context` from `MainActivity`
- ViewModels: use `androidx.lifecycle:lifecycle-viewmodel-compose` (already wired in `commonMain`) — `viewModel()` works the same as on iOS/Desktop/Web
- HTTP: `ktor-client-okhttp` is the engine. Ktor wraps OkHttp; you can attach interceptors / cert pinning via the engine config block (see [Security](SECURITY.md))

### Voice (Android)

| Concern | Implementation |
|---|---|
| Voice message capture | `voice/AndroidAudioRecorder` uses `android.media.AudioRecord` with PCM16 16 kHz mono; output written as a WAV file via `WavWriter` |
| Realtime mic stream | `voice/AndroidPcmAudioStream` opens an `AudioRecord` at PCM16 24 kHz mono and emits chunks as a `Flow<ByteArray>` |
| Realtime playback | `voice/AndroidPcmAudioPlayer` plays chunks with `android.media.AudioTrack` (PCM16 24 kHz mono) |
| Permission | `voice/AndroidMicrophonePermission` wraps `ActivityResultContracts.RequestPermission`. `MainActivity.onCreate` calls `microphonePermission.bind(this)` **before** `super.onCreate(...)` so the launcher is registered before the activity is in the `STARTED` state |
| Manifest | `<uses-permission android:name="android.permission.RECORD_AUDIO" />` and `<uses-feature android:name="android.hardware.microphone" android:required="false" />` |

### Gotchas

- `enableEdgeToEdge()` opts into drawing under system bars. Use `WindowInsets` modifiers (`safeContentPadding()` is used in `App.kt`) to avoid clipping content under the status bar / nav bar
- The system back button on Android invokes the default `onBackPressed()` — for in-app navigation you need an explicit back handler (`BackHandler` from `androidx.activity.compose`)
- `MainActivity` is a **single-activity** app; new screens are composables, not new activities
- Network on the main thread is forbidden; the chat call is `suspend` and runs in `viewModelScope`, so this isn't an issue in normal flow
- **Mic permission must be requested before the activity is `STARTED`** — `microphonePermission.bind(this)` belongs in `onCreate` *before* `super.onCreate`, otherwise `ActivityResultContracts` throws `LifecycleOwners must call register before they are STARTED`

---

## iOS

### Entry point

The Kotlin side exposes `MainViewController()` and lazily builds the `AppContainer`:

```kotlin
// iosMain/MainViewController.kt
private val container by lazy {
    AppContainer(
        chatService = OpenAIChatService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = createHttpClient(),
        ),
    )
}

fun MainViewController() = ComposeUIViewController { App(container) }
```

The Swift side consumes it:

```swift
// iosApp/iosApp/ContentView.swift
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View { ComposeView().ignoresSafeArea() }
}
```

```swift
// iosApp/iosApp/iOSApp.swift
@main
struct iOSApp: App {
    var body: some Scene { WindowGroup { ContentView() } }
}
```

### Framework

- Name: **`ComposeApp`** — load-bearing, hardcoded in Swift `import ComposeApp`
- Type: static (`isStatic = true` in `composeApp/build.gradle.kts`)
- Targets: `iosArm64` (devices) and `iosSimulatorArm64` (Apple Silicon simulators only)
- To support Intel simulators (rare today) add `iosX64()`

### Building

- Open `iosApp/iosApp.xcodeproj` in Xcode and ⌘R, or use the IDE's KMP run config
- Command-line link tasks: `:composeApp:linkDebugFrameworkIosSimulatorArm64`, `:composeApp:linkReleaseFrameworkIosArm64`
- The Xcode project's "Run Script" build phase invokes Gradle to produce the framework — don't disable it

### Info.plist and Xcode project metadata

- `iosApp/iosApp/Info.plist` enables `CADisableMinimumFrameDurationOnPhone` for 120Hz support on iPhone Pro models
- `iosApp/iosApp/Info.plist` declares `NSMicrophoneUsageDescription` — required because the app records audio for voice messages. Without it, iOS terminates the app on the first `AVAudioSession.requestRecordPermission` call
- Display name (`PRODUCT_NAME`) and bundle id are configured in `iosApp/Configuration/Config.xcconfig` (`PRODUCT_NAME=KMPAIVoiceChat`, bundle id pattern `com.xergioalex.kmpaivoicechat$(TEAM_ID)`)
- The Xcode product is `KMPAIVoiceChat.app`

### Capabilities

- Full UIKit + Foundation reachable from `iosMain`
- Use `@OptIn(ExperimentalForeignApi::class)` for low-level interop
- HTTP: `ktor-client-darwin` wraps `NSURLSession`. App Transport Security applies — keep it on (HTTPS-only)

### Voice (iOS)

| Concern | Implementation |
|---|---|
| Voice message capture | `voice/IosAudioRecorder` uses `AVAudioRecorder` to write AAC `.m4a`. Lower bitrate than the Android/Desktop WAV path; OpenAI's transcription endpoint accepts `.m4a` directly |
| Realtime mic stream | `voice/IosPcmAudioStream` installs an `AVAudioEngine.inputNode.installTapOnBus(...)` and runs every captured buffer through an `AVAudioConverter` to downsample whatever the input format is (typically 44.1 / 48 kHz Float32) to **PCM16 LE mono 24 kHz**. Each converted chunk is pushed through a `MutableSharedFlow<ByteArray>` (`BufferOverflow.DROP_OLDEST`, capacity 64) that `RealtimeVoiceClient` collects and base64-wraps into `input_audio_buffer.append` |
| Realtime playback | `voice/IosPcmAudioPlayer` uses `AVAudioEngine` + `AVAudioPlayerNode` with the same PCM16 LE mono 24 kHz format. Each `response.audio.delta` chunk arriving from the server is wrapped in an `AVAudioPCMBuffer` and `scheduleBuffer(...)` runs them back-to-back without gaps |
| Audio session | `voice/IosAudioSession` configures the shared `AVAudioSession` to `AVAudioSessionCategoryPlayAndRecord` and calls `setActive(true)` — required for full-duplex (record + playback at the same time) |
| Permission | `voice/IosMicrophonePermission` wraps `AVAudioSession.sharedInstance().requestRecordPermission(...)`. The same `NSMicrophoneUsageDescription` covers push-to-talk recording **and** the realtime session |
| Info.plist | `NSMicrophoneUsageDescription` is required — see above |

iOS reaches feature parity with Android and Desktop in v1: `MainViewController.kt` constructs `IosPcmAudioStream`, `IosPcmAudioPlayer`, and `RealtimeVoiceClient` eagerly and passes them all into `AppContainer` (no nullable fields), so the 🎙 button in the chat top bar appears on iOS too.

> **K/N cinterop tip — `AVAudioConverter` callback.** The Kotlin/Native 2.3.20 binding for `convertToBuffer:error:withInputFromBlock:` exposes the `outStatus` parameter as `CPointer<AVAudioConverterInputStatusVar>?`, and the `Var` type is opaque (no `.value` member). Reinterpret the pointer as `LongVar` and write the raw enum value:
>
> ```kotlin
> import kotlinx.cinterop.LongVar
> import kotlinx.cinterop.value     // value is an EXTENSION property — must be imported explicitly
> import kotlinx.cinterop.reinterpret
>
> val statusPtr = status?.reinterpret<LongVar>()
> statusPtr?.pointed?.let { it.value = AVAudioConverterInputStatus_HaveData.toLong() }
> ```
>
> See also [Standards → cinterop tips](STANDARDS.md#cinterop-tips-kotlinnative).

### Gotchas

- Kotlin top-level functions in file `Foo.kt` are exposed to ObjC/Swift as `FooKt.<name>` — renaming files breaks Swift call sites
- Static frameworks can collide with other static frameworks containing the same symbols. Prefer using only one Compose-MP framework per app
- The simulator target is **arm64** only — running on an Intel Mac requires adding `iosX64()`
- Compose-MP iOS framework startup is sensitive to whether the framework is static. Don't switch to dynamic without measuring
- **Missing `NSMicrophoneUsageDescription` crashes the app** the first time the user taps the mic button. Always check `iosApp/iosApp/Info.plist` after rebrand / resign

---

## Desktop (JVM)

### Entry point

```kotlin
// jvmMain/main.kt
fun main() {
    val container = AppContainer(
        chatService = OpenAIChatService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = createHttpClient(),
        ),
    )
    application {
        val state = rememberWindowState(size = DpSize(1100.dp, 720.dp))
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            title = "KMP AI Voice Chat",
        ) {
            App(container)
        }
    }
}
```

### Build configuration

In `composeApp/build.gradle.kts`:

```kotlin
compose.desktop {
    application {
        mainClass = "com.xergioalex.kmpaivoicechat.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.xergioalex.kmpaivoicechat"
            packageVersion = "1.0.0"
        }
    }
}
```

### Capabilities

- Full Java SE
- Compose Hot Reload is enabled — `:composeApp:run` reloads composables without restart
- Add JVM dependencies via `jvmMain.dependencies { implementation(...) }`
- `Dispatchers.Main` is provided by `kotlinx-coroutines-swing` (already wired)
- HTTP: `ktor-client-cio` is a pure-Kotlin coroutine-based engine — no JVM-only OkHttp transitive dependency

### Voice (Desktop)

| Concern | Implementation |
|---|---|
| Voice message capture | `voice/JvmAudioRecorder` opens a `javax.sound.sampled.TargetDataLine` at PCM16 16 kHz mono and writes a WAV file via `WavWriter` |
| Realtime mic stream | `voice/JvmPcmAudioStream` opens a separate `TargetDataLine` at PCM16 24 kHz mono and emits chunks |
| Realtime playback | `voice/JvmPcmAudioPlayer` plays chunks through a `SourceDataLine` (PCM16 24 kHz mono) |
| Permission | `AlwaysGrantedMicrophonePermission` — Desktop OSes don't gate mic access at the JVM level (the OS may still prompt on macOS the first time the JVM accesses the mic) |

> macOS prompts for microphone access on first use via the system dialog. Approve once; the grant survives subsequent launches. There is no per-app `Info.plist` for the desktop JVM build — the prompt is granted to the JVM binary running your app.

### Distribution

```bash
./gradlew :composeApp:packageDistributionForCurrentOS         # Debug installer
./gradlew :composeApp:packageReleaseDistributionForCurrentOS  # Optimized
```

Outputs land in `composeApp/build/compose/binaries/`. macOS produces `.dmg`, Windows `.msi`, Linux `.deb`. To produce installers for other OSes, run on that OS (cross-OS packaging is not supported by jpackage).

### Gotchas

- Desktop uses **Skia** (not AWT) for drawing; AWT components don't compose with Compose-MP nicely. If you embed AWT, expect rendering quirks
- Configuration cache + Compose Hot Reload have occasionally interacted oddly. If hot reload misbehaves, run `./gradlew --stop` and try again
- The macOS `.dmg` is unsigned by default — you'll need an Apple Developer ID for distribution outside dev machines
- The CIO engine doesn't auto-detect OS proxy settings the way OkHttp does; if your dev machine sits behind a corporate proxy, configure Ktor explicitly

---

## Web (Wasm)

### Entry point

```kotlin
// wasmJsMain/main.kt
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val container = AppContainer(
        chatService = OpenAIChatService(
            apiKey = BuildConfig.OPENAI_API_KEY,
            httpClient = createHttpClient(),
        ),
    )
    ComposeViewport { App(container) }
}
```

`wasmJsMain/resources/index.html` is the host page. It loads `composeApp.js` (the Wasm glue is wrapped in a JS shim).

### Building

```bash
./gradlew :composeApp:wasmJsBrowserDevelopmentRun     # http://localhost:8080
./gradlew :composeApp:wasmJsBrowserDistribution       # Production bundle
```

Output: `composeApp/build/dist/wasmJs/productionExecutable/`. Deploy this directory as a static site (Cloudflare Pages, Netlify, Vercel, S3 + CloudFront, GitHub Pages with the right base href).

### Capabilities

- Full Compose Multiplatform UI runs in the browser
- DOM access via `kotlinx.browser.window`, `document`
- Wasm GC is required — needs Chrome 119+, Firefox 120+, Safari 18.2+
- Bundle is significantly smaller and faster than the JS target
- HTTP: `ktor-client-js` uses `fetch`. Subject to **all** browser network rules: CORS, mixed-content, CSP

### Voice (Web)

| Concern | Implementation |
|---|---|
| Voice message capture | `voice/WebAudioRecorder` is a **stub** that throws `AudioRecorderException` with a friendly message |
| Realtime mic stream | `voice/WebPcmAudioStream` — same stub treatment |
| Realtime playback | `voice/WebPcmAudioPlayer` — same stub treatment |
| Permission | `AlwaysGrantedMicrophonePermission` (the recorder still throws — stub by design) |

The web `AppContainer` constructs a text-only build: `audioRecorder = null`, `realtimeClient = null`, etc. `ChatScreen` checks each field before showing the matching button, so the mic and "open realtime" affordances never appear on web. To enable browser voice, you'd implement these against `MediaRecorder` (transcription) and `AudioContext` + `ScriptProcessorNode` / `AudioWorkletNode` (realtime), then wire them in `jsMain/main.kt` and `wasmJsMain/main.kt`.

### Gotchas

- **CORS blocks `https://api.openai.com`.** OpenAI does not send `Access-Control-Allow-Origin` for browser origins, so the chat call fails in dev tools with a CORS error. Until you add a same-origin backend proxy, the web target's chat is non-functional. The UI still loads. See [Security → Web limitations](SECURITY.md)
- **API key is visible** in browser dev tools — even if CORS were open, embedding the key in a client-side bundle is unsafe. Production must proxy through a server
- Some libraries are JS-only or JVM-only — verify the dependency has a `wasmJs` artifact before adding it
- File downloads / clipboard / window APIs go through `kotlinx-browser` shims
- Set the `base href` correctly in `index.html` if hosting under a subpath
- Wasm errors print stack traces with mangled names — keep source maps enabled in dev

---

## Web (JS — fallback)

`jsMain/main.kt` mirrors the Wasm entry point: it builds the same `AppContainer` and calls `ComposeViewport { App(container) }`. `jsMain/resources/index.html` is its own host page; if you change one, change both (or extract a shared `webMain` source set).

### Building

```bash
./gradlew :composeApp:jsBrowserDevelopmentRun
./gradlew :composeApp:jsBrowserDistribution
```

### When to ship JS

Only when you need to support browsers without Wasm GC (older Safari, IE-era enterprise environments). The JS target is **slower** and **larger** than Wasm. Prefer Wasm and treat JS as a compatibility shim.

### Gotchas

- Same library compatibility caveat as Wasm — verify each dependency publishes a `js` artifact
- Same CORS / API-key-exposure caveats as Wasm — applies to every browser-based engine
- `console.log` is your friend; Compose-MP for JS doesn't have a fancy debugger
- The JS target's bundling pipeline is webpack-based; advanced customization goes in `composeApp/karma.config.d/` and `composeApp/webpack.config.d/`

---

## Choosing a target to add

If you discover you need a new target:

| Need | Add |
|---|---|
| Intel-Mac simulator support | `iosX64()` |
| Real-Mac native (not Catalyst) | `macosArm64()` + `macosX64()` |
| Apple TV | `tvosArm64()` + `tvosSimulatorArm64()` |
| watchOS | `watchosArm64()` + simulator variants |
| Linux native (CLI/embedded) | `linuxX64()` (Compose-MP support varies — check first) |

For each new target you'll need to:

1. Add it in `composeApp/build.gradle.kts`
2. Create the source set folder
3. Provide `actual`s for every existing `expect` (`getPlatform()` is the only one today)
4. Add the matching Ktor engine in the new source set's `dependencies` block
5. Document it here and in [Technologies](TECHNOLOGIES.md)
