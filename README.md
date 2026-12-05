# CommentX AI (Android)

A floating AI assistant for LinkedIn. Tap the bubble over a post, review the text it read, and get five comment ideas written in your voice. You copy and post them yourself; the app never likes, comments, shares or publishes anything.

The Android app is in `app/`; the FastAPI backend is in `backend/` (see [`backend/README.md`](backend/README.md)). The app calls it through the contract in [`docs/BACKEND_CONTRACT.md`](docs/BACKEND_CONTRACT.md). No OpenAI key is, or can be, in the APK.

> **Status: not yet compiled.** It was written without an Android SDK available, so Gradle has not run. The pure-Kotlin post parser *was* compiled and run on a JVM against its test cases (all pass). Expect a handful of small compile fixes on first sync; see [Known limitations](#known-limitations).

## Build

Requirements: Android Studio Ladybug (2024.2) or newer, JDK 17, Android SDK 35.

1. Open this folder in Android Studio and let it sync (it will create the Gradle wrapper; or run `gradle wrapper --gradle-version 8.10.2`).
2. `cp local.properties.example local.properties` and set `COMMENTX_BASE_URL` to your backend (https; `http://10.0.2.2:8000/` works on the emulator).
3. Run the `app` configuration on a device or emulator (API 26+; a real device is best for overlay and capture).
4. In the app: finish onboarding, tap **Start assistant**, allow *Display over other apps*, open LinkedIn.
5. In **Settings → AI backend** paste the access key your backend issues (stored encrypted via the Android Keystore).

Command line: `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`, `./gradlew connectedDebugAndroidTest`.

Versions are pinned in `gradle/libs.versions.toml`; bump them to the latest stable when you sync.

## How it works

1. **Bubble** (`OverlayService`): a draggable, edge-snapping `TYPE_APPLICATION_OVERLAY` window with idle pulse and a processing spinner. Position survives rotation and restarts.
2. **Panel**: tap the bubble. Options are *Capture screen*, *Read post* (only if the optional reader is enabled) and *Paste text*.
3. **Capture**: Android's own consent dialog appears **every time**. `CaptureService` (foreground, type `mediaProjection`) takes a single screenshot, runs on-device ML Kit OCR, and stops. The bitmap is recycled, never saved or uploaded. The bubble and panel hide themselves first so they aren't in the shot. `FLAG_SECURE` screens come back blank and the app says so.
4. **Review**: the parsed author and text are editable before anything leaves the phone.
5. **Generate**: only the reviewed text (plus your profile unless you turn that off) goes to your backend. Five styles come back: Professional, Technical, Insightful, Conversational, Question. Each card can be copied (visible "Copied" confirmation), shortened, expanded, re-toned or regenerated; *Customize* overrides language, tone and length for a regeneration.
6. **History** (Room, on device only) powers the dashboard, search and filters. It can be switched off or deleted.

## Optional accessibility reader

"Read Post" uses an `AccessibilityService` limited to `com.linkedin.android`, with no event listening, no gestures, no clicks, no typing, and it ignores editable and password fields. It's off until the user enables it in Android settings after an in-app disclosure. Google Play restricts non-accessibility uses of this API; if you don't want a declaration, delete `accessibility/`, its manifest entry and `xml/accessibility_service_config.xml`. Screenshot and paste modes don't depend on it.

## Project layout

```
app/src/main/java/com/commentx/ai/
  domain/    models, repository interfaces, use cases, PostParser (pure Kotlin)
  data/      Room (local), DataStore + Keystore cipher, Retrofit/OkHttp (remote), ML Kit OCR
  capture/   consent activity, one-shot MediaProjection service, result bus
  overlay/   OverlayService, state holder, drag/back-aware window roots, notifications
  accessibility/  optional post reader
  ui/        theme, components, overlay panel + bubble, and the six app screens
  di/        Hilt modules
```

Details and the database schema: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md). Tests: [`docs/TESTING.md`](docs/TESTING.md).

## Privacy and compliance choices

- Overlay permission is requested only when you press Start assistant.
- Screen-capture consent each time, plus a visible notification while capturing.
- No credentials collected; no auto-click, auto-comment or auto-publish.
- Cloud backup and device transfer exclude all app data. HTTPS only (cleartext allowed solely for `10.0.2.2`/`localhost`).
- HTTP logging in debug builds is `BASIC` (method, URL, status), so post text and profile are never logged.
- *Delete all my data* clears profile and history.

## Known limitations

- **Not compiled or run on a device yet.** Overlay windows, MediaProjection and the optional accessibility reader behave differently across OEMs and Android versions (notably 12–15); test on real hardware.
- The assistant doesn't auto-restart after the system kills it (Android 12+ forbids restarting foreground services from the background); reopen the app.
- OCR is Latin-script. Hindi/Hinglish are supported for the *comments*, not for reading Devanagari posts.
- Android 14+ shows the capture dialog on every capture by design; Android 15 may offer "share one app" in it.
- The post parser is heuristic (English LinkedIn layouts). Because you review the text before generating, mistakes are fixable, and Paste mode is always available.
- The backend's 19 tests pass against a fake AI. It has not been run against the real OpenAI API yet.
- App-level fonts are the system default (no bundled font files).
