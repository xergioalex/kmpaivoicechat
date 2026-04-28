# Security

Baseline security guidance for KMP AI Voice Chat. This app calls OpenAI directly from the client — that's only acceptable for a local demo. Read the demo-key warning first.

## Demo-key warning (READ FIRST)

> **This MVP calls the OpenAI API directly from the client app and uses a local development API key.** This is only acceptable for local demos and learning. **Do not ship this approach to production.**
>
> For production, route OpenAI requests through a backend — Cloudflare Worker, Supabase Edge Function, Ktor server, Django API, or another trusted server-side component. **Never expose your OpenAI API key in a public client app.**

Anything embedded in a mobile/web app can be reverse-engineered out:

- Decompile an Android APK and read `BuildConfig.OPENAI_API_KEY` directly
- Inspect the iOS `ComposeApp.framework` and search for the literal string
- Open the Wasm/JS bundle in browser dev tools and read it line by line
- On web, observe the request in the Network tab — the `Authorization: Bearer sk-...` header is right there

The only correct production architecture is:

```
client app  →  your backend (holds OPENAI_API_KEY)  →  api.openai.com
```

The client never sees the key. The backend authenticates the client (your own auth — session cookie, OAuth, JWT, whatever) and authorizes the OpenAI request.

### The realtime websocket uses the same key

`RealtimeVoiceClient` opens a websocket to `wss://api.openai.com/v1/realtime?model=gpt-4o-realtime-preview` with the `OpenAI-Beta: realtime=v1` header and the same `Authorization: Bearer sk-...` header that the HTTP path uses. Reverse-engineering an APK or framework leaks the key for both paths simultaneously — there is no separate "realtime key" to compromise. The same proxy guidance applies: in production, the client opens a websocket to **your backend**, your backend opens a websocket to OpenAI, and your backend forwards frames in both directions while injecting the OpenAI key on the server side. The transcription endpoint (`POST /v1/audio/transcriptions`) is in the same boat.

## Recommended proxy patterns

| Backend | Why |
|---|---|
| **Cloudflare Workers** | Edge-deployed, low latency, cheap; great for a thin proxy |
| **Supabase Edge Functions** | Combines auth + proxy in one place; fits a Supabase backend |
| **Ktor server** | Same language as the client; share DTOs from `commonMain` |
| **Django / Rails / Express API** | If you already have a backend, add `/v1/chat` and proxy from there |

The proxy responsibility:

1. Authenticate the client (session, JWT, etc.)
2. Rate-limit per user
3. Forward the user's prompt to OpenAI with the server-side key
4. Stream / return the response
5. Log usage for billing and abuse detection

Once the proxy exists, point `OpenAIChatService` at the proxy URL instead of `api.openai.com`. The client-side `BuildConfig.OPENAI_API_KEY` becomes empty — or better, the field is removed entirely.

## Web limitations (today)

The Wasm and JS targets compile and render the chat UI but **cannot reach `api.openai.com`** in v1:

- **CORS** — OpenAI does not send `Access-Control-Allow-Origin` for browser origins. The browser blocks the request before it leaves
- **API key visibility** — even if CORS were open, the key would be visible in the Network tab and inside the bundle. There is no "client-side encryption" workaround that survives a determined inspector
- **Mixed-content** — if you host the web bundle over HTTP, browsers reject the HTTPS OpenAI call. (Don't host over HTTP regardless.)

Until you add a same-origin backend proxy, only Android, iOS, and Desktop reach OpenAI directly. Document this in your fork's README so users aren't surprised.

## Principles

1. **No secrets in the repo.** `OPENAI_API_KEY` lives only in `.env` (git-ignored) or as a CI environment variable
2. **Defense in depth.** A leaked client-side key + missing rate limiting = compromise. Rate-limit at every layer
3. **Default deny.** Open the smallest network/storage surface needed; expand only when justified
4. **Minimize the trusted dependency surface.** Every dependency is a potential supply-chain risk

## Secrets handling

### Never commit

- API keys, tokens, OAuth client secrets — including `OPENAI_API_KEY`
- Signing keystores (`*.keystore`, `*.jks`, `*.p12`)
- Provisioning profiles (`*.mobileprovision`)
- `.env` (already in `.gitignore`; see `.env.example` for the committed template)
- `.env` files
- CI deploy tokens

If a real `OPENAI_API_KEY` ever lands in git history (even in a deleted commit), **rotate it immediately** at platform.openai.com — the key is permanently exposed.

### How `OPENAI_API_KEY` is injected

The starter's flow:

1. `.env.example` is committed; copy it to `.env` and set `OPENAI_API_KEY=sk-...`
2. `composeApp/build.gradle.kts` reads it via `Properties` (or falls back to the `OPENAI_API_KEY` environment variable for CI)
3. A Gradle task writes a generated `BuildConfig.kt` under `composeApp/build/generated/buildconfig/...`. The directory is registered as a `commonMain` srcDir
4. Each platform entry point reads `BuildConfig.OPENAI_API_KEY` and injects it into `OpenAIChatService` via the `AppContainer`

`.env` is `.gitignored`. The generated `BuildConfig.kt` is under `build/`, also git-ignored.

### Important: client-side secrets are not secrets

Anything embedded in a mobile/web app can be reverse-engineered out (see [Demo-key warning](#demo-key-warning-read-first)). The only mitigations that hold:

- **Use a backend proxy** to keep high-privilege keys server-side. This is the right answer for OpenAI
- **Restrict client API keys server-side** — for keys that *must* live in the client (e.g., Maps SDKs), lock them to your bundle ID / Application ID
- **Use short-lived tokens** issued by your backend; never long-lived bearer tokens in the client

Treat `OPENAI_API_KEY` as a "demo identifier", not a real secret. Rotate it regularly and revoke at the first sign of abuse.

## Network

### TLS

- All HTTP traffic must be HTTPS in production. Period
- Android: starting at API 28, cleartext is blocked by default. Don't add a `network-security-config.xml` exception unless you have a hard development reason, and never ship one
- iOS: App Transport Security (ATS) is on by default. Don't disable it in `Info.plist`
- Web: HSTS is set by your host/CDN; verify

OpenAI's endpoint is HTTPS-only — `https://api.openai.com`. Don't override.

### Certificate pinning (advanced)

For high-value endpoints (your backend proxy, once you have one), pin the certificate or public key. Ktor supports pinning via the `OkHttp` engine on Android/JVM and the `Darwin` engine on iOS:

```kotlin
HttpClient(OkHttp) {
    engine {
        config {
            certificatePinner(
                CertificatePinner.Builder()
                    .add("api.example.com", "sha256/...")
                    .build()
            )
        }
    }
}
```

Pin **at least two** certificates (current + backup) to survive rotation. Don't pin `api.openai.com` — OpenAI rotates certificates without notice.

### CORS (Web)

If your Wasm/JS bundle calls an API on a different origin (e.g., your backend proxy), the API must send `Access-Control-Allow-Origin`. Lock the allowlist to your production domain — `*` defeats CORS.

## Secure storage

The starter doesn't ship a multiplatform storage layer (no persistence in v1). When you add one, pick the right tool per data class:

| Data | Where |
|---|---|
| Auth tokens (your backend) | Platform secure storage (Keychain on iOS, EncryptedSharedPreferences on Android, OS keyring on Desktop, HttpOnly cookies on Web) |
| User preferences | Multiplatform-safe key-value store (`multiplatform-settings`, `DataStore` via KMP-friendly wrapper) |
| Conversation history | Local DB (SQLDelight, Room KMP, Realm) or the same key-value store |
| Logs | Filesystem with rotation; never persist PII |
| **`OPENAI_API_KEY`** | **Nowhere on the client in production.** It belongs server-side. |

### Per-platform secure storage

- **iOS:** `platform.Security.SecKeychain*` from `iosMain`. Wrap behind an `expect class SecureStorage`
- **Android:** `androidx.security:security-crypto` (`EncryptedSharedPreferences`, `MasterKey`)
- **Desktop JVM:** OS keyring via `com.github.javakeyring`, or `Preferences` if the data is non-sensitive
- **Web:** `localStorage` is **not** secure. For tokens, use HttpOnly cookies set by your backend

## Authentication

For your client → backend proxy connection:

- Use OAuth 2.0 / OIDC with PKCE — the only flow safe for native + web clients
- Short-lived access tokens (≤1h), refresh tokens stored in secure storage, rotation on each use
- Don't roll your own crypto. Use platform APIs or Ktor + a vetted OAuth library

## Input validation

- Validate every external input (network, deeplinks, file imports) at the boundary
- Use a sealed-class result type, not exceptions, for expected errors. `OpenAIException` and the `error` field on `ChatUiState` are the canonical pattern
- For deeplinks and intents (Android), declare an explicit allowlist of accepted hosts/paths

## Logging and analytics

- **Don't log PII** — names, emails, phone numbers, locations, and **prompts that contain user data**. This includes **voice transcripts and recorded audio bytes** — both are user data
- Don't log full request/response bodies in production. Ktor's `Logging` plugin defaults to `LogLevel.HEADERS` here — set to `NONE` for release
- Strip auth headers from any HTTP log (`Authorization`, cookies, `OpenAI-Beta`)
- For the realtime websocket, **never log raw frames** — they contain base64-encoded audio chunks (both directions) and live transcripts
- If using crash reporting (Crashlytics, Sentry), enable PII scrubbing in the SDK and verify with a test crash

## Dependency hygiene

1. **Pin versions** — already done via `gradle/libs.versions.toml`
2. **Review every new dependency.** Check repo activity, maintainer reputation, and CVE history. Ktor and kotlinx-serialization are JetBrains-maintained and reputable
3. **Renovate / Dependabot** — automate version-bump PRs but review them; don't auto-merge
4. **`./gradlew :composeApp:dependencies`** — review the full transitive tree periodically
5. **License compliance** — track licenses if you redistribute. The Compose-MP + Ktor stack is mostly Apache 2.0 — friendly for commercial use

## Android specifics

### Manifest hardening

- `android:exported` — explicit on every component (Activity, Service, Receiver). Default is `false` from API 31; don't override to `true` unless required
- `android:allowBackup="true"` — currently enabled. If your app stores sensitive data, set to `false` or supply an `android:fullBackupContent` rule
- Remove `android:debuggable` overrides (it's automatic per build type)
- The chat needs `<uses-permission android:name="android.permission.INTERNET" />` (already declared)
- The voice features need `<uses-permission android:name="android.permission.RECORD_AUDIO" />` (already declared) and `<uses-feature android:name="android.hardware.microphone" android:required="false" />`. `RECORD_AUDIO` is a **runtime-permission** group on API 23+ — `AndroidMicrophonePermission` requests it through `ActivityResultContracts.RequestPermission`

### Network security config

Once on production, add `composeApp/src/androidMain/res/xml/network_security_config.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false" />
</network-security-config>
```

Reference it in the manifest:

```xml
<application
    android:networkSecurityConfig="@xml/network_security_config"
    ... />
```

### Signing

- Use a release keystore stored outside the repo (e.g., `~/keys/`)
- Enable Play App Signing — Google holds the upload key; you keep the upload key
- Rotate your upload key annually if possible

### R8 + reflection

R8 stripping breaks Ktor and kotlinx-serialization without keep rules. See [Build & Deploy → Android](BUILD_DEPLOY.md#android) for the canonical proguard-rules.pro snippet.

## iOS specifics

### Code signing

- Use a Distribution certificate for App Store / Ad Hoc; a Development certificate for testing
- Enable Hardened Runtime + Library Validation in Capabilities
- App Transport Security is on by default — keep it on

### Privacy manifests

iOS 17+ requires `PrivacyInfo.xcprivacy` for any SDK that accesses user data. Add one when you start using analytics, crash reporting, or ad SDKs. Network access for the OpenAI call doesn't trigger a privacy-manifest entry by itself, but storing prompts (when you add persistence) might.

### Microphone usage description

`iosApp/iosApp/Info.plist` declares `NSMicrophoneUsageDescription`. iOS terminates the app on the first `AVAudioSession.requestRecordPermission` call if this key is missing — make sure it survives any rebrand. The string is shown in the system permission dialog; phrase it for your users ("Used to record voice messages and realtime conversations with the assistant").

### Jailbreak / tamper detection

Useful for high-risk apps (banking, health). Options:

- iOS: detect `cydia://` URL handler, presence of Cydia Substrate, modified entitlements
- Don't roll your own — use a maintained library and treat detection as a *signal*, not a hard block

## Web specifics

- Set CSP (Content Security Policy) headers at your CDN/host:
  `default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; style-src 'self' 'unsafe-inline'; connect-src 'self' https://your-backend.example.com`
  (Wasm needs `'wasm-unsafe-eval'`. `connect-src` should list **only your backend**, not `api.openai.com`)
- Set `X-Frame-Options: DENY` to prevent clickjacking
- Set `Strict-Transport-Security` (HSTS)
- For auth: HttpOnly + Secure + SameSite=Strict cookies; never put tokens in `localStorage`

## Desktop specifics

- Sign and notarize macOS apps for distribution outside the Mac App Store
- Sign Windows apps with an EV certificate to avoid SmartScreen warnings
- Don't write user data to system-wide locations; use OS-appropriate per-user directories (`~/Library/Application Support/<app>` on macOS, `%APPDATA%/<app>` on Windows)

## Threat model checklist before launch

- [ ] **OpenAI key is no longer client-side.** Replaced with a backend proxy
- [ ] No secrets in git history (`git log --all -p | grep -i 'api_key\|password\|secret\|sk-'`)
- [ ] All HTTP is HTTPS
- [ ] Auth tokens (your backend's) in platform secure storage
- [ ] R8 / minification enabled for Android release with Ktor + kotlinx-serialization keep rules
- [ ] iOS app signed with Distribution cert and ATS enabled
- [ ] Web bundle served with CSP, HSTS, and X-Frame-Options
- [ ] Crash reporting strips PII (including prompts and responses)
- [ ] Analytics scrubbed of personal data
- [ ] Privacy manifest (iOS 17+) declares all reasons-for-API-use
- [ ] Dependencies reviewed, no critical CVEs (`./gradlew :composeApp:dependencies` + a CVE scanner)

## Reporting vulnerabilities

When you fork this starter, add a `SECURITY.md` at the repo root with:

- Where to report (security@your-domain or a GitHub Security Advisory)
- Expected response time
- Coordinated disclosure policy
