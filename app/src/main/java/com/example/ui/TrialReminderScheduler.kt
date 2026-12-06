package com.example.ui

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.ClinicLicenseStatus
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Schedules informational reminders from the server's own clock and expiry timestamp.
 * WorkManager can deliver these while the app process is closed. The worker always
 * checks the current server licence before displaying anything.
 */
object TrialReminderScheduler {
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun sync(context: Context, clinicId: String, status: ClinicLicenseStatus) {
        if (clinicId.isBlank() || status.status != "TRIAL" ||
            status.expiresAt.isNullOrBlank() || status.serverTime.isBlank()
        ) {
            cancel(context, clinicId)
            return
        }

        val expiry = parseServerTimestamp(status.expiresAt) ?: return
        val serverNow = parseServerTimestamp(status.serverTime) ?: return
        val workManager = WorkManager.getInstance(context.applicationContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        TrialReminderWorker.REMINDER_DAYS.forEach { threshold ->
            val name = workName(clinicId, threshold)
            if (status.daysRemaining < threshold) {
                workManager.cancelUniqueWork(name)
            } else {
                // daysRemaining is calculated with CEIL on the server. A 15-day
                // reminder begins when the remaining duration first enters 15 days.
                val delay = (expiry - serverNow - ((threshold - 1L) * DAY_MS))
                    .coerceAtLeast(0L)
                val request = OneTimeWorkRequestBuilder<TrialReminderWorker>()
                    .setInputData(workDataOf(
                        TrialReminderWorker.KEY_CLINIC_ID to clinicId,
                        TrialReminderWorker.KEY_THRESHOLD to threshold
                    ))
                    .setConstraints(constraints)
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                    .build()
                workManager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
            }
        }
    }

    fun cancel(context: Context, clinicId: String) {
        if (clinicId.isBlank()) return
        TrialReminderWorker.REMINDER_DAYS.forEach { threshold ->
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(workName(clinicId, threshold))
        }
    }

    private fun workName(clinicId: String, threshold: Int) =
        "clinic_trial_reminder_${clinicId}_${threshold}"

    private fun parseServerTimestamp(value: String): Long? = try {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        formatter.parse(value.take(19))?.time
    } catch (_: Exception) {
        null
    }
}
