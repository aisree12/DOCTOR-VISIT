package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.languageDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "doctor_visit_prefs"
)

class LanguagePreferences(private val context: Context) {

    private val keyLanguage = stringPreferencesKey("selected_language")
    private val keyOnboardingDone = booleanPreferencesKey("language_selected_once")
    private val keyVoiceAlertsEnabled = booleanPreferencesKey("voice_alerts_enabled")

    val selectedLanguage: Flow<AppLanguage> = context.languageDataStore.data.map { prefs ->
        when (prefs[keyLanguage]) {
            AppLanguage.KANNADA.code -> AppLanguage.KANNADA
            AppLanguage.HINDI.code -> AppLanguage.HINDI
            else -> AppLanguage.ENGLISH
        }
    }

    val hasChosenLanguage: Flow<Boolean> = context.languageDataStore.data.map { prefs ->
        prefs[keyOnboardingDone] ?: false
    }

    val voiceAlertsEnabled: Flow<Boolean> = context.languageDataStore.data.map { prefs ->
        prefs[keyVoiceAlertsEnabled] ?: true
    }

    suspend fun setLanguage(language: AppLanguage, markSelected: Boolean = true) {
        context.languageDataStore.edit { prefs ->
            prefs[keyLanguage] = language.code
            if (markSelected) {
                prefs[keyOnboardingDone] = true
            }
        }
    }

    suspend fun setVoiceAlertsEnabled(enabled: Boolean) {
        context.languageDataStore.edit { prefs ->
            prefs[keyVoiceAlertsEnabled] = enabled
        }
    }
}
