# Agent Notes

- This is a native Android app using Kotlin and Jetpack Compose; the app entrypoint is `android/app/src/main/kotlin/com/alertamama/alerta_mama/MainActivity.kt`.
- Build and verify from `android/` with `./gradlew.bat assembleRelease`; the APK is emitted at `build/app/outputs/apk/release/app-release.apk` relative to the repository root.
- The app stores appointments and settings in Android `SharedPreferences`; reminders use `AlarmManager` and notifications locally, so saved appointments do not need internet.
- The AI parser expects an OpenAI-compatible chat-completions endpoint, API key, and model configured from the in-app Ajustes dialog.
- For local test builds, `android/secrets.properties.example` documents the ignored `android/secrets.properties` build-time configuration; never commit real credentials.
- Speech input uses Android `SpeechRecognizer`; reminders use `NotificationManager` plus `TextToSpeech`. Preserve the permissions and `ReminderReceiver` declaration in `android/app/src/main/AndroidManifest.xml`.
- Release builds currently use the debug signing key; configure a real signing key before distribution.

## Architecture

- `MainActivity.kt` — main UI, voice input, AI parsing, appointment management, confirmation/clarification dialogs
- `ReminderReceiver.kt` — BroadcastReceiver for scheduled alarms, shows notification and speaks reminder via TTS
- `AiParser` — calls OpenAI-compatible API, returns structured appointment data

## How it works

1. User taps "Hablar de mi cita" and speaks
2. App sends speech text to AI (MiMo-V2.5 via OpenCode Go)
3. AI extracts: date, time, reason, place, alertMinutes
4. If anything is missing, AI asks by voice; user answers by voice
5. When all data is complete, shows confirmation dialog
6. On confirm, saves appointment and schedules alarm

## Required data for each appointment

- Date (YYYY-MM-DD)
- Time (HH:MM)
- Reason (doctor, dentist, etc.)
- Place (hospital, clinic, etc.)
- Alert minutes before (default: 60)

## Build-time configuration

Create `android/secrets.properties`:

```properties
AI_API_KEY=your_key_here
AI_ENDPOINT=https://opencode.ai/zen/go/v1/chat/completions
AI_MODEL=mimo-v2.5
```

## Dependencies

- Jetpack Compose (Material 3)
- OkHttp for API calls
- Android SpeechRecognizer for voice input
- Android TextToSpeech for voice responses
- Android AlarmManager + NotificationManager for reminders
