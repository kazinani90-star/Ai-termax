package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "runner_settings")

data class RunnerSettings(
    val timeoutSeconds: Int = 120,
    val backgroundExecution: Boolean = true,
    val autoAnalyzeOnUpload: Boolean = true,
    val strictSecurityGuard: Boolean = true,
    val autoStageInTermux: Boolean = true
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val BACKGROUND_EXECUTION = booleanPreferencesKey("background_execution")
        val AUTO_ANALYZE_ON_UPLOAD = booleanPreferencesKey("auto_analyze_on_upload")
        val STRICT_SECURITY_GUARD = booleanPreferencesKey("strict_security_guard")
        val AUTO_STAGE_IN_TERMUX = booleanPreferencesKey("auto_stage_in_termux")
    }

    val settingsFlow: Flow<RunnerSettings> = context.dataStore.data.map { prefs ->
        RunnerSettings(
            timeoutSeconds = prefs[Keys.TIMEOUT_SECONDS] ?: 120,
            backgroundExecution = prefs[Keys.BACKGROUND_EXECUTION] ?: true,
            autoAnalyzeOnUpload = prefs[Keys.AUTO_ANALYZE_ON_UPLOAD] ?: true,
            strictSecurityGuard = prefs[Keys.STRICT_SECURITY_GUARD] ?: true,
            autoStageInTermux = prefs[Keys.AUTO_STAGE_IN_TERMUX] ?: true
        )
    }

    suspend fun setTimeoutSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.TIMEOUT_SECONDS] = seconds.coerceIn(30, 600) }
    }

    suspend fun setBackgroundExecution(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_EXECUTION] = enabled }
    }

    suspend fun setAutoAnalyzeOnUpload(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_ANALYZE_ON_UPLOAD] = enabled }
    }

    suspend fun setStrictSecurityGuard(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STRICT_SECURITY_GUARD] = enabled }
    }

    suspend fun setAutoStageInTermux(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_STAGE_IN_TERMUX] = enabled }
    }
}
