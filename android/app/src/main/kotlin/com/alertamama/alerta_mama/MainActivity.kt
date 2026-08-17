package com.alertamama.alerta_mama

import android.Manifest
import android.util.Log
import android.widget.Toast
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Appointment(val id: Long, val date: LocalDate, val time: LocalTime, val reason: String, val place: String, val alertMinutes: Int = 60) {
    val startsAt: LocalDateTime get() = LocalDateTime.of(date, time)
    fun json() = JSONObject().apply { put("id", id); put("date", date.toString()); put("time", time.toString()); put("reason", reason); put("place", place); put("alertMinutes", alertMinutes) }
    companion object { fun fromJson(o: JSONObject) = Appointment(o.getLong("id"), LocalDate.parse(o.getString("date")), LocalTime.parse(o.getString("time")), o.optString("reason"), o.optString("place"), o.optInt("alertMinutes", 60)) }
}

data class AiResult(val date: LocalDate?, val hour: Int?, val minute: Int?, val reason: String, val place: String, val alertMinutes: Int?, val question: String?)

class MainActivity : ComponentActivity() {
    private lateinit var speech: SpeechRecognizer
    private lateinit var tts: TextToSpeech
    private val prefs by lazy { getSharedPreferences("alerta_mama", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderReceiver.createChannel(this)
        tts = TextToSpeech(this) { tts.language = Locale("es", "ES") }
        speech = SpeechRecognizer.createSpeechRecognizer(this)
        setContent { AlertaMamaApp() }
    }

    override fun onDestroy() { speech.destroy(); tts.shutdown(); super.onDestroy() }

    private fun listen(onText: (String) -> Unit) {
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle) { onText(results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()) }
            override fun onError(error: Int) { }
            override fun onReadyForSpeech(params: Bundle) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle) = Unit
            override fun onEvent(eventType: Int, params: Bundle) = Unit
        })
        speech.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES"); putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM) })
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun AlertaMamaApp() {
        val context = LocalContext.current
        var appointments by remember { mutableStateOf(loadAppointments()) }
        var listening by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var clarification by remember { mutableStateOf<Pair<String, String>?>(null) }
        var confirmation by remember { mutableStateOf<AiResult?>(null) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) { listening = true; listen { listening = false; parse(it, { busy = it }, { clarification = it }, { confirmation = it }) } } }

        fun startListening() { if (ActivityCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.RECORD_AUDIO) else { listening = true; listen { listening = false; parse(it, { busy = it }, { clarification = it }, { confirmation = it }) } } }

        Scaffold(topBar = { TopAppBar(title = { Text("Alerta Mamá") }) }) { padding ->
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Spacer(Modifier.height(8.dp)); Text("¿Qué cita tiene?", style = MaterialTheme.typography.headlineMedium); Text("Toque el botón y hable", style = MaterialTheme.typography.titleMedium) }
                item { Button(onClick = { startListening() }, modifier = Modifier.fillMaxWidth().height(68.dp), enabled = !busy && !listening) { Text("🎙", style = MaterialTheme.typography.headlineLarge); Spacer(Modifier.width(12.dp)); Text(if (listening) "Escuchando..." else "Hablar de mi cita", style = MaterialTheme.typography.titleLarge) } }
                item { Text("Necesito: fecha, hora, motivo, lugar y cuánto tiempo antes avisar", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                item { Text("Mis próximas citas", style = MaterialTheme.typography.titleLarge) }
                if (appointments.isEmpty()) item { Card(Modifier.fillMaxWidth()) { Text("Todavía no hay citas guardadas.", Modifier.padding(20.dp)) } }
                items(appointments) { appointment -> AppointmentCard(appointment) { appointments = appointments.filterNot { it.id == appointment.id }; saveAppointments(appointments); ReminderReceiver.cancel(context, appointment.id) } }
                item { Spacer(Modifier.height(20.dp)) }
            }
            if (busy) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 4.dp, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Procesando su cita...", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
        }
        if (confirmation != null) ConfirmationDialog(confirmation!!, { confirmation = null }) { result -> val a = Appointment(System.currentTimeMillis(), result.date!!, LocalTime.of(result.hour!!, result.minute!!), result.reason, result.place, result.alertMinutes ?: 60); appointments = (appointments + a).sortedBy { it.startsAt }; saveAppointments(appointments); ReminderReceiver.schedule(context, a, a.alertMinutes); tts.speak("Cita guardada para el ${display(a)}. Le aviso ${a.alertMinutes} minutos antes.", TextToSpeech.QUEUE_FLUSH, null, "saved"); confirmation = null }
        clarification?.let { (question, original) -> LaunchedEffect(question) { tts.speak(question, TextToSpeech.QUEUE_FLUSH, null, "clarify") }; ClarificationDialog(question, { answer -> clarification = null; parse("$original. Aclaración: $answer", { busy = it }, { clarification = it }, { confirmation = it }) }) { clarification = null } }
    }

    private fun parse(input: String, setBusy: (Boolean) -> Unit, ask: (Pair<String, String>) -> Unit, confirm: (AiResult) -> Unit) {
        lifecycleScope.launch {
            try {
                Log.d("AlertaMama", "Parsing: $input")
                kotlinx.coroutines.delay(2000)
                setBusy(true)
                val result = withContext(Dispatchers.IO) { AiParser.parse(input, prefs) }
                Log.d("AlertaMama", "AI result: $result")
                val missing = mutableListOf<String>()
                if (result.date == null) missing.add("la fecha")
                if (result.hour == null || result.minute == null) missing.add("la hora")
                if (result.reason.isBlank()) missing.add("el motivo")
                if (result.place.isBlank()) missing.add("el lugar")
                if (result.alertMinutes == null) missing.add("cuánto tiempo antes avisar")
                if (missing.isNotEmpty()) {
                    ask("¿Me puede decir ${missing.joinToString(", ")}?" to input)
                } else {
                    confirm(result)
                }
            } catch (e: Exception) {
                Log.e("AlertaMama", "Parse error", e)
                withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show() }
            }
            finally { setBusy(false) }
        }
    }

    private fun loadAppointments(): List<Appointment> { val array = JSONArray(prefs.getString("appointments", "[]")); return (0 until array.length()).map { Appointment.fromJson(array.getJSONObject(it)) }.filter { it.startsAt.isAfter(LocalDateTime.now().minusDays(1)) }.sortedBy { it.startsAt } }
    private fun saveAppointments(value: List<Appointment>) { prefs.edit().putString("appointments", JSONArray(value.map { it.json() }).toString()).apply() }
    private fun display(a: Appointment) = a.startsAt.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'a las' HH:mm", Locale("es", "ES")))

    @Composable private fun AppointmentCard(a: Appointment, delete: () -> Unit) { Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(display(a), style = MaterialTheme.typography.titleMedium); if (a.reason.isNotBlank()) Text(a.reason); if (a.place.isNotBlank()) Text(a.place); Text("Aviso: ${a.alertMinutes} minutos antes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton(onClick = delete) { Text("✕") } } } }
    @Composable private fun ConfirmationDialog(r: AiResult, close: () -> Unit, save: (AiResult) -> Unit) { AlertDialog(onDismissRequest = close, title = { Text("¿Está correcto?") }, text = { Column { Text("${r.date!!.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale("es")))} a las ${"%02d:%02d".format(r.hour, r.minute)}", style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(8.dp)); Text("Motivo: ${r.reason}"); Text("Lugar: ${r.place}"); Text("Aviso: ${r.alertMinutes} minutos antes") } }, confirmButton = { Button(onClick = { save(r) }) { Text("Guardar") } }, dismissButton = { OutlinedButton(onClick = close) { Text("Corregir") } }) }
    @Composable private fun ClarificationDialog(question: String, submit: (String) -> Unit, close: () -> Unit) {
        var listening by remember { mutableStateOf(false) }
        val localSpeech = remember { SpeechRecognizer.createSpeechRecognizer(this@MainActivity) }
        DisposableEffect(Unit) { onDispose { localSpeech.destroy() } }
        LaunchedEffect(Unit) { tts.speak(question, TextToSpeech.QUEUE_FLUSH, null, "clarify") }
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Necesito confirmar") },
            text = { Column { Text(question, style = MaterialTheme.typography.bodyLarge); Spacer(Modifier.height(12.dp)); if (listening) Text("Escuchando...", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge) } },
            confirmButton = { Button(onClick = { if (!listening) { listening = true; localSpeech.setRecognitionListener(object : RecognitionListener { override fun onResults(results: Bundle) { val r = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty(); listening = false; if (r.isNotBlank()) submit(r) }; override fun onError(error: Int) { listening = false }; override fun onReadyForSpeech(params: Bundle) = Unit; override fun onBeginningOfSpeech() = Unit; override fun onRmsChanged(rmsdB: Float) = Unit; override fun onBufferReceived(buffer: ByteArray) = Unit; override fun onEndOfSpeech() = Unit; override fun onPartialResults(partialResults: Bundle) = Unit; override fun onEvent(eventType: Int, params: Bundle) = Unit }); localSpeech.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES"); putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM) }) } }) { Text("🎙", style = MaterialTheme.typography.headlineSmall); Spacer(Modifier.width(8.dp)); Text(if (listening) "Escuchando..." else "Hablar") } },
            dismissButton = { OutlinedButton(onClick = close) { Text("Cancelar") } }
        )
    }
}

object AiParser {
    private val client = OkHttpClient.Builder().connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS).readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build()
    fun parse(input: String, prefs: android.content.SharedPreferences): AiResult {
        val key = prefs.getString("apiKey", BuildConfig.AI_API_KEY).orEmpty(); require(key.isNotBlank()) { "Falta la API key" }
        val today = LocalDate.now().toString(); val model = prefs.getString("model", BuildConfig.AI_MODEL) ?: BuildConfig.AI_MODEL; val endpoint = prefs.getString("endpoint", BuildConfig.AI_ENDPOINT) ?: BuildConfig.AI_ENDPOINT
        Log.d("AlertaMama", "Calling AI: endpoint=$endpoint model=$model")
        val systemPrompt = """Hoy es $today. Eres una asistente amable de citas para una señora mayor.

Extrae TODOS estos datos del mensaje. Si falta alguno, pregunta SOLO por los que faltan.

Datos requeridos:
- date: fecha en formato YYYY-MM-DD
- hour: hora 0-23
- minute: minutos 0-59
- reason: motivo de la cita (doctor, dentista, peluquería, etc.)
- place: lugar de la cita
- alertMinutes: cuántos minutos antes avisar (si no lo dice, asume 60)
- question: pregunta breve si falta algo, o null si tienes todo

REGLAS:
1. Si falta fecha u hora, reason, place o alertMinutes, pon question con una pregunta corta.
2. Si el usuario dice "doctor" o "dentista", ponlo en reason.
3. Si el usuario no dice cuánto tiempo antes, usa alertMinutes=60.
4. Devuelve SOLO JSON válido, nada más."""

        val payload = JSONObject().apply { put("model", model); put("temperature", 0); put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt)).put(JSONObject().put("role", "user").put("content", input))) }
        val request = Request.Builder().url(endpoint).header("Authorization", "Bearer $key").post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string() ?: ""
            Log.d("AlertaMama", "AI response: code=${response.code} body=$body")
            require(response.isSuccessful) { "La IA respondió con error ${response.code}: $body" }
            val content = JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            Log.d("AlertaMama", "AI content: $content")
            val cleanContent = content.replace(Regex("^```json\\s*"), "").replace(Regex("\\s*```$"), "").trim()
            Log.d("AlertaMama", "AI clean: $cleanContent")
            val json = JSONObject(cleanContent)
            return AiResult(
                json.optString("date").takeIf { it.isNotBlank() && it != "null" }?.let { LocalDate.parse(it) },
                if (json.isNull("hour")) null else json.getInt("hour"),
                if (json.isNull("minute")) null else json.getInt("minute"),
                json.optString("reason").orEmpty(),
                json.optString("place").orEmpty(),
                if (json.isNull("alertMinutes")) null else json.optInt("alertMinutes"),
                json.optString("question").takeIf { it.isNotBlank() && it != "null" }
            )
        }
    }
}
