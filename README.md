# PesuKeys

English Android keyboard with **grammar correction**, **sentence formation**, **Tamil → English** voice, and **Tanglish** voice dictation (Azure OpenAI + Speech under the hood).

**Latest release:** [v1.5.0](https://github.com/ratheshr8/azure-ai-keyboard/releases/tag/v1.5.0) — download `app-debug.apk` from Assets.

**Application ID:** `com.pesukeys.keyboard` (use this for Google Play).

## Features

- Native system keyboard (IME) with English QWERTY + symbols
- **Fix grammar** — corrects selected text (or the whole field)
- **Form sentence** — turns rough notes into one clear English sentence
- **Tamil → EN** — speak Tamil; Speech (`ta-IN`) + OpenAI insert an English translation
- **Tanglish** — speak Tamil, English, or a mix; Tamil script becomes everyday Roman Tamil while English words stay English
- Voice sessions bind to the editor cursor; Cancel discards in-flight work; password fields are blocked
- Credentials stored on-device only

## Requirements

- Android 8.0+ (API 26)
- Android Studio Ladybug / Koala or newer (AGP 8.7)
- Azure resources:
  - **Azure OpenAI** — chat deployment (e.g. `gpt-4o-mini`)
  - **Azure Speech** — Speech service key + region with Tamil (`ta-IN`) recognition

## Setup on your phone

1. Install the APK from the latest GitHub Release (or run from Android Studio).
2. Open **PesuKeys**.
3. Tap **Allow microphone** (needed for voice).
4. Tap **Enable keyboard** → turn on **PesuKeys**.
   - Android may show an **Attention** warning about typed text. That is normal — tap **OK**.
5. Tap **Choose input method** and select **PesuKeys**.
6. Tap **AI settings** and enter your Azure OpenAI + Speech credentials.
7. Tap **Test AI config**, then **Save**.
8. Open any text field, switch to this keyboard, and use the AI bar above the keys.

### Voice tip

- **Tamil → EN** or **Tanglish**: tap once to listen, tap again to stop (or wait for the 15s limit). Use **Cancel** to abort without inserting.
- Tanglish keeps your wording and slang; use **Fix grammar** afterward if you want cleanup.

## Build from CLI

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Install the debug APK from `app/build/outputs/apk/debug/`.

## Security note

API keys live only on the device. That is fine for personal use. Do not publish an APK that already contains your keys. For a Play Store build, put Azure calls behind your own backend when you can.

## Project layout

```
app/src/main/java/com/azureaikeyboard/
  ime/       # InputMethodService + QWERTY UI
  azure/     # OpenAI + Speech REST clients
  voice/     # WAV microphone capture + Tanglish pipeline
  data/      # Local settings
  ui/        # Setup + Settings screens
```
