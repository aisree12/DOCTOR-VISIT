package com.example.ui

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.data.CloudflareApiClient
import com.example.data.StaffSessionVault

/**
 * Runs independently of the app UI. It re-reads the licence from the server before
 * notifying; local scheduling never decides whether a clinic licence is active.
 */
class TrialReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val clinicId = inputData.getString(KEY_CLINIC_ID).orEmpty()
        val threshold = inputData.getInt(KEY_THRESHOLD, 0)
        if (clinicId.isBlank() || threshold !in REMINDER_DAYS) return Result.failure()

        val session = StaffSessionVault(applicationContext).loadForBackground()
            ?: return Result.success()
        if (session.hospitalId != clinicId) return Result.success()

        val apiBase = BuildConfig.DOCTOR_VISIT_API_BASE_URL
        if (apiBase.isBlank()) return Result.retry()

        val status = CloudflareApiClient(apiBase).fetchLicenseStatus(session.token)
            .getOrElse { return Result.retry() }
        if (status.status != "TRIAL") return Result.success()

        val nextThreshold = when (threshold) { 15 -> 7; 7 -> 3; else -> 0 }
        return when {
            status.daysRemaining in (nextThreshold + 1)..threshold -> {
                TrialReminderNotifier.notifyIfDue(applicationContext, clinicId, status, threshold)
                Result.success()
            }
            status.daysRemaining > threshold -> Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        const val KEY_CLINIC_ID = "clinic_id"
        const val KEY_THRESHOLD = "threshold_days"
        val REMINDER_DAYS = setOf(15, 7, 3)
    }
}
