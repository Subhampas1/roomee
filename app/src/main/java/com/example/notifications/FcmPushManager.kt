package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.data.AppNotification
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType
import com.example.utils.DataStoreUserPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

object FcmPushManager {
    private const val TAG = "RoomeeFCM"
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    const val TOPIC_ALL_USERS = "all_users"
    const val TOPIC_BOOKINGS = "bookings_alerts"
    const val TOPIC_NEW_LISTINGS = "new_listings"
    const val TOPIC_MESSAGES = "message_alerts"
    const val TOPIC_UPDATES = "roomee_updates"

    private fun isSafeIdentifier(raw: String): Boolean {
        return raw.isNotBlank() &&
            raw.length <= 128 &&
            !raw.contains("/") &&
            !raw.contains("..") &&
            !raw.contains("?") &&
            !raw.contains("#")
    }

    private fun sanitizeEmailField(raw: String): String {
        val clean = raw.trim().lowercase()
        return if (clean.length <= 254 &&
            !clean.contains("/") &&
            !clean.contains("..") &&
            !clean.any { it.isWhitespace() } &&
            clean.contains("@")
        ) {
            clean
        } else {
            ""
        }
    }

    fun parseRemoteMessage(
        notificationTitle: String?,
        notificationBody: String?,
        data: Map<String, String>,
        messageId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): AppNotification? {
        val title = (data["title"] ?: notificationTitle)?.trim()?.take(150).orEmpty()
        val body = (data["body"] ?: data["message"] ?: notificationBody)?.trim()?.take(600).orEmpty()
        if (title.isBlank() && body.isBlank()) return null

        val categoryRaw = data["category"]?.trim()?.lowercase()?.take(64).orEmpty()
        val category = when {
            categoryRaw.contains("booking") || categoryRaw.contains("confirm") -> NotificationCategory.BOOKING_CONFIRMATION
            categoryRaw.contains("listing") || categoryRaw.contains("stay") -> NotificationCategory.NEW_LISTING
            categoryRaw.contains("message") || categoryRaw.contains("chat") -> NotificationCategory.MESSAGE
            else -> NotificationCategory.REGULAR_UPDATE
        }

        val rawPropertyId = data["propertyId"]?.trim().orEmpty()
        val propertyId = rawPropertyId.takeIf { isSafeIdentifier(it) }.orEmpty()
        val finderEmail = sanitizeEmailField(data["finderEmail"].orEmpty())
        val openChat = data["openChat"]?.equals("true", ignoreCase = true) == true
        val targetRaw = data["target"]?.trim()?.lowercase().orEmpty()

        val targetType = when {
            targetRaw == "bookings" || category == NotificationCategory.BOOKING_CONFIRMATION -> NotificationTargetType.BOOKINGS
            (openChat || category == NotificationCategory.MESSAGE) && propertyId.isNotBlank() -> NotificationTargetType.CHAT
            propertyId.isNotBlank() -> NotificationTargetType.PROPERTY
            else -> NotificationTargetType.NONE
        }

        val safeMsgId = messageId?.trim()?.takeIf { isSafeIdentifier(it) }
        val safeCustomId = data["notificationId"]?.trim()?.takeIf { isSafeIdentifier(it) }
        val id = safeMsgId?.let { "fcm_$it" }
            ?: safeCustomId
            ?: "fcm_${nowMs}_${title.hashCode()}"

        return AppNotification(
            id = id,
            title = title.ifBlank { "Roomee Update" },
            message = body.ifBlank { title },
            category = category,
            targetType = targetType,
            targetId = propertyId,
            finderEmail = finderEmail,
            timestamp = nowMs,
            isRead = false
        )
    }

    fun syncTopicSubscriptions(
        bookingAlerts: Boolean,
        newListingAlerts: Boolean,
        messageAlerts: Boolean,
        periodicUpdates: Boolean
    ) {
        runCatching {
            val messaging = FirebaseMessaging.getInstance()
            updateTopic(messaging, TOPIC_ALL_USERS, periodicUpdates)
            updateTopic(messaging, TOPIC_UPDATES, periodicUpdates)
            updateTopic(messaging, TOPIC_BOOKINGS, bookingAlerts)
            updateTopic(messaging, TOPIC_NEW_LISTINGS, newListingAlerts)
            updateTopic(messaging, TOPIC_MESSAGES, messageAlerts)
        }.onFailure { err ->
            Log.d(TAG, "Skipping FCM topic sync in non-Play environment")
        }
    }

    private fun updateTopic(messaging: FirebaseMessaging, topic: String, subscribe: Boolean) {
        if (subscribe) {
            messaging.subscribeToTopic(topic)
        } else {
            messaging.unsubscribeFromTopic(topic)
        }
    }

    fun syncTokenAsync(
        context: Context,
        userEmail: String?,
        onSynced: (String) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { rawToken ->
                val token = rawToken?.trim()?.take(512).orEmpty()
                if (token.isNotBlank()) {
                    syncScope.launch {
                        runCatching {
                            DataStoreUserPreferences(appContext).setFcmToken(token)
                        }
                    }
                    val authUser = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
                    val cleanEmail = userEmail?.trim()?.lowercase()
                    if (
                        authUser != null &&
                        authUser.isEmailVerified &&
                        !cleanEmail.isNullOrBlank() &&
                        !cleanEmail.contains("/") &&
                        authUser.email?.trim()?.lowercase() == cleanEmail
                    ) {
                        runCatching {
                            val db = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "roomee")
                            db.collection("users").document(cleanEmail).update("fcmToken", token)
                        }
                    }
                    onSynced(token)
                }
            }
        }
    }

    suspend fun fetchAndSyncToken(context: Context, userEmail: String?): String? {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) return null
        return try {
            val token = FirebaseMessaging.getInstance().token.await()?.trim()?.take(512).orEmpty()
            if (token.isBlank()) return null
            val prefs = DataStoreUserPreferences(appContext)
            prefs.setFcmToken(token)
            val authUser = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
            val cleanEmail = userEmail?.trim()?.lowercase()
            if (
                authUser != null &&
                authUser.isEmailVerified &&
                !cleanEmail.isNullOrBlank() &&
                !cleanEmail.contains("/") &&
                authUser.email?.trim()?.lowercase() == cleanEmail
            ) {
                runCatching {
                    val db = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "roomee")
                    db.collection("users").document(cleanEmail).update("fcmToken", token).await()
                }
            }
            token
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.d(TAG, "Unable to fetch FCM token right now")
            null
        }
    }
}
