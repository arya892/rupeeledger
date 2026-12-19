package com.personal.rupeeledger.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personal.rupeeledger.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rupee_ledger_prefs")

data class AppPreferencesState(
    val onboardingCompleted: Boolean = false,
    val profileName: String = "",
    val currencySymbol: String = "₹",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLockEnabled: Boolean = false,
    val autoDetectEnabled: Boolean = true,
    val autoRecordHighConfidence: Boolean = false,
    val detectUpiApps: Boolean = true,
    val detectBankSms: Boolean = true,
    val detectRewardApps: Boolean = true,
    val duplicateWindowMinutes: Int = 5,
    val mothersSavingsLabel: String = "Mother's Savings",
    val mySavingsLabel: String = "My Savings"
)

class UserPreferences(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val AUTO_DETECT_ENABLED = booleanPreferencesKey("auto_detect_enabled")
        val AUTO_RECORD_HIGH = booleanPreferencesKey("auto_record_high_confidence")
        val DETECT_UPI = booleanPreferencesKey("detect_upi_apps")
        val DETECT_SMS = booleanPreferencesKey("detect_bank_sms")
        val DETECT_REWARDS = booleanPreferencesKey("detect_reward_apps")
        val DUP_WINDOW_MIN = intPreferencesKey("duplicate_window_minutes")
        val MOTHERS_SAVINGS_LABEL = stringPreferencesKey("mothers_savings_label")
        val MY_SAVINGS_LABEL = stringPreferencesKey("my_savings_label")
    }

    val preferencesFlow: Flow<AppPreferencesState> = context.dataStore.data.map { prefs ->
        AppPreferencesState(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            profileName = prefs[Keys.PROFILE_NAME] ?: "",
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "₹",
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            autoDetectEnabled = prefs[Keys.AUTO_DETECT_ENABLED] ?: true,
            autoRecordHighConfidence = prefs[Keys.AUTO_RECORD_HIGH] ?: false,
            detectUpiApps = prefs[Keys.DETECT_UPI] ?: true,
            detectBankSms = prefs[Keys.DETECT_SMS] ?: true,
            detectRewardApps = prefs[Keys.DETECT_REWARDS] ?: true,
            duplicateWindowMinutes = prefs[Keys.DUP_WINDOW_MIN] ?: 5,
            mothersSavingsLabel = prefs[Keys.MOTHERS_SAVINGS_LABEL] ?: "Mother's Savings",
            mySavingsLabel = prefs[Keys.MY_SAVINGS_LABEL] ?: "My Savings"
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) = context.dataStore.edit {
        it[Keys.ONBOARDING_COMPLETED] = done
    }

    suspend fun setProfileName(name: String) = context.dataStore.edit {
        it[Keys.PROFILE_NAME] = name.trim()
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit {
        it[Keys.THEME_MODE] = mode.name
    }

    suspend fun setAppLockEnabled(enabled: Boolean) = context.dataStore.edit {
        it[Keys.APP_LOCK_ENABLED] = enabled
    }

    suspend fun setAutoDetectEnabled(enabled: Boolean) = context.dataStore.edit {
        it[Keys.AUTO_DETECT_ENABLED] = enabled
    }

    suspend fun setAutoRecordHighConfidence(enabled: Boolean) = context.dataStore.edit {
        it[Keys.AUTO_RECORD_HIGH] = enabled
    }

    suspend fun setDetectUpiApps(enabled: Boolean) = context.dataStore.edit {
        it[Keys.DETECT_UPI] = enabled
    }

    suspend fun setDetectBankSms(enabled: Boolean) = context.dataStore.edit {
        it[Keys.DETECT_SMS] = enabled
    }

    suspend fun setDetectRewardApps(enabled: Boolean) = context.dataStore.edit {
        it[Keys.DETECT_REWARDS] = enabled
    }

    suspend fun setDuplicateWindowMinutes(minutes: Int) = context.dataStore.edit {
        it[Keys.DUP_WINDOW_MIN] = minutes.coerceIn(1, 60)
    }

    suspend fun setSavingsLabels(mothersLabel: String, myLabel: String) = context.dataStore.edit {
        if (mothersLabel.isNotBlank()) it[Keys.MOTHERS_SAVINGS_LABEL] = mothersLabel.trim()
        if (myLabel.isNotBlank()) it[Keys.MY_SAVINGS_LABEL] = myLabel.trim()
    }

    suspend fun setCurrencySymbol(symbol: String) = context.dataStore.edit {
        if (symbol.isNotBlank()) it[Keys.CURRENCY_SYMBOL] = symbol.trim()
    }
}
