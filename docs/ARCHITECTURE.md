# Architecture

MVVM + Clean Architecture, Hilt for DI, coroutines/Flow throughout.

```
 UI (Compose) ──► ViewModel / AssistantStateHolder ──► Use cases ──► Repository interfaces (domain)
                                                                          ▲
                                         Room · DataStore+Keystore · Retrofit · ML Kit  (data)
```

- **domain** has no Android UI dependencies (one `Bitmap` in the OCR interface). `PostParser` is pure Kotlin.
- **AssistantStateHolder** owns all panel logic as a `StateFlow<PanelState>` (Menu, Capturing, Review, Generating, Results, Failed). `OverlayService` only does Android work: windows, clipboard, launching capture, and renders the same state through the stateless `AssistantPanel`.
- Two windows, not one: a small non-focusable bubble, and a bottom panel that is non-focusable except while the editor is shown (so the keyboard works only when needed, and touches outside always reach LinkedIn).

## Capture sequence

```
bubble tap → Capture → OverlayService starts CaptureConsentActivity, hides its windows
  → system consent dialog → CaptureService (FGS: mediaProjection) 
  → registerCallback → VirtualDisplay → one frame → Bitmap → ML Kit OCR → PostParser
  → CaptureBus.Success(post) → OverlayService shows editable Review
```

## Database (Room, `commentx.db`, version 1; schema exported to `app/schemas/`)

```
history                              comments
├ id            INTEGER PK AUTOINC     ├ id          INTEGER PK AUTOINC
├ author        TEXT                   ├ historyId   INTEGER FK → history.id  ON DELETE CASCADE
├ postText      TEXT                   ├ style       TEXT   (professional|technical|insightful|conversational|question)
├ source        TEXT (SCREENSHOT|…)    ├ text        TEXT
└ createdAt     INTEGER (epoch ms)     ├ createdAt   INTEGER (epoch ms)
                                       └ copiedAt    INTEGER NULL
indices: comments(historyId), comments(createdAt), comments(copiedAt)
```

Daily statistics are `COUNT(*)` queries over `createdAt`/`copiedAt >= start of today`.

## DataStore (`commentx_prefs`)

`profile_json` (serialized `UserProfile`), theme, onboarding flag, bubble size/pulse/side/height, save-history flag, send-profile flag, backend URL override, and `token_enc` (access key encrypted with an AES-256-GCM, non-exportable Android Keystore key).

## Threat notes

- No third-party AI credentials on device; the access key is revocable server-side.
- App data excluded from backup/transfer; no logging of content.
- The accessibility service is optional, LinkedIn-only and on-demand.
