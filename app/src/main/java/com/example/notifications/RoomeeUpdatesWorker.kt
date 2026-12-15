package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppNotification
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType
import com.example.data.PlatformAnnouncement
import com.example.data.PropertyListing
import com.example.data.VisitRequest
import com.example.data.normalizeRoomTypeDisplay
import com.example.utils.DataStoreUserPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

object RoomeeUpdatesDigestEngine {
    const val DIGEST_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

    fun buildDigestNotification(
        listings: List<PropertyListing>,
        visitRequests: List<VisitRequest>,
        announcements: List<PlatformAnnouncement>,
        userEmail: String?,
        nowMs: Long = System.currentTimeMillis()
    ): AppNotification? {
        val availableListings = listings.filter { it.roomsAvailable > 0 }

        val cleanEmail = userEmail?.trim()?.lowercase().orEmpty()
        val pendingRequests = if (cleanEmail.isBlank()) {
            emptyList()
        } else {
            visitRequests.filter { it.status.equals("Pending", ignoreCase = true) }
        }
        val acceptedRequests = if (cleanEmail.isBlank()) {
            emptyList()
        } else {
            visitRequests.filter { it.status.equals("Accepted", ignoreCase = true) }
        }

        val latestAnnouncement = announcements.maxByOrNull { it.createdAt }
        val spotlightStay = availableListings.firstOrNull { it.isVerified } ?: availableListings.firstOrNull()

        if (availableListings.isEmpty() && pendingRequests.isEmpty() && acceptedRequests.isEmpty() && latestAnnouncement == null) {
            return null
        }

        val pendingCount = pendingRequests.size
        val acceptedCount = acceptedRequests.size
        val roomsCount = availableListings.size

        val message = when {
            pendingCount > 0 && roomsCount > 0 ->
                "$pendingCount pending request${if (pendingCount == 1) "" else "s"} • $roomsCount room${if (roomsCount == 1) "" else "s"} open"
            pendingCount > 0 ->
                "$pendingCount pending request${if (pendingCount == 1) "" else "s"}"
            acceptedCount > 0 && roomsCount > 0 ->
                "$acceptedCount confirmed booking${if (acceptedCount == 1) "" else "s"} • $roomsCount room${if (roomsCount == 1) "" else "s"} open"
            acceptedCount > 0 ->
                "$acceptedCount confirmed booking${if (acceptedCount == 1) "" else "s"}"
            spotlightStay != null ->
                "${spotlightStay.title} • ₹${spotlightStay.rentPerMonth}/mo • ${normalizeRoomTypeDisplay(spotlightStay.roomType)}"
            latestAnnouncement != null ->
                latestAnnouncement.title.trim().take(80)
            else ->
                "$roomsCount room${if (roomsCount == 1) "" else "s"} available"
        }

        val targetType = when {
            pendingRequests.isNotEmpty() || acceptedRequests.isNotEmpty() -> NotificationTargetType.BOOKINGS
            spotlightStay != null -> NotificationTargetType.PROPERTY
            else -> NotificationTargetType.NONE
        }
        val targetId = if (targetType == NotificationTargetType.PROPERTY) spotlightStay?.id.orEmpty() else ""

        val title = "Roomee Digest"
        val contentFingerprint = listOf(
            title,
            message,
            targetType.name,
            targetId
        ).joinToString("|").hashCode().toUInt().toString(16)
        return AppNotification(
            id = "digest_$contentFingerprint",
            title = title,
            message = message,
            category = NotificationCategory.REGULAR_UPDATE,
            targetType = targetType,
            targetId = targetId,
            timestamp = nowMs,
            isRead = false
        )
    }
}

class RoomeeUpdatesWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = DataStoreUserPreferences(applicationContext)
        prefs.awaitLoaded()
        val notifier = AndroidSystemNotifier(applicationContext)
        val now = System.currentTimeMillis()

        val periodicEnabled = prefs.periodicUpdatesEnabled.value
        val bookingAlertsEnabled = prefs.bookingAlertsEnabled.value
        val newListingAlertsEnabled = prefs.newListingAlertsEnabled.value
        val lastDigestTs = prefs.lastDigestTimestamp.value
        val existing = NotificationJsonCodec.decode(prefs.storedNotificationsJson.value)
        val dismissedIds = prefs.dismissedNotificationIds.value
        val readIds = prefs.readNotificationIds.value
        val shownIds = prefs.shownNotificationIds.value

        fun isAlreadyHandled(notif: AppNotification): Boolean {
            val key = RoomeeNotificationHelper.dedupeKey(notif)
            return notif.id in shownIds ||
                key in shownIds ||
                notif.id in readIds ||
                notif.id in dismissedIds ||
                existing.any {
                    it.id == notif.id || RoomeeNotificationHelper.dedupeKey(it) == key
                }
        }

        if (!periodicEnabled && !bookingAlertsEnabled && !newListingAlertsEnabled) {
            return Result.success()
        }

        return try {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            val db = com.example.data.FirestoreProvider.getDatabase()
            val authUser = FirebaseAuth.getInstance().currentUser
            val userEmail = authUser?.email?.trim()?.lowercase()
                ?.takeIf { authUser.isEmailVerified && !it.contains("/") }

            val listingsSnap = db.collection("listings").limit(30).get().await()
            val listings = listingsSnap.documents.mapNotNull { doc ->
                runCatching {
                    doc.toObject(PropertyListing::class.java)?.copy(
                        id = doc.id,
                        isVerified = doc.getBoolean("isVerified") ?: doc.getBoolean("verified") ?: false
                    )
                }.getOrNull()
            }

            val announcementsSnap = runCatching {
                db.collection("announcements").limit(10).get().await()
            }.getOrNull()
            val announcements = announcementsSnap?.documents?.mapNotNull { doc ->
                runCatching {
                    doc.toObject(PlatformAnnouncement::class.java)?.copy(id = doc.id)
                }.getOrNull()
            }.orEmpty()

            val visitRequests = if (!userEmail.isNullOrBlank()) {
                val asRequester = runCatching {
                    db.collection("visit_requests")
                        .whereEqualTo("requesterEmail", userEmail)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { doc -> doc.toObject(VisitRequest::class.java)?.copy(id = doc.id) }
                }.getOrDefault(emptyList())

                val asOwner = runCatching {
                    db.collection("visit_requests")
                        .whereEqualTo("ownerEmail", userEmail)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { doc -> doc.toObject(VisitRequest::class.java)?.copy(id = doc.id) }
                }.getOrDefault(emptyList())

                (asRequester + asOwner).distinctBy { it.id }
            } else {
                emptyList()
            }

            val newlyGenerated = mutableListOf<AppNotification>()

            // New announcements since last check
            if (periodicEnabled) {
                announcements
                    .filter { it.createdAt > lastDigestTs && it.title.isNotBlank() }
                    .forEach { ann ->
                        val notif = AppNotification(
                            id = "ann_${ann.id}",
                            title = ann.title.trim(),
                            message = ann.message.trim(),
                            category = NotificationCategory.REGULAR_UPDATE,
                            targetType = if (ann.targetPropertyId.isNotBlank()) NotificationTargetType.PROPERTY else NotificationTargetType.NONE,
                            targetId = ann.targetPropertyId,
                            timestamp = ann.createdAt.takeIf { it > 0L } ?: now
                        )
                        if (!isAlreadyHandled(notif)) {
                            newlyGenerated.add(notif)
                        }
                    }
            }

            // Recent booking confirmations since last check
            if (bookingAlertsEnabled && !userEmail.isNullOrBlank()) {
                visitRequests
                    .filter { it.updatedAt > lastDigestTs && it.status in listOf("Accepted", "Rejected") }
                    .forEach { req ->
                        val title = if (req.status == "Accepted") {
                            "${req.bookingType} Confirmed"
                        } else {
                            "${req.bookingType} Declined"
                        }
                        val codePart = if (req.status == "Accepted" && req.bookingCode.isNotBlank()) {
                            " • #${req.bookingCode}"
                        } else {
                            ""
                        }
                        val body = "${req.propertyTitle} • ${req.date}$codePart"
                        val notif = AppNotification(
                            id = "req_${req.id}_${req.status}_${req.updatedAt}",
                            title = title,
                            message = body,
                            category = NotificationCategory.BOOKING_CONFIRMATION,
                            targetType = NotificationTargetType.BOOKINGS,
                            targetId = req.propertyId,
                            timestamp = req.updatedAt.takeIf { it > 0L } ?: now
                        )
                        if (!isAlreadyHandled(notif)) {
                            newlyGenerated.add(notif)
                        }
                    }
            }

            // Periodic stay & booking digest
            if (periodicEnabled && (now - lastDigestTs >= RoomeeUpdatesDigestEngine.DIGEST_INTERVAL_MS || lastDigestTs == 0L)) {
                val digest = RoomeeUpdatesDigestEngine.buildDigestNotification(
                    listings = listings,
                    visitRequests = visitRequests,
                    announcements = announcements,
                    userEmail = userEmail,
                    nowMs = now
                )
                if (digest != null && !isAlreadyHandled(digest)) {
                    newlyGenerated.add(digest)
                }
            }

            if (newlyGenerated.isNotEmpty()) {
                val hasNewDigest = newlyGenerated.any { it.id.startsWith("digest_") }
                val filteredExisting = if (hasNewDigest) {
                    existing.filterNot { it.id.startsWith("digest_") }
                } else {
                    existing
                }
                val merged = (newlyGenerated + filteredExisting)
                    .distinctBy { it.id }
                    .sortedByDescending { it.timestamp }
                    .take(50)
                prefs.saveNotificationsJson(NotificationJsonCodec.encode(merged))
                val toNotify = newlyGenerated.take(3)
                val shownKeys = toNotify.flatMap { listOf(it.id, RoomeeNotificationHelper.dedupeKey(it)) }
                prefs.markNotificationsShown(shownKeys)
                toNotify.forEach { notifier.notify(it) }
            }
            prefs.setLastDigestTimestamp(now)
            runCatching {
                com.example.utils.AppStorageManager.trimCachesIfNeeded(applicationContext)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "roomee_periodic_updates_work"
        private const val IMMEDIATE_WORK_NAME = "roomee_immediate_updates_work"

        fun schedulePeriodicUpdates(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<RoomeeUpdatesWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancelPeriodicUpdates(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        fun triggerImmediateCheck(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<RoomeeUpdatesWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
