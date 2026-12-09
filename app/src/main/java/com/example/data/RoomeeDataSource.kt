package com.example.data

import kotlinx.coroutines.flow.Flow

interface RoomeeDataSource {
    val allListings: Flow<List<PropertyListing>>
    val allVisitRequests: Flow<List<VisitRequest>>
    val allUsers: Flow<List<UserProfile>>

    fun observeUserProfile(email: String): Flow<UserProfile?>
    fun getVisitRequestsByRequester(email: String): Flow<List<VisitRequest>>
    fun getVisitRequestsByOwner(email: String): Flow<List<VisitRequest>>
    fun getMessagesForChat(propertyId: String, finderEmail: String): Flow<List<ChatMessage>>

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
    suspend fun deleteUser(email: String)
    suspend fun refreshListings() {}
}
