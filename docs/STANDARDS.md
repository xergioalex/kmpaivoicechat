# Standards

Canonical coding rules for KMP AI Voice Chat. Every contributor (human or agent) must follow these. The IDE's Kotlin formatter (`kotlin.code.style=official`) handles most details — these standards cover the things the formatter cannot decide for you.

## Language

- **English only** for code, identifiers, comments, KDoc, commit messages, branch names, and PR descriptions
- User-visible strings live in `commonMain/composeResources/values*/strings.xml` and are read with `stringResource(Res.string.*)` — see [I18N Guide](I18N_GUIDE.md)

## Naming

| Element | Convention | Example |
|---|---|---|
| Package | `lowercase.dotted` | `com.xergioalex.kmpaivoicechat.chat` |
| File | Matches main declaration, `PascalCase.kt` | `ChatViewModel.kt` |
| Platform `actual` file | `Foo.<platform>.kt` | `Platform.android.kt` |
| Class / interface / object | `PascalCase` | `OpenAIChatService` |
| Composable function | `PascalCase` (treat like a class) | `ChatScreen()` |
| Top-level function (non-composable) | `camelCase` | `createHttpClient()` |
| Constant (compile-time) | `SCREAMING_SNAKE_CASE` | `const val OPENAI_MODEL = "gpt-4.1-mini"` |
| Test method | `camelCase` describing behavior, no backticks unless the test runner is JVM-only | `parsesAssistantOutputText` |

When the test target is JVM/Android only, backtick-style names are fine: `` `returns empty list when no tasks` ``. Avoid them in `commonTest` because some Kotlin/Native and Wasm runners reject backticked identifiers.

## Package layout

Single root package: `com.xergioalex.kmpaivoicechat`. Subpackages by **feature**, not by layer:

```
com.xergioalex.kmpaivoicechat
├── chat/                  # Text chat + voice-message hooks
│   ├── ChatRole.kt
│   ├── ChatMessage.kt
│   ├── ChatUiState.kt
│   ├── ChatViewModel.kt
│   ├── HttpClientFactory.kt
│   ├── OpenAIChatService.kt
│   ├── OpenAITranscriptionService.kt
│   ├── OpenAIConfig.kt
│   └── OpenAIModels.kt
├── realtime/              # Realtime voice (websocket)
│   ├── RealtimeEvents.kt
│   ├── RealtimeVoiceClient.kt
│   └── RealtimeVoiceViewModel.kt
├── voice/                 # Audio capture / playback / permission contracts
│   ├── AudioRecorder.kt           (interface)
│   ├── PcmAudioStream.kt          (interface)
│   ├── PcmAudioPlayer.kt          (interface)
│   ├── MicrophonePermission.kt    (interface + AlwaysGrantedMicrophonePermission)
│   ├── RecordedAudio.kt
│   ├── WavWriter.kt
│   └── Base64Audio.kt
├── ui/                    # Composables and theme
│   ├── ChatScreen.kt
│   ├── ChatBubble.kt
│   ├── RealtimeVoiceScreen.kt
│   └── theme/AppTheme.kt
└── config/                # BuildConfig.kt (generated at build time)
```

Avoid generic top-level buckets like `models/`, `utils/`, `viewmodels/` — they rot fast.

## expect/actual

1. **`expect` declarations live in `commonMain` only.** Never declare `expect` in a platform source set.
2. **Provide an `actual` for every active target.** A missing `actual` only fails the build for that target — easy to miss until release.
3. **Filename:** `Foo.<platform>.kt` for the file containing the `actual` (e.g., `Clock.android.kt`). The `platform` token matches the source set: `android`, `ios`, `jvm`, `js`, `wasmJs`.
4. **Smallest possible surface.** Prefer `expect fun nowMillis(): Long` over `expect class Clock { ... }` with five methods. Each `expect` is a maintenance tax × number of targets.
5. **Prefer multiplatform libraries over hand-rolled `expect`.** Need a clock? Use `kotlinx-datetime`. Need a network client? Use **Ktor** (this app's canonical example — see `chat/HttpClientFactory.kt`). Need IO? Use `okio` or `kotlinx-io`. Custom `expect`/`actual` is a last resort.
6. **Never declare `actual` in `commonMain`.** That's a Kotlin compiler error and confuses tools.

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

## Audio classes (plain interfaces, not `expect`/`actual`)

The voice subsystem (`voice/AudioRecorder`, `voice/PcmAudioStream`, `voice/PcmAudioPlayer`, `voice/MicrophonePermission`) is the **exception** to "use `expect`/`actual` for platform integrations". These are plain Kotlin interfaces in `commonMain/voice/` with per-platform concrete classes wired through `AppContainer`.

**Why:** Android's implementations need a `Context` in their constructor (for `AudioRecord` and `AudioTrack`). With `expect class`, the constructor signature must match across every target — and `Context` doesn't exist in `commonMain`. Hand-rolling `expect fun createAudioRecorder(...): AudioRecorder` would still leak the per-platform parameter shape into `commonMain`. The interface approach lets each platform construct its concrete class with whatever parameters it needs, then inject the resulting `AudioRecorder` into `AppContainer`. The `commonMain` consumer (`ChatViewModel`, `RealtimeVoiceViewModel`) only ever sees the interface.

```kotlin
// commonMain/voice/AudioRecorder.kt
interface AudioRecorder {
    suspend fun start()
    suspend fun stop(): RecordedAudio
    fun cancel()
}
```

```kotlin
// androidMain/voice/AndroidAudioRecorder.kt
class AndroidAudioRecorder(private val context: Context) : AudioRecorder {
    // Uses android.media.AudioRecord (PCM16 16 kHz) → WavWriter → RecordedAudio
}
```

```kotlin
// AppContainer.kt — every voice / realtime field is nullable so a text-only build still works
data class AppContainer(
    val chatService: OpenAIChatService,
    val transcriptionService: OpenAITranscriptionService? = null,
    val audioRecorder: AudioRecorder? = null,
    val microphonePermission: MicrophonePermission? = null,
    val pcmAudioStream: PcmAudioStream? = null,
    val pcmAudioPlayer: PcmAudioPlayer? = null,
    val realtimeClient: RealtimeVoiceClient? = null,
)
```

Use this pattern when:

- The platform implementation requires constructor parameters that don't exist in `commonMain` (`Context`, `UIWindow`, etc.)
- The feature is optional — some targets can ship without it (the Web target ships without voice; nullable `AppContainer` fields keep that build legal)

Do **not** use this pattern as a way to dodge `expect`/`actual` for things that fit cleanly into a fixed signature — `expect fun getPlatform(): Platform` is still the right shape for `Platform.kt`.

See [Architecture → Voice subsystem](ARCHITECTURE.md#voice-subsystem) for the full data flow.

## cinterop tips (Kotlin/Native)

When you reach into Apple frameworks from `iosMain`, the Kotlin/Native cinterop layer occasionally exposes parameters in shapes that don't match the ObjC documentation. Two rules that have already bitten this codebase:

1. **`value` is an extension property — import it explicitly.** `kotlinx.cinterop.CPointed` subtypes (`IntVar`, `LongVar`, `BooleanVar`, …) get their `.value` accessor through `kotlinx.cinterop.value`. If you forget the import you'll see `Unresolved reference: value` even though the IDE auto-completes it.

2. **Reinterpret opaque `*Var` pointers when the binding is too tight.** The K/N 2.3.20 binding for `AVAudioConverter.convertToBuffer:error:withInputFromBlock:` exposes the callback's `outStatus` as `CPointer<AVAudioConverterInputStatusVar>?`, and `AVAudioConverterInputStatusVar` is opaque (no `.value` member). Reinterpret as `LongVar` and write the raw enum value:

   ```kotlin
   import kotlinx.cinterop.LongVar
   import kotlinx.cinterop.value     // value is an EXTENSION property — must be imported explicitly
   import kotlinx.cinterop.reinterpret

   val statusPtr = status?.reinterpret<LongVar>()
   statusPtr?.pointed?.let { it.value = AVAudioConverterInputStatus_HaveData.toLong() }
   ```

   The same pattern applies whenever a `*Var` type is opaque: reinterpret to the underlying primitive `Var` (`LongVar`, `IntVar`, …) and write the raw enum.

`AVAudioEngine` callbacks generally need `@OptIn(ExperimentalForeignApi::class)` — keep that opt-in scoped to the file or the function, not at the module level.

## Composables

1. **Stateless when possible.** A composable that takes data and callbacks recomposes predictably and is testable without a host.
2. **Hoist state.** Put `mutableStateOf`/`StateFlow` in a `ViewModel` (or higher up the call tree) and pass values down.
3. **Stable parameters.** Prefer `data class`/`@Immutable` types for parameters so Compose can skip recomposition.
4. **`Modifier` first.** Composables that render UI accept `modifier: Modifier = Modifier` as their **first non-required parameter** so callers can inject layout constraints.
5. **No business logic in composables.** Compute in a `ViewModel` or a pure function; the composable only describes UI.
6. **`@Composable` previews** annotate with `@Preview` from `androidx.compose.ui.tooling.preview` — multiplatform safe.

```kotlin
@Composable
fun ChatBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    // ... no fetching, no IO, no side effects beyond LaunchedEffect when needed
}
```

## Modifiers

- Order matters. Apply `padding` before `background` to avoid coloring the padding; apply `clip` before `background` so the background respects the clip.
- Prefer `start`/`end` over `left`/`right` to support RTL.
- Use `Modifier.testTag("foo")` for UI tests; namespace tags with the screen (`chat:send-button`).

## State and side effects

- **Prefer `StateFlow`** in ViewModels for screen state; collect with `collectAsStateWithLifecycle()` from `androidx.lifecycle:lifecycle-runtime-compose`.
- **Use `LaunchedEffect`** for one-shot or key-driven side effects.
- **Use `DisposableEffect`** when subscribing to a resource that must be released.
- **Never** call suspending functions directly from a composable body — they only run inside `LaunchedEffect` / `rememberCoroutineScope`.

## Imports

`kotlin.code.style=official` is alphabetical with no manual grouping and no wildcards. Let the IDE do it. Do **not** insert blank lines between import groups.

```kotlin
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.xergioalex.kmpaivoicechat.ui.theme.AppTheme
```

If your IDE reformats imports differently, your IDE has the wrong style — set "Code Style: Kotlin → Set from… → Kotlin style guide".

## Visibility

- Default to `internal` for module-internal helpers — keeps the public API surface small
- `private` for helpers used only in the same file
- `public` (the default) only for things that need to be called from another module or from `iosApp/`

## Null safety

- Avoid `!!` outside of test code. If you need it, leave a comment explaining the invariant.
- Prefer `?.let { }`, `?:`, and `requireNotNull(value) { "context" }` over `!!`.
- Use `Result<T>` (or a sealed class) to represent failures from network/IO instead of throwing through `commonMain`.

## Coroutines

- Use `viewModelScope` (from `lifecycle-viewmodel-compose`) for screen-scoped work.
- Don't write `GlobalScope.launch` — it leaks state and ignores cancellation.
- Prefer `withContext(Dispatchers.Default)` for CPU work, `Dispatchers.IO` (JVM/Android) or `Dispatchers.Default` (everywhere else) for blocking IO.

## Resources

- Shared images / strings / fonts go in `composeApp/src/commonMain/composeResources/`
- Per-platform Android resources live under `composeApp/src/androidMain/res/` and are reserved for things that can only be Android resources (launcher icon, themes, manifest references)
- iOS-only assets belong in `iosApp/iosApp/Assets.xcassets/`

## Versions and dependencies

1. Edit only `gradle/libs.versions.toml`
2. Reference dependencies via the typesafe accessor: `implementation(libs.compose.material3)`
3. Reference plugins via `alias(libs.plugins.composeMultiplatform)`
4. Group related libraries under a shared version when they release together (e.g., the `composeMultiplatform` and `androidx-lifecycle` versions)

## Comments

- **Don't comment what the code does** — the code already says that
- **Do comment why** when the reason is non-obvious: a constraint, a workaround, a deliberate API choice
- KDoc (`/** ... */`) for public APIs that other contributors will call
- TODOs: `// TODO(<owner>): <action>` — never bare `// TODO`

## Logging

The starter doesn't ship a multiplatform logger. Use `println` while bootstrapping. Once you adopt a logger (Napier, Kermit), update [Technologies](TECHNOLOGIES.md) and replace `println` calls in one PR.

## Tests

See [Testing Guide](TESTING_GUIDE.md). Standards summary:

- Tests in `commonTest` use `kotlin.test` (and `kotlinx-coroutines-test` for suspending code)
- Test class name = production class name + `Test` (`ChatViewModel` → `ChatViewModelTest`)
- One behavior per test method
- Arrange / Act / Assert structure with blank lines separating sections

## Build hygiene

- Don't commit `local.properties`, `.env`, `*.iml`, `xcuserdata/`, `.idea/`, or `.gradle/`
- Don't add a dependency that resolves only on one target unless it's wired into the matching platform source set
- Don't disable lint or warnings to silence a problem — fix the root cause
- Don't use `-PskipKotlinNativeBuild` or similar tricks unless the corresponding doc page explains why
