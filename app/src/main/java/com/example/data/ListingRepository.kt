package com.example.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ListingRepository {
    private val db = FirebaseFirestore.getInstance(com.google.firebase.FirebaseApp.getInstance(), "roomee")

    val allListings: Flow<List<PropertyListing>> = callbackFlow {
        val subscription = db.collection("listings")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val listings = snapshot.toObjects(PropertyListing::class.java)
                    for (i in listings.indices) {
                        listings[i].id = snapshot.documents[i].id
                    }
                    trySend(listings)
                }
            }
        awaitClose { subscription.remove() }
    }

    val allVisitRequests: Flow<List<VisitRequest>> = callbackFlow {
        val subscription = db.collection("visit_requests")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val requests = snapshot.toObjects(VisitRequest::class.java)
                    for (i in requests.indices) {
                        requests[i].id = snapshot.documents[i].id
                    }
                    trySend(requests)
                }
            }
        awaitClose { subscription.remove() }
    }

    fun getMessagesForChat(propertyId: String, finderEmail: String): Flow<List<ChatMessage>> = callbackFlow {
        val subscription = db.collection("messages")
            .whereEqualTo("propertyId", propertyId)
            .whereEqualTo("finderEmail", finderEmail)
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val msgs = snapshot.toObjects(ChatMessage::class.java)
                    for (i in msgs.indices) {
                        msgs[i].id = snapshot.documents[i].id
                    }
                    trySend(msgs)
                }
            }
        awaitClose { subscription.remove() }
    }

    suspend fun insertMessage(msg: ChatMessage) {
        db.collection("messages").add(msg).await()
    }

    suspend fun getListingById(id: String): PropertyListing? {
        val doc = db.collection("listings").document(id).get().await()
        val listing = doc.toObject(PropertyListing::class.java)
        listing?.id = doc.id
        return listing
    }

    suspend fun insertListing(listing: PropertyListing) {
        if (listing.id.isEmpty()) {
            db.collection("listings").add(listing).await()
        } else {
            db.collection("listings").document(listing.id).set(listing).await()
        }
    }

    suspend fun insertVisitRequest(request: VisitRequest) {
        if (request.id.isEmpty()) {
            db.collection("visit_requests").add(request).await()
        } else {
            db.collection("visit_requests").document(request.id).set(request).await()
        }
    }

    suspend fun updateVisitRequestStatus(id: String, status: String) {
        db.collection("visit_requests").document(id).update("status", status).await()
    }

    suspend fun deleteListing(id: String) {
        db.collection("listings").document(id).delete().await()
    }

    suspend fun togglePropertyVerification(id: String, isVerified: Boolean) {
        db.collection("listings").document(id).update("isVerified", isVerified).await()
    }

    suspend fun deleteVisitRequest(id: String) {
        db.collection("visit_requests").document(id).delete().await()
    }

    val allUsers: Flow<List<UserProfile>> = callbackFlow {
        val subscription = db.collection("users")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val users = snapshot.toObjects(UserProfile::class.java)
                    trySend(users)
                }
            }
        awaitClose { subscription.remove() }
    }

    suspend fun updateUserRole(email: String, role: String) {
        db.collection("users").document(email).update("role", role).await()
    }

    suspend fun updateUserProfile(profile: UserProfile) {
        db.collection("users").document(profile.email).set(profile).await()
    }

    suspend fun deleteUser(email: String) {
        db.collection("users").document(email).delete().await()
    }
}
