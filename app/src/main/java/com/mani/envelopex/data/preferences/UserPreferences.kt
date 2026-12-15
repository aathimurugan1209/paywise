package com.mani.envelopex.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mani.envelopex.data.sync.SyncedSettings
import com.mani.envelopex.domain.model.RolloverRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val rolloverRule: RolloverRule = RolloverRule.CARRY,
    val appLockEnabled: Boolean = false,
    val creditDay: Int = 1,
    /** Local-only users can complete the first-launch sign-in gate without an account. */
    val accountGateCompleted: Boolean = false,
    val accountEmail: String? = null,
    val accountName: String? = null,
    val lastSyncedAt: Long? = null,
    val settingsUpdatedAt: Long = 0L,
) {
    val isSignedIn: Boolean get() = !accountEmail.isNullOrBlank()
}

val Context.envelopeXDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "envelopex_preferences"
)

class PreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val rolloverRule = stringPreferencesKey("rollover_rule")
        val appLock = booleanPreferencesKey("app_lock")
        val creditDay = intPreferencesKey("credit_day")
        val accountGateCompleted = booleanPreferencesKey("account_gate_completed")
        val accountEmail = stringPreferencesKey("account_email")
        val accountName = stringPreferencesKey("account_name")
        val lastSyncedAt = longPreferencesKey("last_synced_at")
        val settingsUpdatedAt = longPreferencesKey("settings_updated_at")
    }

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            UserPreferences(
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.themeMode] ?: ThemeMode.SYSTEM.name)
                }.getOrDefault(ThemeMode.SYSTEM),
                dynamicColor = prefs[Keys.dynamicColor] ?: true,
                rolloverRule = runCatching {
                    RolloverRule.valueOf(prefs[Keys.rolloverRule] ?: RolloverRule.CARRY.name)
                }.getOrDefault(RolloverRule.CARRY),
                appLockEnabled = prefs[Keys.appLock] ?: false,
                creditDay = (prefs[Keys.creditDay] ?: 1).coerceIn(1, 31),
                accountGateCompleted = prefs[Keys.accountGateCompleted] ?: false,
                accountEmail = prefs[Keys.accountEmail]?.takeIf { it.isNotBlank() },
                accountName = prefs[Keys.accountName]?.takeIf { it.isNotBlank() },
                lastSyncedAt = prefs[Keys.lastSyncedAt]?.takeIf { it > 0L },
                settingsUpdatedAt = prefs[Keys.settingsUpdatedAt] ?: 0L,
            )
        }

    suspend fun preferencesSnapshot(): UserPreferences = preferences.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit {
            it[Keys.themeMode] = mode.name
            it[Keys.settingsUpdatedAt] = System.currentTimeMillis()
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit {
            it[Keys.dynamicColor] = enabled
            it[Keys.settingsUpdatedAt] = System.currentTimeMillis()
        }
    }

    suspend fun setRolloverRule(rule: RolloverRule) {
        dataStore.edit {
            it[Keys.rolloverRule] = rule.name
            it[Keys.settingsUpdatedAt] = System.currentTimeMillis()
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.appLock] = enabled }
    }

    suspend fun setCreditDay(day: Int) {
        dataStore.edit {
            it[Keys.creditDay] = day.coerceIn(1, 31)
            it[Keys.settingsUpdatedAt] = System.currentTimeMillis()
        }
    }

    // ------------------------------------------------------------- account state

    suspend fun markAccountGateCompleted() {
        dataStore.edit { it[Keys.accountGateCompleted] = true }
    }

    suspend fun setSignedInAccount(email: String, name: String?) {
        dataStore.edit {
            it[Keys.accountEmail] = email
            if (name != null) it[Keys.accountName] = name
            it[Keys.accountGateCompleted] = true
        }
    }

    suspend fun signOut() {
        dataStore.edit {
            it.remove(Keys.accountEmail)
            it.remove(Keys.accountName)
            // Keep lastSyncedAt so the user can see when the last backup happened.
        }
    }

    suspend fun setLastSyncedAt(timestamp: Long) {
        dataStore.edit { it[Keys.lastSyncedAt] = timestamp }
    }

    /** Applies settings chosen on another device without re-stamping settingsUpdatedAt. */
    suspend fun applySyncedSettings(settings: SyncedSettings) {
        dataStore.edit {
            it[Keys.themeMode] = runCatching {
                ThemeMode.valueOf(settings.themeMode)
            }.getOrDefault(ThemeMode.SYSTEM).name
            it[Keys.dynamicColor] = settings.dynamicColor
            it[Keys.rolloverRule] = runCatching {
                RolloverRule.valueOf(settings.rolloverRule)
            }.getOrDefault(RolloverRule.CARRY).name
            it[Keys.creditDay] = settings.creditDay.coerceIn(1, 31)
            it[Keys.settingsUpdatedAt] = settings.updatedAt
        }
    }
}
