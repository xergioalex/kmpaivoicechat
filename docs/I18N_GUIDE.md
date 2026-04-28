# Internationalization (i18n)

How to localize KMP AI Voice Chat. The app uses **Compose Multiplatform resources** — the same API works on every target, no per-platform string handling needed.

## Where strings live

```
composeApp/src/commonMain/composeResources/
├── values/
│   └── strings.xml           # Default (English) — required
├── values-es/
│   └── strings.xml           # Spanish translation — optional
└── values-<locale>/
    └── strings.xml           # Any number of locales
```

Locale qualifiers follow the standard [BCP-47](https://en.wikipedia.org/wiki/IETF_language_tag) tags: `values-es`, `values-fr`, `values-pt-rBR` (Portuguese, Brazil).

## Authoring a string

`composeApp/src/commonMain/composeResources/values/strings.xml` (current contents):

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_title">KMP AI Voice Chat</string>

    <string name="chat_empty_state">Ask anything by text or voice to start the conversation.</string>
    <string name="chat_input_hint">Type a message…</string>
    <string name="chat_send">Send</string>
    <string name="chat_demo_warning">Demo-only: API key is stored locally for development.</string>
    <string name="chat_record_start">Record voice message</string>
    <string name="chat_record_stop">Stop recording and send</string>
    <string name="chat_record_cancel">Cancel recording</string>
    <string name="chat_recording_label">Listening…</string>
    <string name="chat_transcribing">Transcribing audio…</string>
    <string name="chat_open_realtime">Open realtime voice chat</string>
    <string name="chat_close_realtime">Close realtime</string>

    <string name="realtime_title">Realtime voice</string>
    <string name="realtime_status_idle">Tap to start the conversation</string>
    <string name="realtime_status_connecting">Connecting…</string>
    <string name="realtime_status_listening">Listening — speak naturally</string>
    <string name="realtime_status_speaking">Assistant is speaking…</string>
    <string name="realtime_status_thinking">Thinking…</string>
    <string name="realtime_status_error">Disconnected</string>
    <string name="realtime_action_start">Start</string>
    <string name="realtime_action_stop">Stop</string>
    <string name="realtime_unsupported">Realtime voice is only available on Android, iOS and Desktop.</string>

    <string name="error_missing_api_key">Missing OpenAI API key. Please configure it before running the demo.</string>
    <string name="error_microphone_permission">Microphone permission was not granted.</string>
    <string name="error_generic">Something went wrong while contacting OpenAI. Please try again.</string>
    <string name="error_api">OpenAI returned an error. Check your API key or model configuration.</string>
</resources>
```

`values-es/strings.xml` mirrors the same keys with Spanish translations. **Every key in `values/` must exist in every other locale** — missing keys silently fall back to the default and create a mixed-language UI.

### Voice / realtime string keys — quick reference

When you add a new locale, the voice features need translations for:

| Key | Used in |
|---|---|
| `chat_record_start` | Mic button content description (`ChatScreen`) |
| `chat_record_stop` | "Stop and send" affordance during recording |
| `chat_record_cancel` | Cancel-recording affordance |
| `chat_recording_label` | Label inside the recording bar |
| `chat_transcribing` | Status while the transcription request is in flight |
| `chat_open_realtime` | Top-bar action that opens `RealtimeVoiceScreen` |
| `chat_close_realtime` | Top-bar action that closes the realtime screen |
| `realtime_title` | App-bar title on the realtime screen |
| `realtime_status_idle` / `_connecting` / `_listening` / `_speaking` / `_thinking` / `_error` | Status under the animated voice orb (matches `RealtimeUiState.status`) |
| `realtime_action_start` / `_stop` | Primary button on the realtime screen |
| `realtime_unsupported` | Shown on platforms where the realtime client is null (e.g., iOS, Web) |
| `error_microphone_permission` | Error state when `MicrophonePermission.ensureGranted()` returns `false` |

## Reading a string in a composable

```kotlin
import org.jetbrains.compose.resources.stringResource
import kmpaivoicechat.composeapp.generated.resources.Res
import kmpaivoicechat.composeapp.generated.resources.chat_input_hint

@Composable
fun ChatInputHint() {
    Text(stringResource(Res.string.chat_input_hint))
}
```

The generated package is `kmpaivoicechat.composeapp.generated.resources` — derived from `rootProject.name = "KMPAIVoiceChat"` in `settings.gradle.kts` (lowercased). Renaming the project changes this package; see [Fork Customization](FORK_CUSTOMIZATION.md).

The generated `Res.string.<name>` accessors are produced at build time from `strings.xml`. Underscores stay; the file extension is stripped.

## Reading outside a composable (suspending)

When you need a string in a `ViewModel` or repository:

```kotlin
import org.jetbrains.compose.resources.getString
import kmpaivoicechat.composeapp.generated.resources.Res
import kmpaivoicechat.composeapp.generated.resources.error_generic

class ChatViewModel : ViewModel() {
    suspend fun describeError(): String =
        getString(Res.string.error_generic)
}
```

`getString` is `suspend` because resources may need to be loaded asynchronously on web targets.

## Plurals

Compose Multiplatform supports plural strings as of the 1.6+ resource pipeline. Define in `values/strings.xml`:

```xml
<plurals name="message_count">
    <item quantity="one">%1$d message</item>
    <item quantity="other">%1$d messages</item>
</plurals>
```

Read:

```kotlin
import org.jetbrains.compose.resources.pluralStringResource
import kmpaivoicechat.composeapp.generated.resources.Res
import kmpaivoicechat.composeapp.generated.resources.message_count

Text(pluralStringResource(Res.plurals.message_count, count, count))
```

The `quantity` keys follow [CLDR rules](https://cldr.unicode.org/index/cldr-spec/plural-rules) (`zero`, `one`, `two`, `few`, `many`, `other`).

## Other resource types

| Type | Folder | Accessor | Read with |
|---|---|---|---|
| String | `values/` | `Res.string.<name>` | `stringResource()` |
| Plural | `values/` | `Res.plurals.<name>` | `pluralStringResource()` |
| String array | `values/` | `Res.array.<name>` | `stringArrayResource()` |
| Drawable | `drawable/` | `Res.drawable.<name>` | `painterResource()` |
| Font | `font/` | `Res.font.<name>` | `Font(Res.font.<name>)` |
| Arbitrary file | `files/` | path string | `Res.readBytes("files/<name>")` |

## Locale qualifiers

You can apply qualifiers beyond language:

- Language only: `values-es`
- Language + region: `values-es-rMX` (note the `r` prefix)
- Density: `drawable-xxhdpi`
- Night mode: `values-night` (dark mode only)

Stack qualifiers as needed: `values-es-rMX-night`.

## Adding a new language

1. **Create the folder.** `composeApp/src/commonMain/composeResources/values-<locale>/`
2. **Copy** `values/strings.xml` into it
3. **Translate** every string. Don't add new keys here that don't exist in the default — the generator complains
4. **Test.** Change device locale (or use `Locale.setDefault(...)` in JVM tests) and verify the right strings load
5. **Update [AGENTS.md](../AGENTS.md)** if the new language affects the multilingual sync rules
6. **Run the build:**

```bash
./gradlew :composeApp:assemble
```

## Locale selection

Compose Multiplatform picks the best-matching locale based on the **system locale**:

- Android: `android.os.LocaleList` (the user's system languages)
- iOS: `NSLocale.preferredLanguages`
- Desktop: `Locale.getDefault()`
- Web: `window.navigator.language`

To override at runtime (in-app language switcher), wrap your UI in a `CompositionLocalProvider` for `LocalConfiguration` (Android) — for true multiplatform overriding, you need an in-app preference and a custom resource resolver. Compose-MP doesn't yet ship a built-in API for this; the typical solution is to set the system locale on app start.

## Translating non-string assets

- **Drawables that contain text** — provide a `drawable-<locale>/foo.png` variant
- **Layouts with locale-specific spacing** — use `LayoutDirection` rather than per-locale layouts; keep RTL in mind (`Modifier.padding(start = ...)`, not `padding(left = ...)`)

## Right-to-left (RTL)

- Android: `android:supportsRtl="true"` (already set)
- Compose: layouts respect `LocalLayoutDirection` automatically when you use `start`/`end` modifiers
- Test by adding an Arabic locale (`values-ar/`) and switching the device language

## Pitfalls

1. **Default `values/` is required.** If you only ship `values-es/` the build fails — `values/` is the fallback for any unsupported locale
2. **Keys must be valid Kotlin identifiers.** `welcome_message` ✅, `welcome-message` ❌
3. **Format placeholders are positional.** `%1$s` is the first arg, `%2$d` the second. Don't reorder placeholders without updating call sites
4. **Web target loading is async.** The first `stringResource(...)` on Web triggers a fetch; brief flicker is normal. To pre-load, call `getString(...)` once at app start
5. **Don't read system locale from `commonMain`.** Use `expect`/`actual` if you need the locale tag itself for analytics

## Linking to AGENTS.md

The agent rule "wrap user-visible strings in `stringResource(...)`" lives in [AGENTS.md](../AGENTS.md#7-multiplatform-resources-mandatory). When you add a new language, also update the multilingual coverage list there if your project has explicit "supported languages" rules.
