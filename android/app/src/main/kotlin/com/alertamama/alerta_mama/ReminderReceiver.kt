package com.alertamama.alerta_mama

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val message = intent.getStringExtra("message") ?: "Tiene una cita ahora."
        createChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Recordatorio de cita")
            .setContentText(message).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        context.getSystemService(NotificationManager::class.java).notify(intent.getIntExtra("id", 0), notification)
        lateinit var speaker: TextToSpeech
        speaker = TextToSpeech(context) { if (it == TextToSpeech.SUCCESS) speaker.speak(message, TextToSpeech.QUEUE_FLUSH, null, "appointment") }
        speaker.setLanguage(Locale("es", "ES"))
        speaker.speak(message, TextToSpeech.QUEUE_FLUSH, null, "appointment")
    }

    companion object {
        private const val CHANNEL_ID = "citas"
        fun createChannel(context: Context) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL_ID, "Citas", NotificationManager.IMPORTANCE_HIGH).apply { description = "Avisos de citas" }) }
        fun schedule(context: Context, appointment: Appointment, minutesBefore: Int) {
            val trigger = appointment.startsAt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - minutesBefore * 60_000L
            if (trigger <= System.currentTimeMillis()) return
            val intent = Intent(context, ReminderReceiver::class.java).apply { putExtra("id", appointment.id.toInt()); putExtra("message", "Hoy tiene ${appointment.reason.ifBlank { "una cita" }} a las ${appointment.time}") }
            val pending = PendingIntent.getBroadcast(context, appointment.id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        }
        fun cancel(context: Context, id: Long) { PendingIntent.getBroadcast(context, id.toInt(), Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { context.getSystemService(AlarmManager::class.java).cancel(it) } }
    }
}
