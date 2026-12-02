package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import java.util.Locale

data class AlertPlaybackResult(
    val audiblePlayed: Boolean,
    val voiceSpoken: Boolean,
    val notificationPosted: Boolean,
    val fallbackBannerNeeded: Boolean,
    val kannadaTtsAvailable: Boolean
)

object QueueAlertNotifier {
    const val CHANNEL_ID = "doctor_appointments_queue_alerts"
    const val KANNADA_VOICE_ALERT_MESSAGE =
        "ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ."

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Queue Turn Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for next 3 waiting patients in DOCTOR APPOINTMENTS"
                enableVibration(true)
                setSound(soundUri, attrs)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postQueueAlertNotification(
        context: Context,
        queueNumber: Int,
        patientName: String,
        bookingRef: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        return try {
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("DOCTOR APPOINTMENTS • Q-$queueNumber")
                .setContentText("$patientName — $KANNADA_VOICE_ALERT_MESSAGE")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Q-$queueNumber ($bookingRef) • $patientName\n$KANNADA_VOICE_ALERT_MESSAGE")
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(bookingRef.hashCode(), notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun playNotificationChime(context: Context): Boolean {
        val ringtonePlayed = try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (ringtone != null) {
                ringtone.play()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
        if (ringtonePlayed) return true

        return try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
            true
        } catch (_: Exception) {
            false
        }
    }
}

class VoiceAnnouncementManager(context: Context) {
    private val appContext = context.applicationContext
    @Volatile
    private var ttsReady = false
    @Volatile
    private var kannadaSupported = false
    @Volatile
    private var pendingSpeakWhenReady = false

    private var tts: TextToSpeech? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val knLocale = Locale("kn", "IN")
                    val langStatus = engine.setLanguage(knLocale)
                    kannadaSupported = langStatus != TextToSpeech.LANG_MISSING_DATA &&
                        langStatus != TextToSpeech.LANG_NOT_SUPPORTED
                    engine.setSpeechRate(0.92f)
                    ttsReady = true
                    if (pendingSpeakWhenReady && kannadaSupported) {
                        pendingSpeakWhenReady = false
                        speakInternal(QueueAlertNotifier.KANNADA_VOICE_ALERT_MESSAGE)
                    }
                }
            }
        } catch (_: Exception) {
            ttsReady = false
            kannadaSupported = false
        }
    }

    fun isKannadaTtsAvailable(): Boolean = kannadaSupported

    fun announceQueueAlert(
        queueNumber: Int,
        patientName: String,
        bookingRef: String,
        voiceEnabled: Boolean
    ): AlertPlaybackResult {
        val notificationPosted = QueueAlertNotifier.postQueueAlertNotification(
            appContext,
            queueNumber = queueNumber,
            patientName = patientName,
            bookingRef = bookingRef
        )
        if (!voiceEnabled) {
            return AlertPlaybackResult(
                audiblePlayed = false,
                voiceSpoken = false,
                notificationPosted = notificationPosted,
                fallbackBannerNeeded = true,
                kannadaTtsAvailable = kannadaSupported
            )
        }

        val chimePlayed = QueueAlertNotifier.playNotificationChime(appContext)
        val spoken = when {
            ttsReady && kannadaSupported -> speakInternal(QueueAlertNotifier.KANNADA_VOICE_ALERT_MESSAGE)
            !ttsReady -> {
                pendingSpeakWhenReady = true
                false
            }
            else -> false
        }

        return AlertPlaybackResult(
            audiblePlayed = chimePlayed || spoken,
            voiceSpoken = spoken,
            notificationPosted = notificationPosted,
            fallbackBannerNeeded = !spoken,
            kannadaTtsAvailable = kannadaSupported
        )
    }

    private fun speakInternal(message: String): Boolean {
        return try {
            val code = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "queue_alert_${System.currentTimeMillis()}")
            code == TextToSpeech.SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
            // Safe cleanup
        }
        tts = null
        ttsReady = false
    }
}
