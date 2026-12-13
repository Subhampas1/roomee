package com.example.notifications

import android.util.Log
import com.example.data.NotificationCategory
import com.example.utils.DataStoreUserPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RoomeeFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return
        Log.d("RoomeeFCM", "Refreshed FCM registration token")

        serviceScope.launch {
            runCatching {
                DataStoreUserPreferences(applicationContext).setFcmToken(cleanToken)
                val authUser = FirebaseAuth.getInstance().currentUser
                val email = authUser?.email?.trim()?.lowercase()
                if (!email.isNullOrBlank() && !email.contains("/") && authUser.isEmailVerified) {
                    val db = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "roomee")
                    db.collection("users").document(email).update("fcmToken", cleanToken)
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val parsed = FcmPushManager.parseRemoteMessage(
            notificationTitle = message.notification?.title,
            notificationBody = message.notification?.body,
            data = message.data,
            messageId = message.messageId
        ) ?: return

        val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        val isVerifiedUser = authUser != null && authUser.isEmailVerified && !authUser.email.isNullOrBlank()
        if (
            (parsed.category == NotificationCategory.MESSAGE || parsed.category == NotificationCategory.BOOKING_CONFIRMATION) &&
            !isVerifiedUser
        ) {
            return
        }

        serviceScope.launch {
            runCatching {
                val prefs = DataStoreUserPreferences(applicationContext)
                prefs.awaitLoaded()

                val allowed = when (parsed.category) {
                    NotificationCategory.BOOKING_CONFIRMATION -> prefs.bookingAlertsEnabled.value
                    NotificationCategory.NEW_LISTING -> prefs.newListingAlertsEnabled.value
                    NotificationCategory.MESSAGE -> prefs.messageAlertsEnabled.value
                    NotificationCategory.REGULAR_UPDATE -> prefs.periodicUpdatesEnabled.value
                }
                if (!allowed) return@launch

                val shownIds = prefs.shownNotificationIds.value
                val dismissedIds = prefs.dismissedNotificationIds.value
                val existing = NotificationJsonCodec.decode(prefs.storedNotificationsJson.value)
                val key = RoomeeNotificationHelper.dedupeKey(parsed)

                if (
                    parsed.id in shownIds ||
                    key in shownIds ||
                    parsed.id in dismissedIds ||
                    existing.any { it.id == parsed.id || RoomeeNotificationHelper.dedupeKey(it) == key }
                ) {
                    return@launch
                }

                val merged = (listOf(parsed) + existing)
                    .distinctBy { it.id }
                    .sortedByDescending { it.timestamp }
                    .take(50)
                prefs.saveNotificationsJson(NotificationJsonCodec.encode(merged))
                prefs.markNotificationsShown(listOf(parsed.id, key))
                AndroidSystemNotifier(applicationContext).notify(parsed)
            }
        }
    }
}
