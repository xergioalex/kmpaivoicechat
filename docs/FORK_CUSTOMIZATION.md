# Fork Customization

Step-by-step rebrand of KMP AI Voice Chat into a new product. This is the first thing you should do after cloning. Every step is mechanical — none of it requires creative judgment.

The placeholders to replace, in summary:

| Placeholder | Currently | Examples of new value |
|---|---|---|
| Project name | `KMPAIVoiceChat` | `MyApp`, `Acme Assistant` |
| Display name (user-visible) | `KMP AI Voice Chat` | `My App`, `Acme Assistant` |
| Package | `com.xergioalex.kmpaivoicechat` | `com.acme.assistant` |
| Application id (Android) | `com.xergioalex.kmpaivoicechat` | `com.acme.assistant` |
| Namespace (Android) | `com.xergioalex.kmpaivoicechat` | `com.acme.assistant` |
| Bundle id (iOS) | `com.xergioalex.kmpaivoicechat$(TEAM_ID)` (in `Config.xcconfig`) | `com.acme.assistant` |
| Desktop package | `com.xergioalex.kmpaivoicechat` | `com.acme.assistant` |
| iOS framework name | `ComposeApp` | usually keep, optional rename |
| iOS product name | `KMPAIVoiceChat` (in `Config.xcconfig` `PRODUCT_NAME`) | `Acme Assistant` |
| Kotlin module name | `KMPAIVoiceChat` (`rootProject.name`) | matches project name |
| Generated resources package | `kmpaivoicechat.composeapp.generated.resources` | `acme.composeapp.generated.resources` |
| Window title (Desktop) | `KMP AI Voice Chat` (`jvmMain/main.kt`) | New display name |

## Step 1 — Project name

Edit `settings.gradle.kts`:

```kotlin
rootProject.name = "MyApp"
```

This affects the Gradle module name and the generated resources package prefix.

## Step 2 — Application id, namespace (Android)

Edit `composeApp/build.gradle.kts`:

```kotlin
android {
    namespace = "com.acme.assistant"
    defaultConfig {
        applicationId = "com.acme.assistant"
        // versionCode, versionName, etc.
    }
}
```

Both should match your final published id on Google Play. Once published, **never change** `applicationId` — it's the Play Store identity.

## Step 3 — Compose Desktop package

Edit `composeApp/build.gradle.kts`:

```kotlin
compose.desktop {
    application {
        mainClass = "com.acme.assistant.MainKt"
        nativeDistributions {
            packageName = "com.acme.assistant"
            packageVersion = "1.0.0"
        }
    }
}
```

`mainClass` must match the `package` declared in `jvmMain/main.kt` once you rename the Kotlin packages.

Also update the `Window(title = "KMP AI Voice Chat")` call in `jvmMain/main.kt` to your new display name.

## Step 4 — Rename Kotlin packages

The package `com.xergioalex.kmpaivoicechat` appears in every source set. Rename in this order:

1. **In your IDE:** Right-click the package in `commonMain/kotlin/com/xergioalex/kmpaivoicechat/` → Refactor → Rename → `com.acme.assistant`. Repeat for each source set (`androidMain`, `iosMain`, `jvmMain`, `jsMain`, `wasmJsMain`, `commonTest`).
2. **Or by hand:** move the directories, then update every `package` line and `import` line.

```bash
# Rough sketch — adjust to your shell
find composeApp/src -type d -name kmpaivoicechat
# Move each directory:
mv composeApp/src/commonMain/kotlin/com/xergioalex/kmpaivoicechat composeApp/src/commonMain/kotlin/com/acme/assistant
# Repeat for every source set, then sweep the source files:
grep -rln "com.xergioalex.kmpaivoicechat" composeApp/src | xargs sed -i '' 's/com\.xergioalex\.kmpaivoicechat/com.acme.assistant/g'
```

The IDE rename is safer — it updates references atomically.

Don't forget the `BuildConfig` package: `composeApp/build.gradle.kts` writes `BuildConfig.kt` under `com/xergioalex/kmpaivoicechat/config/`. Update that path to match your new package:

```kotlin
val pkgDir = outDir.get().asFile.resolve("com/acme/assistant/config")
```

And the package declaration inside the generated file template.

## Step 5 — Android resources

Edit `composeApp/src/androidMain/res/values/strings.xml`:

```xml
<resources>
    <string name="app_name">Acme Assistant</string>
</resources>
```

This is the launcher label on Android. If you want different default-vs-localized labels, add `values-<locale>/strings.xml` siblings.

The launcher icons live in `composeApp/src/androidMain/res/mipmap-*/` and `drawable*/ic_launcher_*`. Replace them with your own (Android Studio's "Image Asset" wizard generates the full set).

## Step 6 — Generated resources package

Compose Multiplatform generates the `Res` object under a package derived from the project name. With `rootProject.name = "MyApp"`, generated imports become:

```kotlin
import myapp.composeapp.generated.resources.Res
import myapp.composeapp.generated.resources.app_title
```

After step 1, run a clean build and update every import that referenced `kmpaivoicechat.composeapp.generated.resources.*`:

```bash
grep -rln "kmpaivoicechat.composeapp.generated.resources" composeApp/src
```

If you'd rather pick the package explicitly (recommended for stability), set:

```kotlin
// composeApp/build.gradle.kts
compose.resources {
    packageOfResClass = "com.acme.assistant.resources"
}
```

Then imports become `import com.acme.assistant.resources.Res`.

## Step 7 — iOS

Edit `iosApp/Configuration/Config.xcconfig`:

```
PRODUCT_NAME = AcmeAssistant
PRODUCT_BUNDLE_IDENTIFIER = com.acme.assistant$(TEAM_ID)
```

In Xcode, open `iosApp/iosApp.xcodeproj`. Verify:

- Project → `iosApp` target → **General** → Display Name (`CFBundleDisplayName` in Info.plist) — set to your new display name
- Project → `iosApp` target → **Signing & Capabilities** → Team
- App icons in `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/`

The product is currently named `KMPAIVoiceChat.app` in `iosApp/iosApp.xcodeproj/project.pbxproj`. After updating `PRODUCT_NAME` in `Config.xcconfig`, do a `Product → Clean Build Folder` so the renamed `.app` is regenerated. The pbxproj's `productReference` uses `PRODUCT_NAME` so it picks up the change automatically; however, if Xcode chokes, you may need to manually update the path in the `productReference` block.

If you want to rename the iOS framework from `ComposeApp` (rarely worth doing — it's just a Kotlin/Native artifact name), update:

1. `composeApp/build.gradle.kts`: `iosTarget.binaries.framework { baseName = "AcmeFramework" }`
2. Xcode project: change `import ComposeApp` to `import AcmeFramework` in `iosApp/iosApp/ContentView.swift`
3. Xcode build settings: search for `ComposeApp` and update references

**Recommendation:** keep `ComposeApp` — it's an internal name, no user sees it.

## Step 8 — Desktop installer metadata

`composeApp/build.gradle.kts`:

```kotlin
compose.desktop {
    application {
        nativeDistributions {
            packageName = "com.acme.assistant"
            packageVersion = "1.0.0"
            // Optional:
            description = "Acme Assistant — your team's AI helper"
            copyright = "© 2026 Acme Inc. All rights reserved."
            vendor = "Acme Inc."
        }
    }
}
```

Add a desktop icon by setting `iconFile.set(file("desktop/icon.icns"))` (macOS), `windows.iconFile.set(file("desktop/icon.ico"))`, etc.

## Step 9 — Window title

`composeApp/src/jvmMain/kotlin/.../main.kt`:

```kotlin
Window(onCloseRequest = ::exitApplication, title = "Acme Assistant") {
    App(container)
}
```

## Step 10 — Web

`composeApp/src/jsMain/resources/index.html` and `composeApp/src/wasmJsMain/resources/index.html`:

```html
<title>Acme Assistant</title>
```

Replace the loading-spinner SVG with your own loader if desired. If you'll host under a subpath (e.g., `https://acme.com/assistant/`), set:

```html
<base href="/assistant/">
```

## Step 11 — Replace OpenAI integration (if applicable)

If your fork uses a different LLM (Anthropic, Google, your own backend, local `llama.cpp`):

1. Replace `chat/OpenAIChatService.kt`, `chat/OpenAITranscriptionService.kt`, `chat/OpenAIModels.kt`, and `chat/OpenAIConfig.kt` with the new client
2. Replace `realtime/RealtimeVoiceClient.kt` and `realtime/RealtimeEvents.kt` if your provider has a streaming voice API (or remove the realtime feature entirely if it doesn't)
3. Update `.env.example` with the right key name (e.g., `ANTHROPIC_API_KEY=` instead of `OPENAI_API_KEY=`)
4. Update `composeApp/build.gradle.kts` so `BuildConfig.kt` exposes the right field name
5. Update `commonTest/kotlin/.../chat/` tests
6. Update [`docs/APP_OVERVIEW.md`](APP_OVERVIEW.md), [`docs/ARCHITECTURE.md`](ARCHITECTURE.md), [`docs/SECURITY.md`](SECURITY.md), [`docs/TECHNOLOGIES.md`](TECHNOLOGIES.md), and [`README.md`](../README.md)

If your fork keeps OpenAI but moves to a backend proxy (the recommended production architecture), only the `BASE_URL` in `OpenAIConfig.kt`, the `REALTIME_WS_URL`, and the `Authorization` header (now your backend's token, not OpenAI's) need to change. Remove the client-side `OPENAI_API_KEY` plumbing entirely.

## Step 12 — README and docs

- Update [`README.md`](../README.md) with the new product name, purpose, and any product-specific run notes
- Update [`AGENTS.md`](../AGENTS.md) Project Overview section
- Search docs for `KMPAIVoiceChat`, `kmpaivoicechat`, `xergioalex`, `com.xergioalex.kmpaivoicechat`:

```bash
grep -rln "KMPAIVoiceChat\|KMP AI Voice Chat\|kmpaivoicechat\|xergioalex" --include="*.md" --include="*.kts" --include="*.kt" --include="*.xml" --include="*.html"
```

Replace with your project's identifiers.

## Step 13 — Git remote and history

Optional but typical:

```bash
git remote remove origin
git remote add origin git@github.com:acme/assistant.git
git push -u origin main
```

If you want a clean history:

```bash
rm -rf .git
git init
git add .
git commit -m "chore: bootstrap from KMPAIVoiceChat starter"
```

## Step 14 — License and ownership

The starter ships with an MIT `LICENSE`. Decide whether to:

- **Keep MIT** — for open-source forks
- **Switch to proprietary** — delete `LICENSE`, add a notice in `README.md`
- **Switch to Apache-2.0** — replace `LICENSE`

If you adopt a license, mention it in `composeApp/build.gradle.kts` desktop `nativeDistributions` block.

## Step 15 — Sanity check

```bash
./gradlew clean
./gradlew :composeApp:assemble                          # All targets compile
./gradlew :composeApp:allTests                          # All tests pass
./gradlew :composeApp:run                               # Desktop launches with new title
./gradlew :composeApp:assembleDebug                     # Android APK builds
./gradlew :composeApp:wasmJsBrowserDevelopmentRun       # Web bundle builds
```

Open the Xcode project and run on a simulator to verify the iOS side. Don't forget to copy `.env.example` to `.env` and set your API key first — the build needs it.

## Step 16 — First commit

```bash
git status     # Verify only intentional changes
git add .
git commit -m "feat: rebrand starter to Acme Assistant"
```

## Checklist

- [ ] `rootProject.name` updated
- [ ] Android `applicationId` and `namespace` updated
- [ ] Desktop `mainClass`, `packageName` updated
- [ ] All Kotlin packages renamed (including the path used by `BuildConfig.kt` generation)
- [ ] Android `strings.xml` `app_name` updated
- [ ] Android launcher icons replaced
- [ ] Generated `Res` import paths updated everywhere
- [ ] iOS `Config.xcconfig` `PRODUCT_NAME` and `PRODUCT_BUNDLE_IDENTIFIER` updated
- [ ] iOS bundle id, display name, signing team set in Xcode
- [ ] iOS app icons replaced
- [ ] iOS `Info.plist` keeps `NSMicrophoneUsageDescription` (rephrase for your product if you want)
- [ ] Android manifest keeps `RECORD_AUDIO` permission and the `microphone` `uses-feature`
- [ ] Desktop window title and installer metadata updated
- [ ] Web `<title>` updated in both `jsMain/resources/index.html` and `wasmJsMain/resources/index.html`
- [ ] `.env.example` updated if the API key name changed
- [ ] README and AGENTS.md project overview updated
- [ ] All five `:composeApp:run` / build tasks succeed
- [ ] Smoke-tested a voice message and (Android/Desktop) a realtime session after rename
- [ ] Optional: git history reset, new remote configured, license added

## When something goes wrong

- **`Unresolved reference: Res`** — clean build (`./gradlew clean`) and verify the generated package path matches the `import` statements
- **`Class not found: com.xergioalex.kmpaivoicechat.MainKt`** — `mainClass` in `compose.desktop.application` doesn't match the Kotlin package
- **iOS build fails with `No such module 'ComposeApp'`** — re-link the framework: `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64`, then rebuild Xcode
- **Android can't find the launcher** — `MainActivity` activity name in `AndroidManifest.xml` is relative (`.MainActivity`) so it inherits the namespace; verify `namespace` in `build.gradle.kts` is correct
- **Build fails with `Unresolved reference: BuildConfig`** — the `BuildConfig.kt` generator path didn't follow the package rename. Update the `pkgDir.resolve(...)` and `package` line in `composeApp/build.gradle.kts`

## After you're done

Once the rebrand is solid, audit the docs:

- Remove sections in `docs/PLATFORMS.md` for any target you don't ship
- Remove the libraries you don't use from `gradle/libs.versions.toml`
- Refresh `docs/TECHNOLOGIES.md` to reflect your stack choices
- Update `AGENTS.md` "Project Overview" with the new product description
- If you swapped LLMs, also update `docs/SECURITY.md` and `docs/APP_OVERVIEW.md`
