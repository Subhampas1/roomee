package com.example.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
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
    val newListingAlertsEnabled: StateFlow<Boolean>
    val messageAlertsEnabled: StateFlow<Boolean>
    val periodicUpdatesEnabled: StateFlow<Boolean>
    val readNotificationIds: StateFlow<Set<String>>
    val dismissedNotificationIds: StateFlow<Set<String>>
    val shownNotificationIds: StateFlow<Set<String>>
    val lastDigestTimestamp: StateFlow<Long>
    val storedNotificationsJson: StateFlow<String>
    val fcmToken: StateFlow<String>
    val preferredLanguage: StateFlow<String>
    val selectedDistrict: StateFlow<String>
    val hasCompletedOnboarding: StateFlow<Boolean>

    suspend fun awaitLoaded() {}
    suspend fun toggleFavorite(propertyId: String)
    suspend fun setThemePreference(preference: ThemePreference)
    suspend fun setEmailNotificationsEnabled(enabled: Boolean)
    suspend fun setBookingAlertsEnabled(enabled: Boolean)
    suspend fun setNewListingAlertsEnabled(enabled: Boolean)
    suspend fun setMessageAlertsEnabled(enabled: Boolean)
    suspend fun setPeriodicUpdatesEnabled(enabled: Boolean)
    suspend fun markNotificationRead(id: String)
    suspend fun markNotificationsRead(ids: Collection<String>)
    suspend fun markNotificationsShown(ids: Collection<String>) {}
    suspend fun clearAllNotifications(ids: Collection<String>)
    suspend fun restoreDismissedNotification(id: String) {}
    suspend fun setLastDigestTimestamp(timestamp: Long)
    suspend fun saveNotificationsJson(json: String)
    suspend fun setFcmToken(token: String)
    suspend fun setPreferredLanguage(language: String)
    suspend fun setSelectedDistrict(district: String)
    suspend fun setOnboardingCompleted(completed: Boolean) {}
    suspend fun clearAccountSessionData() {}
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
        val NEW_LISTING_ALERTS = booleanPreferencesKey("new_listing_alerts")
        val MESSAGE_ALERTS = booleanPreferencesKey("message_alerts")
        val PERIODIC_UPDATES = booleanPreferencesKey("periodic_updates")
        val READ_NOTIF_IDS = stringSetPreferencesKey("read_notification_ids")
        val DISMISSED_NOTIF_IDS = stringSetPreferencesKey("dismissed_notification_ids")
        val SHOWN_NOTIF_IDS = stringSetPreferencesKey("shown_notification_ids")
        val LAST_DIGEST_TS = longPreferencesKey("last_digest_timestamp")
        val STORED_NOTIFS_JSON = stringPreferencesKey("stored_notifications_json")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")
        val LANGUAGE = stringPreferencesKey("preferred_language")
        val SELECTED_DISTRICT = stringPreferencesKey("selected_district")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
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

    override val newListingAlertsEnabled: StateFlow<Boolean> = safePrefs
        .map { it[Keys.NEW_LISTING_ALERTS] ?: true }
        .stateIn(scope, SharingStarted.Eagerly, true)

    override val messageAlertsEnabled: StateFlow<Boolean> = safePrefs
        .map { it[Keys.MESSAGE_ALERTS] ?: true }
        .stateIn(scope, SharingStarted.Eagerly, true)

    override val periodicUpdatesEnabled: StateFlow<Boolean> = safePrefs
        .map { it[Keys.PERIODIC_UPDATES] ?: true }
        .stateIn(scope, SharingStarted.Eagerly, true)

    override val readNotificationIds: StateFlow<Set<String>> = safePrefs
        .map { it[Keys.READ_NOTIF_IDS] ?: emptySet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    override val dismissedNotificationIds: StateFlow<Set<String>> = safePrefs
        .map { it[Keys.DISMISSED_NOTIF_IDS] ?: emptySet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    override val shownNotificationIds: StateFlow<Set<String>> = safePrefs
        .map { it[Keys.SHOWN_NOTIF_IDS] ?: emptySet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    override val lastDigestTimestamp: StateFlow<Long> = safePrefs
        .map { it[Keys.LAST_DIGEST_TS] ?: 0L }
        .stateIn(scope, SharingStarted.Eagerly, 0L)

    override val storedNotificationsJson: StateFlow<String> = safePrefs
        .map { it[Keys.STORED_NOTIFS_JSON] ?: "" }
        .stateIn(scope, SharingStarted.Eagerly, "")

    override val fcmToken: StateFlow<String> = safePrefs
        .map { it[Keys.FCM_TOKEN] ?: "" }
        .stateIn(scope, SharingStarted.Eagerly, "")

    override val preferredLanguage: StateFlow<String> = safePrefs
        .map { it[Keys.LANGUAGE] ?: "English" }
        .stateIn(scope, SharingStarted.Eagerly, "English")

    override val selectedDistrict: StateFlow<String> = safePrefs
        .map { it[Keys.SELECTED_DISTRICT] ?: "" }
        .stateIn(scope, SharingStarted.Eagerly, "")

    override val hasCompletedOnboarding: StateFlow<Boolean> = safePrefs
        .map { it[Keys.HAS_COMPLETED_ONBOARDING] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, false)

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

    override suspend fun setNewListingAlertsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.NEW_LISTING_ALERTS] = enabled
        }
    }

    override suspend fun setMessageAlertsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.MESSAGE_ALERTS] = enabled
        }
    }

    override suspend fun setPeriodicUpdatesEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.PERIODIC_UPDATES] = enabled
        }
    }

    override suspend fun markNotificationRead(id: String) {
        if (id.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.READ_NOTIF_IDS] ?: emptySet()
            prefs[Keys.READ_NOTIF_IDS] = (current + id).toList().takeLast(200).toSet()
        }
    }

    override suspend fun markNotificationsRead(ids: Collection<String>) {
        val clean = ids.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.READ_NOTIF_IDS] ?: emptySet()
            prefs[Keys.READ_NOTIF_IDS] = (current + clean).toList().takeLast(200).toSet()
        }
    }

    override suspend fun awaitLoaded() {
        runCatching { safePrefs.first() }
    }

    override suspend fun markNotificationsShown(ids: Collection<String>) {
        val clean = ids.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.SHOWN_NOTIF_IDS] ?: emptySet()
            prefs[Keys.SHOWN_NOTIF_IDS] = (current + clean).toList().takeLast(300).toSet()
        }
    }

    override suspend fun clearAllNotifications(ids: Collection<String>) {
        val clean = ids.filter { it.isNotBlank() }
        dataStore.edit { prefs ->
            val currentDismissed = prefs[Keys.DISMISSED_NOTIF_IDS] ?: emptySet()
            prefs[Keys.DISMISSED_NOTIF_IDS] = (currentDismissed + clean).toList().takeLast(250).toSet()
            val currentShown = prefs[Keys.SHOWN_NOTIF_IDS] ?: emptySet()
            prefs[Keys.SHOWN_NOTIF_IDS] = (currentShown + clean).toList().takeLast(300).toSet()
            prefs[Keys.STORED_NOTIFS_JSON] = ""
        }
    }

    override suspend fun restoreDismissedNotification(id: String) {
        val clean = id.trim()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            val currentDismissed = prefs[Keys.DISMISSED_NOTIF_IDS] ?: emptySet()
            if (clean in currentDismissed) {
                prefs[Keys.DISMISSED_NOTIF_IDS] = currentDismissed - clean
            }
        }
    }

    override suspend fun setLastDigestTimestamp(timestamp: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_DIGEST_TS] = timestamp
        }
    }

    override suspend fun saveNotificationsJson(json: String) {
        dataStore.edit { prefs ->
            prefs[Keys.STORED_NOTIFS_JSON] = json
        }
    }

    override suspend fun setFcmToken(token: String) {
        dataStore.edit { prefs ->
            prefs[Keys.FCM_TOKEN] = token.trim()
        }
    }

    override suspend fun setPreferredLanguage(language: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language
        }
    }

    override suspend fun setSelectedDistrict(district: String) {
        dataStore.edit { prefs ->
            prefs[Keys.SELECTED_DISTRICT] = district.trim()
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    override suspend fun clearAccountSessionData() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.FCM_TOKEN)
            prefs.remove(Keys.STORED_NOTIFS_JSON)
            prefs.remove(Keys.READ_NOTIF_IDS)
            prefs.remove(Keys.DISMISSED_NOTIF_IDS)
            prefs.remove(Keys.LAST_DIGEST_TS)
        }
    }
}
