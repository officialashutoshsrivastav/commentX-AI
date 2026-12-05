# Testing

## Automated

| Suite | Command | Covers |
|---|---|---|
| Unit | `./gradlew testDebugUnitTest` | `PostParserTest` (author/body extraction, UI-chrome removal, "…more" detection, status/nav bands, hashtags, tech terms); `GenerateCommentsUseCaseTest` (short post rejection, token truncation, history on/off, storage failure, network failure, comment cleaning, profile withheld, overrides); `RequestMappersTest` (styles + guardrails, list caps, error mapping) |
| UI (device/emulator) | `./gradlew connectedDebugAndroidTest` | `PanelFlowTest`: menu actions, Read Post hidden unless supported, Generate gated on text length, copy → confirmation, retry on failure |

Status: `PostParser` logic was compiled and run on a JVM against the same scenarios (all passed, and it caught one real bug, now fixed). The Gradle suites have **not** been run because no Android SDK was available when this was written.

## Manual device checklist (overlay and capture can't be unit-tested)

Run on at least Android 9, 12, 14 and 15, plus one non-Pixel OEM.

1. Start assistant without overlay permission → dialog → system settings → return → bubble appears.
2. Drag the bubble; it snaps to the nearest edge; rotate the phone; kill and reopen: position persists.
3. Open LinkedIn → tap bubble → Capture. Consent dialog must appear every time. Declining shows "cancelled" and nothing is read.
4. Approve: bubble/panel are absent from the screenshot; capture notification appears briefly; Review shows the right author/text.
5. Open a screen with `FLAG_SECURE` (e.g. a banking app): expect the "couldn't find any post text" message.
6. Generate: skeleton → five cards → Copy shows "Copied", paste into LinkedIn's comment box.
7. Airplane mode → friendly "No connection" with working Try again. Wrong key → "access key rejected".
8. Paste mode with keyboard: panel resizes, Paste button fills from clipboard.
9. Revoke overlay permission while running: service stops without a crash.
10. Enable the optional reader, tap Read Post in LinkedIn; disable it again and confirm the button disappears.
11. Settings → Delete all my data empties profile and history.
