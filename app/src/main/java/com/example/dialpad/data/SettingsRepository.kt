package com.example.dialpad.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED black")
}

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultSimAccountId: String? = null,
    val autoTouchLockEnabled: Boolean = false,
    val autoRecordCalls: Boolean = false
)

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadSettings(): AppSettings {
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
        val defaultSimId = prefs.getString(KEY_DEFAULT_SIM_ID, null)
        val autoTouchLock = prefs.getBoolean(KEY_AUTO_TOUCH_LOCK, false)
        val autoRecord = prefs.getBoolean(KEY_AUTO_RECORD_CALLS, false)
        return AppSettings(
            themeMode = themeMode,
            defaultSimAccountId = defaultSimId,
            autoTouchLockEnabled = autoTouchLock,
            autoRecordCalls = autoRecord
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
        _settings.update { it.copy(themeMode = mode) }
    }

    fun setDefaultSimAccountId(accountId: String?) {
        prefs.edit {
            if (accountId == null) remove(KEY_DEFAULT_SIM_ID)
            else putString(KEY_DEFAULT_SIM_ID, accountId)
        }
        _settings.update { it.copy(defaultSimAccountId = accountId) }
    }

    fun setAutoTouchLockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_TOUCH_LOCK, enabled) }
        _settings.update { it.copy(autoTouchLockEnabled = enabled) }
    }

    fun setAutoRecordCalls(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_RECORD_CALLS, enabled) }
        _settings.update { it.copy(autoRecordCalls = enabled) }
    }

    companion object {
        private const val PREFS_NAME = "opendial_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DEFAULT_SIM_ID = "default_sim_id"
        private const val KEY_AUTO_TOUCH_LOCK = "auto_touch_lock"
        private const val KEY_AUTO_RECORD_CALLS = "auto_record_calls"
    }
}
