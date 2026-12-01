# Azure AI Keyboard

English Android keyboard with Azure-powered **grammar correction**, **sentence formation**, and **Tamil voice → English** translation.

**Latest release:** [v1.2.2](https://github.com/ratheshr8/azure-ai-keyboard/releases/tag/v1.2.2) — download `app-debug.apk` from Assets.

## Features

- Native system keyboard (IME) with English QWERTY + symbols
- **Fix grammar** — corrects selected text (or the whole field)
- **Form sentence** — turns rough notes into one clear English sentence
- **Tamil → EN** — tap to start listening, tap again to stop; Azure Speech recognizes Tamil (`ta-IN`), Azure OpenAI translates to English and inserts it at the cursor
- Azure credentials stored on-device (local SharedPreferences)

## Requirements

- Android 8.0+ (API 26)
- Android Studio Ladybug / Koala or newer (AGP 8.7)
- Azure resources:
  - **Azure OpenAI** — chat deployment (e.g. `gpt-4o-mini`)
  - **Azure Speech** — Speech service key + region with Tamil (`ta-IN`) recognition

## Setup on your phone

1. Install the APK from the latest GitHub Release (or run from Android Studio).
2. Open **Azure AI Keyboard**.
3. Tap **Allow microphone** (needed for Tamil voice).
4. Tap **Enable keyboard** → turn on **Azure AI Keyboard**.
   - Android may show an **Attention** warning about typed text. That is normal — tap **OK**.
5. Tap **Choose input method** and select **Azure AI Keyboard**.
6. Tap **Azure settings** and enter:

| Field | Example |
| --- | --- |
| Endpoint | `https://YOUR_RESOURCE.openai.azure.com` |
| API key | your Azure OpenAI key |
| Deployment name | `gpt-4o-mini` |
| API version | `2024-08-01-preview` (default) |
| Speech region | `eastus` |
| Speech key | your Azure Speech subscription key |

7. Tap **Test Azure config**, then **Save**.
8. Open any text field, switch to this keyboard, and use the AI bar above the keys.

### Voice tip

Tap **Tamil → EN** once to start listening, speak Tamil, then tap again to stop and insert the English translation (recording also auto-stops after 15 seconds).

## Build from CLI

```bash
./gradlew :app:assembleDebug
```

Install the debug APK from `app/build/outputs/apk/debug/`.

## Security note

API keys live only on the device. That is fine for personal use. Do not publish an APK that already contains your keys. For a shared or Play Store build, put Azure calls behind your own backend.

## Project layout

```
app/src/main/java/com/azureaikeyboard/
  ime/       # InputMethodService + QWERTY UI
  azure/     # OpenAI + Speech REST clients
  voice/     # WAV microphone capture
  data/      # Local settings
  ui/        # Setup + Settings screens
```
