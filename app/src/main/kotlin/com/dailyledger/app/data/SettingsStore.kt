package com.dailyledger.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("preferences")

data class Preferences(
    val pinHash: String? = null,
    val followSystemTheme: Boolean = false,
    val failedAttempts: Int = 0,
    val lockedUntil: Long = 0,
    val biometric: Boolean = false,
)

/** Device preferences. The language is stored by AppCompat, the currency in the database. */
@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val pinHash = stringPreferencesKey("pin_hash")
    private val systemTheme = booleanPreferencesKey("system_theme")
    private val failed = intPreferencesKey("failed_attempts")
    private val lockedUntil = longPreferencesKey("locked_until")
    private val biometric = booleanPreferencesKey("biometric")

    val preferences = context.dataStore.data.map {
        Preferences(it[pinHash], it[systemTheme] ?: false, it[failed] ?: 0, it[lockedUntil] ?: 0, it[biometric] ?: false)
    }

    suspend fun current() = preferences.first()

    suspend fun setPinHash(hash: String?) {
        context.dataStore.edit {
            if (hash == null) {
                it.remove(pinHash)
                it.remove(biometric)
            } else {
                it[pinHash] = hash
            }
            it.remove(failed)
            it.remove(lockedUntil)
        }
    }

    suspend fun setFollowSystemTheme(value: Boolean) {
        context.dataStore.edit { it[systemTheme] = value }
    }

    suspend fun setBiometric(value: Boolean) {
        context.dataStore.edit { it[biometric] = value }
    }

    suspend fun setAttempts(count: Int, until: Long) {
        context.dataStore.edit {
            it[failed] = count
            it[lockedUntil] = until
        }
    }
}
