package com.mani.envelopex.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mani.envelopex.domain.model.RolloverRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val rolloverRule: RolloverRule = RolloverRule.CARRY,
    val appLockEnabled: Boolean = false,
    val creditDay: Int = 1,
)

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
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.themeMode] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.dynamicColor] = enabled }
    }

    suspend fun setRolloverRule(rule: RolloverRule) {
        dataStore.edit { it[Keys.rolloverRule] = rule.name }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.appLock] = enabled }
    }

    suspend fun setCreditDay(day: Int) {
        dataStore.edit { it[Keys.creditDay] = day.coerceIn(1, 31) }
    }
}
