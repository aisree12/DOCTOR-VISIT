package com.example.ui

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.ClinicLicenseStatus

/**
 * Trial reminders are informational only. The server remains the sole authority
 * for expiry and access enforcement; local preferences only prevent duplicate alerts.
 */
object TrialReminderNotifier {
    private const val CHANNEL_ID = "clinic_trial_reminders"
    private const val PREFS = "clinic_trial_reminder_delivery"

    fun needsNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED

    fun notifyIfDue(
        context: Context,
        clinicId: String,
        status: ClinicLicenseStatus,
        reminderThreshold: Int = status.daysRemaining
    ) {
        val nextThreshold = when (reminderThreshold) {
            15 -> 7
            7 -> 3
            3 -> 0
            else -> return
        }
        // WorkManager can be delayed by Android battery optimisation. Allow the
        // reminder to arrive late within its own window, but never after the next one.
        if (clinicId.isBlank() || status.status != "TRIAL" ||
            status.daysRemaining !in (nextThreshold + 1)..reminderThreshold
        ) return
        if (needsNotificationPermission(context)) return

        val threshold = reminderThreshold
        val trialKey = status.startsAt?.takeIf { it.isNotBlank() }
            ?: status.expiresAt?.takeIf { it.isNotBlank() }
            ?: return
        val key = "${clinicId}_${trialKey}_${threshold}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(key, false)) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Clinic trial reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Reminders before the clinic free trial expires" }
            )
        }

        val title = "${status.daysRemaining} days left in your free trial"
        val text = "DOCTOR APPOINTMENT trial expires on ${status.expiresAt?.take(10) ?: "the date shown in Licence Status"}. Contact SVANAM SOFTS to continue without interruption."
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()

        manager.notify((clinicId + threshold).hashCode(), notification)
        prefs.edit().putBoolean(key, true).apply()
    }
}
