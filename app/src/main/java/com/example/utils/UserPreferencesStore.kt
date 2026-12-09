package com.example.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

interface UserPreferencesStore {
    val favoritePropertyIds: StateFlow<Set<String>>
    val themePreference: StateFlow<ThemePreference>
    val emailNotificationsEnabled: StateFlow<Boolean>
    val bookingAlertsEnabled: StateFlow<Boolean>
    val preferredLanguage: StateFlow<String>

    suspend fun toggleFavorite(propertyId: String)
    suspend fun setThemePreference(preference: ThemePreference)
    suspend fun setEmailNotificationsEnabled(enabled: Boolean)
    suspend fun setBookingAlertsEnabled(enabled: Boolean)
    suspend fun setPreferredLanguage(language: String)
}

private val Context.roomeeDataStore: DataStore<Preferences> by preferencesDataStore(name = "roomee_user_prefs")

class DataStoreUserPreferences(context: Context) : UserPreferencesStore {
    private val dataStore = context.applicationContext.roomeeDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_property_ids")
        val THEME = stringPreferencesKey("theme_preference")
        val EMAIL_NOTIFS = booleanPreferencesKey("email_notifications")
        val BOOKING_ALERTS = booleanPreferencesKey("booking_alerts")
        val LANGUAGE = stringPreferencesKey("preferred_language")
    }

    private val safePrefs = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    override val favoritePropertyIds: StateFlow<Set<String>> = safePrefs
        .map { it[Keys.FAVORITES] ?: emptySet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    override val themePreference: StateFlow<ThemePreference> = safePrefs
        .map { prefs ->
            val raw = prefs[Keys.THEME] ?: ThemePreference.SYSTEM.name
            runCatching { ThemePreference.valueOf(raw) }.getOrDefault(ThemePreference.SYSTEM)
        }
        .stateIn(scope, SharingStarted.Eagerly, ThemePreference.SYSTEM)

    override val emailNotificationsEnabled: StateFlow<Boolean> = safePrefs
        .map { it[Keys.EMAIL_NOTIFS] ?: true }
        .stateIn(scope, SharingStarted.Eagerly, true)

    override val bookingAlertsEnabled: StateFlow<Boolean> = safePrefs
        .map { it[Keys.BOOKING_ALERTS] ?: true }
        .stateIn(scope, SharingStarted.Eagerly, true)

    override val preferredLanguage: StateFlow<String> = safePrefs
        .map { it[Keys.LANGUAGE] ?: "English" }
        .stateIn(scope, SharingStarted.Eagerly, "English")

    override suspend fun toggleFavorite(propertyId: String) {
        val cleanId = propertyId.trim()
        if (cleanId.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITES] ?: emptySet()
            prefs[Keys.FAVORITES] = if (cleanId in current) {
                current - cleanId
            } else {
                current + cleanId
            }
        }
    }

    override suspend fun setThemePreference(preference: ThemePreference) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME] = preference.name
        }
    }

    override suspend fun setEmailNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.EMAIL_NOTIFS] = enabled
        }
    }

    override suspend fun setBookingAlertsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BOOKING_ALERTS] = enabled
        }
    }

    override suspend fun setPreferredLanguage(language: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language
        }
    }
}
