package com.example.data

import kotlinx.coroutines.flow.Flow

interface RoomeeDataSource {
    val allListings: Flow<List<PropertyListing>>
    val allVisitRequests: Flow<List<VisitRequest>>
    val allUsers: Flow<List<UserProfile>>
    val allAnnouncements: Flow<List<PlatformAnnouncement>> get() = kotlinx.coroutines.flow.flowOf(emptyList())

    fun observeUserProfile(email: String): Flow<UserProfile?>
    fun getVisitRequestsByRequester(email: String): Flow<List<VisitRequest>>
    fun getVisitRequestsByOwner(email: String): Flow<List<VisitRequest>>
    fun getMessagesForChat(propertyId: String, finderEmail: String): Flow<List<ChatMessage>>
    fun observeIncomingMessages(userEmail: String): Flow<List<ChatMessage>> = kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun saveUserProfile(profile: UserProfile)
    suspend fun insertMessage(msg: ChatMessage)
    suspend fun getListingById(id: String): PropertyListing?
    suspend fun insertListing(listing: PropertyListing)
    suspend fun insertVisitRequest(request: VisitRequest)
    suspend fun updateVisitRequestStatus(id: String, status: String, hostResponseNote: String? = null)
    suspend fun updateListingRoomsAvailable(propertyId: String, newRoomsAvailable: Int)
    suspend fun deleteListing(id: String)
    suspend fun togglePropertyVerification(id: String, isVerified: Boolean)
    suspend fun deleteVisitRequest(id: String)
    suspend fun updateUserRole(email: String, role: String)
    suspend fun updateUserProfile(profile: UserProfile)
    suspend fun updateUserFcmToken(email: String, token: String) {}
    suspend fun clearUserFcmToken(email: String) {}
    suspend fun acceptBookRoomTransaction(requestId: String, hostResponseNote: String? = null): Boolean = false
    suspend fun deleteUser(email: String)
    suspend fun insertAnnouncement(announcement: PlatformAnnouncement) {}
    suspend fun deleteAnnouncement(id: String) {}
    suspend fun refreshListings() {}
}
