# VoiceRemind

**Voice-first Android app that helps older adults keep their medical appointments.** The user just speaks; an LLM understands the appointment (date, time, reason, place), asks follow-up questions by voice for anything missing, asks for confirmation, and schedules a configurable alarm.

**Stack:** Kotlin · Jetpack Compose · LLM (chat completions API) · speech-to-text and text-to-speech · Android alarms.

---

*Spanish documentation below / Documentación en español:*

App Android para que personas mayores no olviden sus citas médicas. Solo habla y la app guarda la cita con fecha, hora, motivo, lugar y aviso.

## Características

- Entrada 100% por voz (sin escribir)
- IA que entiende citas en español
- Pregunta por los datos que faltan (voz)
- Confirmación antes de guardar
- Recordatorios con alarma configurable
- Texto a voz para respuestas

## Requisitos

- Android 8.0+ (API 26)
- Cuenta en OpenCode Go (para la IA)
- Micrófono y conexión a internet

## Instalación

1. Clonar el repositorio
2. Crear `android/secrets.properties`:
   ```properties
   AI_API_KEY=tu_clave_opencode_go
   AI_ENDPOINT=https://opencode.ai/zen/go/v1/chat/completions
   AI_MODEL=mimo-v2.5
   ```
3. Compilar: `cd android && ./gradlew.bat assembleRelease`
4. Instalar: `adb install build/app/outputs/apk/release/app-release.apk`

## Uso

1. Tocar "Hablar de mi cita"
2. Decir la cita (ej: "Tengo cita mañana a las 8 con el doctor en el Hospital Regional")
3. La IA pregunta por lo que falta
4. Confirmar y guardar

## Tecnologías

- Kotlin + Jetpack Compose
- OpenCode Go (MiMo-V2.5)
- Android SpeechRecognizer / TextToSpeech
- AlarmManager + NotificationManager
