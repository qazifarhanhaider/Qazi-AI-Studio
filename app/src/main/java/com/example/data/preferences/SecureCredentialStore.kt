package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "qazi_studio_prefs")

class SecureCredentialStore(context: Context) {
    private val appContext = context.applicationContext
    private val keyPrefs = appContext.getSharedPreferences("qazi_local_provider_keys", Context.MODE_PRIVATE)

    private val langKey = stringPreferencesKey("ui_language")
    private val activeProjectKey = stringPreferencesKey("active_project_id")

    val languageFlow: Flow<String> = appContext.studioDataStore.data.map { prefs ->
        prefs[langKey] ?: "en"
    }

    val activeProjectIdFlow: Flow<String> = appContext.studioDataStore.data.map { prefs ->
        prefs[activeProjectKey] ?: ""
    }

    suspend fun setLanguage(code: String) {
        appContext.studioDataStore.edit { prefs ->
            prefs[langKey] = if (code == "ur") "ur" else "en"
        }
    }

    suspend fun setActiveProjectId(projectId: String) {
        appContext.studioDataStore.edit { prefs ->
            prefs[activeProjectKey] = projectId
        }
    }

    // API keys are strictly stored locally on device, never synced to Firestore or source code.
    fun saveProviderApiKey(providerId: String, apiKey: String) {
        keyPrefs.edit().putString("key_$providerId", apiKey.trim()).apply()
    }

    fun getProviderApiKey(providerId: String): String {
        return keyPrefs.getString("key_$providerId", "").orEmpty()
    }

    fun hasProviderApiKey(providerId: String): Boolean {
        return getProviderApiKey(providerId).isNotBlank()
    }
}
