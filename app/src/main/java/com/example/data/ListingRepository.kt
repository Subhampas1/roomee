package com.example.data

import android.util.Log
import com.example.utils.OperationType
import com.example.utils.handleFirestoreError
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class ListingRepository : RoomeeDataSource {
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "roomee")
    }

    private val listingRefreshEvents = MutableSharedFlow<List<PropertyListing>>(extraBufferCapacity = 1)
    private val announcementRefreshEvents = MutableSharedFlow<List<PlatformAnnouncement>>(extraBufferCapacity = 1)

    private fun isValidDocId(id: String): Boolean = id.isNotBlank() && !id.contains("/")

    private fun DocumentSnapshot.toSafePropertyListing(): PropertyListing? {
        return try {
            val base = toObject(PropertyListing::class.java)
            if (base != null) {
                val verifiedFlag = getBoolean("isVerified") ?: getBoolean("verified") ?: base.isVerified
                base.copy(id = id, isVerified = verifiedFlag)
            } else {
                null
            }
        } catch (_: Exception) {
            try {
                PropertyListing(
                    id = id,
                    title = getString("title") ?: "",
                    description = getString("description") ?: "",
                    locality = getString("locality") ?: "",
                    rentPerMonth = (get("rentPerMonth") as? Number)?.toInt() ?: getString("rentPerMonth")?.toIntOrNull() ?: 0,
                    deposit = (get("deposit") as? Number)?.toInt() ?: getString("deposit")?.toIntOrNull() ?: 0,
                    roomType = getString("roomType") ?: "",
                    roomsAvailable = (get("roomsAvailable") as? Number)?.toInt() ?: 1,
                    genderAllowed = getString("genderAllowed") ?: "",
                    amenities = getString("amenities") ?: "",
                    ownerName = getString("ownerName") ?: "",
                    ownerPhone = getString("ownerPhone") ?: "",
                    ownerEmail = getString("ownerEmail") ?: "",
                    lat = (get("lat") as? Number)?.toDouble() ?: 23.9935,
                    lng = (get("lng") as? Number)?.toDouble() ?: 85.3585,
                    isVerified = getBoolean("isVerified") ?: getBoolean("verified") ?: false,
                    imageUrl = getString("imageUrl") ?: "",
                    imageUrls = getString("imageUrls") ?: ""
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun DocumentSnapshot.toSafeVisitRequest(): VisitRequest? {
        return try {
            toObject(VisitRequest::class.java)?.copy(id = id)
        } catch (_: Exception) {
            try {
                VisitRequest(
                    id = id,
                    propertyId = getString("propertyId") ?: "",
                    propertyTitle = getString("propertyTitle") ?: "",
                    locality = getString("locality") ?: "",
                    propertyImageUrl = getString("propertyImageUrl") ?: "",
                    bookingType = getString("bookingType") ?: "Schedule Visit",
                    date = getString("date") ?: "",
                    timeSlot = getString("timeSlot") ?: "",
                    roomsRequested = (get("roomsRequested") as? Number)?.toInt() ?: 1,
                    stayDurationMonths = (get("stayDurationMonths") as? Number)?.toInt() ?: 6,
                    monthlyRent = (get("monthlyRent") as? Number)?.toInt() ?: 0,
                    securityDeposit = (get("securityDeposit") as? Number)?.toInt() ?: 0,
                    notes = getString("notes") ?: "",
                    hostResponseNote = getString("hostResponseNote") ?: "",
                    bookingCode = getString("bookingCode") ?: "",
                    createdAt = (get("createdAt") as? Number)?.toLong() ?: 0L,
                    updatedAt = (get("updatedAt") as? Number)?.toLong() ?: 0L,
                    status = getString("status") ?: "Pending",
                    requesterEmail = getString("requesterEmail") ?: "",
                    requesterName = getString("requesterName") ?: "",
                    requesterPhone = getString("requesterPhone") ?: "",
                    requesterUid = getString("requesterUid") ?: "",
                    ownerEmail = getString("ownerEmail") ?: ""
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun DocumentSnapshot.toSafeChatMessage(): ChatMessage? {
        return try {
            toObject(ChatMessage::class.java)?.copy(id = id)
        } catch (_: Exception) {
            try {
                val ts = (get("timestamp") as? Number)?.toLong()
                    ?: (get("timestamp") as? Timestamp)?.toDate()?.time
                    ?: 0L
                ChatMessage(
                    id = id,
                    propertyId = getString("propertyId") ?: "",
                    finderEmail = getString("finderEmail") ?: "",
                    senderEmail = getString("senderEmail") ?: "",
                    ownerEmail = getString("ownerEmail") ?: "",
                    text = getString("text") ?: "",
                    timestamp = ts
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun DocumentSnapshot.toSafeUserProfile(): UserProfile? {
        return try {
            val profile = toObject(UserProfile::class.java) ?: return null
            if (profile.email.isBlank()) profile.copy(email = id) else profile
        } catch (_: Exception) {
            try {
                UserProfile(
                    email = getString("email")?.takeIf { it.isNotBlank() } ?: id,
                    name = getString("name") ?: "",
                    phone = getString("phone") ?: "",
                    role = getString("role") ?: "Room Finder",
                    bio = getString("bio") ?: "",
                    gender = getString("gender") ?: "",
                    universityOrWorkplace = getString("universityOrWorkplace") ?: ""
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun DocumentSnapshot.toSafeAnnouncement(): PlatformAnnouncement? {
        return try {
            toObject(PlatformAnnouncement::class.java)?.copy(id = id)
        } catch (_: Exception) {
            try {
                val ts = (get("createdAt") as? Number)?.toLong()
                    ?: (get("createdAt") as? Timestamp)?.toDate()?.time
                    ?: 0L
                PlatformAnnouncement(
                    id = id,
                    title = getString("title") ?: "",
                    message = getString("message") ?: "",
                    category = getString("category") ?: "Update",
                    targetPropertyId = getString("targetPropertyId") ?: "",
                    createdAt = ts,
                    createdBy = getString("createdBy") ?: ""
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    override fun observeUserProfile(email: String): Flow<UserProfile?> {
        val cleanEmail = email.trim().lowercase()
        if (!isValidDocId(cleanEmail)) return flowOf(null)
        return callbackFlow {
            val sub = db.collection("users").document(cleanEmail)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.GET, "users/$cleanEmail")
                        trySend(null)
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        trySend(snapshot.toSafeUserProfile())
                    } else {
                        trySend(null)
                    }
                }
            awaitClose { sub.remove() }
        }
    }

    override suspend fun saveUserProfile(profile: UserProfile) {
        val cleanEmail = profile.email.trim().lowercase()
        require(isValidDocId(cleanEmail)) { "Invalid user email" }
        db.collection("users").document(cleanEmail).set(profile.copy(email = cleanEmail)).await()
    }

    override val allListings: Flow<List<PropertyListing>> = callbackFlow {
        val subscription = db.collection("listings")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "listings")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val listings = snapshot.documents.mapNotNull { it.toSafePropertyListing() }
                    trySend(listings)
                }
            }
        val refreshCollector = launch {
            listingRefreshEvents.collect { refreshed ->
                trySend(refreshed)
            }
        }
        awaitClose {
            refreshCollector.cancel()
            subscription.remove()
        }
    }

    override val allVisitRequests: Flow<List<VisitRequest>> = callbackFlow {
        val subscription = db.collection("visit_requests")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "visit_requests")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val requests = snapshot.documents.mapNotNull { it.toSafeVisitRequest() }
                    trySend(requests)
                }
            }
        awaitClose { subscription.remove() }
    }

    override fun getVisitRequestsByRequester(email: String): Flow<List<VisitRequest>> = callbackFlow {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val subscription = db.collection("visit_requests")
            .whereEqualTo("requesterEmail", cleanEmail)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "visit_requests")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val requests = snapshot.documents.mapNotNull { it.toSafeVisitRequest() }
                    trySend(requests)
                }
            }
        awaitClose { subscription.remove() }
    }

    override fun getVisitRequestsByOwner(email: String): Flow<List<VisitRequest>> = callbackFlow {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val subscription = db.collection("visit_requests")
            .whereEqualTo("ownerEmail", cleanEmail)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "visit_requests")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val requests = snapshot.documents.mapNotNull { it.toSafeVisitRequest() }
                    trySend(requests)
                }
            }
        awaitClose { subscription.remove() }
    }

    override fun getMessagesForChat(propertyId: String, finderEmail: String): Flow<List<ChatMessage>> = callbackFlow {
        val cleanFinder = finderEmail.trim().lowercase()
        if (propertyId.isBlank() || cleanFinder.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val subscription = db.collection("messages")
            .whereEqualTo("propertyId", propertyId)
            .whereEqualTo("finderEmail", cleanFinder)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "messages")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val msgs = snapshot.documents
                        .mapNotNull { it.toSafeChatMessage() }
                        .sortedBy { it.timestamp }
                    trySend(msgs)
                }
            }
        awaitClose { subscription.remove() }
    }

    override fun observeIncomingMessages(userEmail: String): Flow<List<ChatMessage>> {
        val cleanEmail = userEmail.trim().lowercase()
        if (cleanEmail.isBlank()) return flowOf(emptyList())

        val asFinderFlow: Flow<List<ChatMessage>> = callbackFlow {
            val sub = db.collection("messages")
                .whereEqualTo("finderEmail", cleanEmail)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "messages")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        trySend(snapshot.documents.mapNotNull { it.toSafeChatMessage() })
                    }
                }
            awaitClose { sub.remove() }
        }

        val asOwnerFlow: Flow<List<ChatMessage>> = callbackFlow {
            val sub = db.collection("messages")
                .whereEqualTo("ownerEmail", cleanEmail)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "messages")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        trySend(snapshot.documents.mapNotNull { it.toSafeChatMessage() })
                    }
                }
            awaitClose { sub.remove() }
        }

        return combine(asFinderFlow, asOwnerFlow) { finderMsgs, ownerMsgs ->
            (finderMsgs + ownerMsgs)
                .distinctBy { it.id.ifBlank { "${it.propertyId}_${it.senderEmail}_${it.timestamp}" } }
                .sortedBy { it.timestamp }
        }
    }

    override suspend fun insertMessage(msg: ChatMessage) {
        val normalized = msg.copy(
            propertyId = msg.propertyId.trim(),
            finderEmail = msg.finderEmail.trim().lowercase(),
            senderEmail = msg.senderEmail.trim().lowercase(),
            ownerEmail = msg.ownerEmail.trim().lowercase(),
            text = msg.text.trim().take(2000)
        )
        require(isValidDocId(normalized.propertyId)) { "Invalid property id" }
        require(normalized.text.isNotEmpty()) { "Message text cannot be empty" }
        db.collection("messages").add(normalized).await()
    }

    override suspend fun getListingById(id: String): PropertyListing? {
        if (!isValidDocId(id)) return null
        val doc = db.collection("listings").document(id).get().await()
        return doc.toSafePropertyListing()
    }

    override suspend fun insertListing(listing: PropertyListing) {
        if (listing.id.isEmpty()) {
            db.collection("listings").add(listing).await()
        } else {
            require(isValidDocId(listing.id)) { "Invalid listing id" }
            db.collection("listings").document(listing.id).set(listing).await()
        }
    }

    override suspend fun insertVisitRequest(request: VisitRequest) {
        if (request.id.isEmpty()) {
            db.collection("visit_requests").add(request).await()
        } else {
            require(isValidDocId(request.id)) { "Invalid visit request id" }
            db.collection("visit_requests").document(request.id).set(request).await()
        }
    }

    override suspend fun updateVisitRequestStatus(
        id: String,
        status: String,
        hostResponseNote: String?
    ) {
        require(isValidDocId(id)) { "Invalid visit request id" }
        require(status in setOf("Pending", "Accepted", "Rejected", "Cancelled")) { "Invalid booking status" }
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "updatedAt" to System.currentTimeMillis()
        )
        if (hostResponseNote != null) {
            updates["hostResponseNote"] = hostResponseNote.trim().take(400)
        }
        db.collection("visit_requests").document(id).update(updates).await()
    }

    override suspend fun acceptBookRoomTransaction(
        requestId: String,
        hostResponseNote: String?
    ): Boolean {
        require(isValidDocId(requestId)) { "Invalid visit request id" }
        db.runTransaction { transaction ->
            val requestRef = db.collection("visit_requests").document(requestId)
            val requestSnap = transaction.get(requestRef)
            if (!requestSnap.exists()) {
                throw IllegalStateException("Booking request no longer exists")
            }
            val currentStatus = requestSnap.getString("status").orEmpty()
            if (currentStatus != "Pending") {
                throw IllegalStateException("Only pending requests can be accepted (current: $currentStatus)")
            }
            val bookingType = requestSnap.getString("bookingType").orEmpty()
            val propertyId = requestSnap.getString("propertyId").orEmpty()
            val roomsRequested = ((requestSnap.get("roomsRequested") as? Number)?.toInt() ?: 1).coerceAtLeast(1)

            if (bookingType == "Book Room" && isValidDocId(propertyId)) {
                val listingRef = db.collection("listings").document(propertyId)
                val listingSnap = transaction.get(listingRef)
                val available = (listingSnap.get("roomsAvailable") as? Number)?.toInt() ?: 0
                if (available < roomsRequested) {
                    throw IllegalStateException("Insufficient rooms available ($available left, requested $roomsRequested)")
                }
                transaction.update(listingRef, "roomsAvailable", available - roomsRequested)
            }

            val updates = mutableMapOf<String, Any>(
                "status" to "Accepted",
                "updatedAt" to System.currentTimeMillis()
            )
            if (hostResponseNote != null) {
                updates["hostResponseNote"] = hostResponseNote.trim().take(400)
            }
            transaction.update(requestRef, updates)
            true
        }.await()
        return true
    }

    override suspend fun updateListingRoomsAvailable(propertyId: String, newRoomsAvailable: Int) {
        require(isValidDocId(propertyId)) { "Invalid listing id" }
        db.collection("listings").document(propertyId)
            .update("roomsAvailable", newRoomsAvailable.coerceAtLeast(0))
            .await()
    }

    override suspend fun deleteListing(id: String) {
        require(isValidDocId(id)) { "Invalid listing id" }
        db.collection("listings").document(id).delete().await()
    }

    override suspend fun togglePropertyVerification(id: String, isVerified: Boolean) {
        require(isValidDocId(id)) { "Invalid listing id" }
        db.collection("listings").document(id).update("isVerified", isVerified).await()
    }

    override suspend fun deleteVisitRequest(id: String) {
        require(isValidDocId(id)) { "Invalid visit request id" }
        db.collection("visit_requests").document(id).delete().await()
    }

    override val allUsers: Flow<List<UserProfile>> = callbackFlow {
        val subscription = db.collection("users")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "users")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val users = snapshot.documents.mapNotNull { it.toSafeUserProfile() }
                    trySend(users)
                }
            }
        awaitClose { subscription.remove() }
    }

    override suspend fun updateUserRole(email: String, role: String) {
        val cleanEmail = email.trim().lowercase()
        require(isValidDocId(cleanEmail)) { "Invalid user email" }
        require(role in setOf("Room Finder", "Room Lister", "Admin")) { "Invalid user role" }
        db.collection("users").document(cleanEmail).update("role", role).await()
    }

    override suspend fun updateUserProfile(profile: UserProfile) {
        val cleanEmail = profile.email.trim().lowercase()
        require(isValidDocId(cleanEmail)) { "Invalid user email" }
        db.collection("users").document(cleanEmail).set(profile.copy(email = cleanEmail)).await()
    }

    override suspend fun updateUserFcmToken(email: String, token: String) {
        val cleanEmail = email.trim().lowercase()
        val cleanToken = token.trim()
        if (!isValidDocId(cleanEmail) || cleanToken.isBlank()) return
        runCatching {
            db.collection("users").document(cleanEmail).update("fcmToken", cleanToken).await()
        }
    }

    override suspend fun clearUserFcmToken(email: String) {
        val cleanEmail = email.trim().lowercase()
        if (!isValidDocId(cleanEmail)) return
        runCatching {
            db.collection("users").document(cleanEmail).update("fcmToken", "").await()
        }
    }

    override suspend fun deleteUser(email: String) {
        val cleanEmail = email.trim().lowercase()
        require(isValidDocId(cleanEmail)) { "Invalid user email" }
        db.collection("users").document(cleanEmail).delete().await()
    }

    override val allAnnouncements: Flow<List<PlatformAnnouncement>> = callbackFlow {
        val subscription = db.collection("announcements")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        Log.w(
                            "ListingRepository",
                            "Announcements collection not yet permitted in remote Firestore rules: ${error.message}"
                        )
                        trySend(emptyList())
                        close()
                    } else {
                        handleFirestoreError(error, OperationType.LIST, "announcements")
                    }
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val items = snapshot.documents
                        .mapNotNull { it.toSafeAnnouncement() }
                        .sortedByDescending { it.createdAt }
                    trySend(items)
                }
            }
        val refreshCollector = launch {
            announcementRefreshEvents.collect { refreshed ->
                trySend(refreshed)
            }
        }
        awaitClose {
            refreshCollector.cancel()
            subscription.remove()
        }
    }

    override suspend fun insertAnnouncement(announcement: PlatformAnnouncement) {
        if (announcement.id.isBlank()) {
            db.collection("announcements").add(announcement).await()
        } else {
            require(isValidDocId(announcement.id)) { "Invalid announcement id" }
            db.collection("announcements").document(announcement.id).set(announcement).await()
        }
    }

    override suspend fun deleteAnnouncement(id: String) {
        require(isValidDocId(id)) { "Invalid announcement id" }
        db.collection("announcements").document(id).delete().await()
    }

    override suspend fun refreshListings() {
        withTimeout(10_000L) {
            val snapshot = db.collection("listings").get(Source.SERVER).await()
            val listings = snapshot.documents.mapNotNull { it.toSafePropertyListing() }
            listingRefreshEvents.tryEmit(listings)

            runCatching {
                val annSnapshot = db.collection("announcements").get(Source.SERVER).await()
                val announcements = annSnapshot.documents
                    .mapNotNull { it.toSafeAnnouncement() }
                    .sortedByDescending { it.createdAt }
                announcementRefreshEvents.tryEmit(announcements)
            }
        }
    }
}
