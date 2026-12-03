package com.example.data

import android.content.Context
import com.example.BuildConfig

/**
 * One installation is permanently bound to one hospital Worker.
 * Switching servers is intentionally not exposed after setup, preventing local records
 * and unsent uploads from being attributed to a different hospital.
 */
object ClinicServerPreferences {
    private const val PREFS = "doctor_appointment_server"
    private const val KEY_URL = "worker_base_url"

    fun selectedBaseUrl(context: Context): String {
        val saved = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URL, null)
        return saved ?: BuildConfig.DOCTOR_VISIT_API_BASE_URL.trim().trimEnd('/')
    }

    fun hasExplicitSelection(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URL, null).orEmpty().isNotBlank()

    fun save(context: Context, normalizedUrl: String) {
        require(ClinicServerAddress.normalize(normalizedUrl).getOrThrow() == normalizedUrl)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_URL, normalizedUrl).apply()
    }

    /**
     * Keep legacy files in place only when this device remains on its original build-time
     * server. Every other Worker gets its own private files directory.
     */
    fun localPartitionKey(context: Context): String {
        val selected = selectedBaseUrl(context)
        val legacy = BuildConfig.DOCTOR_VISIT_API_BASE_URL.trim().trimEnd('/')
        return if (selected.isNotBlank() && selected == legacy) {
            "legacy"
        } else {
            ClinicServerAddress.localPartitionKey(selected)
        }
    }
}
