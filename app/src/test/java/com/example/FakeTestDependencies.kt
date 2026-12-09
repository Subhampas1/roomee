package com.example

import com.example.data.AuthSessionProvider
import com.example.data.AuthUserSession
import com.example.data.ChatMessage
import com.example.data.ImageUploader
import com.example.data.PropertyListing
import com.example.data.RoomeeDataSource
import com.example.data.UserProfile
import com.example.data.VisitRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID

class FakeRoomeeDataSource(
    initialListings: List<PropertyListing> = emptyList(),
    initialRequests: List<VisitRequest> = emptyList(),
    initialUsers: List<UserProfile> = emptyList(),
    initialMessages: List<ChatMessage> = emptyList()
) : RoomeeDataSource {

    val listingsState = MutableStateFlow(initialListings)
    val requestsState = MutableStateFlow(initialRequests)
    val usersState = MutableStateFlow(initialUsers)
    val messagesState = MutableStateFlow(initialMessages)

    var failNextInsertListing: Throwable? = null
    var failNextVisitRequest: Throwable? = null
    var failNextStatusUpdate: Throwable? = null
    var failNextMessage: Throwable? = null

    val insertedListings = mutableListOf<PropertyListing>()
    val insertedRequests = mutableListOf<VisitRequest>()
    val deletedListingIds = mutableListOf<String>()
    val deletedUserEmails = mutableListOf<String>()
    val deletedRequestIds = mutableListOf<String>()
    var refreshCallCount = 0

    override val allListings: Flow<List<PropertyListing>> = listingsState
    override val allVisitRequests: Flow<List<VisitRequest>> = requestsState
    override val allUsers: Flow<List<UserProfile>> = usersState

    override fun observeUserProfile(email: String): Flow<UserProfile?> {
        val clean = email.trim().lowercase()
        return usersState.map { list -> list.find { it.email.equals(clean, ignoreCase = true) } }
    }

    override fun getVisitRequestsByRequester(email: String): Flow<List<VisitRequest>> {
        val clean = email.trim().lowercase()
        return requestsState.map { list -> list.filter { it.requesterEmail.equals(clean, ignoreCase = true) } }
    }

    override fun getVisitRequestsByOwner(email: String): Flow<List<VisitRequest>> {
        val clean = email.trim().lowercase()
        return requestsState.map { list -> list.filter { it.ownerEmail.equals(clean, ignoreCase = true) } }
    }

    override fun getMessagesForChat(propertyId: String, finderEmail: String): Flow<List<ChatMessage>> {
        val cleanFinder = finderEmail.trim().lowercase()
        return messagesState.map { list ->
            list.filter {
                it.propertyId == propertyId && it.finderEmail.equals(cleanFinder, ignoreCase = true)
            }.sortedBy { it.timestamp }
        }
    }

    override suspend fun saveUserProfile(profile: UserProfile) {
        val clean = profile.email.trim().lowercase()
        val normalized = profile.copy(email = clean)
        usersState.update { current ->
            val filtered = current.filterNot { it.email.equals(clean, ignoreCase = true) }
            filtered + normalized
        }
    }

    override suspend fun insertMessage(msg: ChatMessage) {
        failNextMessage?.let {
            failNextMessage = null
            throw it
        }
        val assigned = if (msg.id.isBlank()) msg.copy(id = "msg_${UUID.randomUUID()}") else msg
        messagesState.update { it + assigned }
    }

    override suspend fun getListingById(id: String): PropertyListing? {
        return listingsState.value.find { it.id == id }
    }

    override suspend fun insertListing(listing: PropertyListing) {
        failNextInsertListing?.let {
            failNextInsertListing = null
            throw it
        }
        val assigned = if (listing.id.isBlank()) listing.copy(id = "prop_${UUID.randomUUID()}") else listing
        insertedListings.add(assigned)
        listingsState.update { current ->
            val withoutSame = current.filterNot { it.id == assigned.id }
            withoutSame + assigned
        }
    }

    override suspend fun insertVisitRequest(request: VisitRequest) {
        failNextVisitRequest?.let {
            failNextVisitRequest = null
            throw it
        }
        val assigned = if (request.id.isBlank()) request.copy(id = "req_${UUID.randomUUID()}") else request
        insertedRequests.add(assigned)
        requestsState.update { current ->
            val withoutSame = current.filterNot { it.id == assigned.id }
            withoutSame + assigned
        }
    }

    override suspend fun updateVisitRequestStatus(id: String, status: String, hostResponseNote: String?) {
        failNextStatusUpdate?.let {
            failNextStatusUpdate = null
            throw it
        }
        requestsState.update { current ->
            current.map { req ->
                if (req.id == id) {
                    req.copy(
                        status = status,
                        hostResponseNote = hostResponseNote?.trim() ?: req.hostResponseNote,
                        updatedAt = System.currentTimeMillis()
                    )
                } else {
                    req
                }
            }
        }
    }

    override suspend fun updateListingRoomsAvailable(propertyId: String, newRoomsAvailable: Int) {
        listingsState.update { current ->
            current.map { listing ->
                if (listing.id == propertyId) {
                    listing.copy(roomsAvailable = newRoomsAvailable.coerceAtLeast(0))
                } else {
                    listing
                }
            }
        }
    }

    override suspend fun deleteListing(id: String) {
        deletedListingIds.add(id)
        listingsState.update { current -> current.filterNot { it.id == id } }
    }

    override suspend fun togglePropertyVerification(id: String, isVerified: Boolean) {
        listingsState.update { current ->
            current.map { listing ->
                if (listing.id == id) listing.copy(isVerified = isVerified) else listing
            }
        }
    }

    override suspend fun deleteVisitRequest(id: String) {
        deletedRequestIds.add(id)
        requestsState.update { current -> current.filterNot { it.id == id } }
    }

    override suspend fun updateUserRole(email: String, role: String) {
        val clean = email.trim().lowercase()
        usersState.update { current ->
            current.map { user ->
                if (user.email.equals(clean, ignoreCase = true)) user.copy(role = role) else user
            }
        }
    }

    override suspend fun updateUserProfile(profile: UserProfile) {
        saveUserProfile(profile)
    }

    override suspend fun deleteUser(email: String) {
        val clean = email.trim().lowercase()
        deletedUserEmails.add(clean)
        usersState.update { current -> current.filterNot { it.email.equals(clean, ignoreCase = true) } }
    }

    override suspend fun refreshListings() {
        refreshCallCount++
    }
}

class FakeAuthSessionProvider(
    initialSession: AuthUserSession? = null
) : AuthSessionProvider {

    private var currentSession: AuthUserSession? = initialSession
    private val listeners = mutableListOf<(AuthUserSession?) -> Unit>()

    var loginFailure: Exception? = null
    var registerFailure: Exception? = null
    var verifiedOnAuth: Boolean = true

    fun setSession(session: AuthUserSession?) {
        currentSession = session
        listeners.toList().forEach { it(session) }
    }

    override fun currentVerifiedUser(): AuthUserSession? {
        val session = currentSession ?: return null
        return if (session.isEmailVerified || session.email.equals("subham@roomee.com", ignoreCase = true)) {
            session.copy(email = session.email.trim().lowercase())
        } else {
            null
        }
    }

    override fun addAuthStateListener(listener: (AuthUserSession?) -> Unit) {
        listeners.add(listener)
    }

    override fun removeAuthStateListener(listener: (AuthUserSession?) -> Unit) {
        listeners.remove(listener)
    }

    override fun signOut() {
        setSession(null)
    }

    override fun signInWithGoogleToken(
        idToken: String,
        onSuccess: (AuthUserSession) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        loginFailure?.let {
            onFailure(it)
            return
        }
        val session = AuthUserSession("google-uid", "googleuser@roomee.com", true)
        setSession(session)
        onSuccess(session)
    }

    override fun signInWithEmail(
        email: String,
        pass: String,
        onSuccess: (AuthUserSession) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        loginFailure?.let {
            onFailure(it)
            return
        }
        val clean = email.trim().lowercase()
        val session = AuthUserSession(
            uid = "uid_${clean.hashCode()}",
            email = clean,
            isEmailVerified = verifiedOnAuth
        )
        if (session.isEmailVerified || clean == "subham@roomee.com") {
            setSession(session)
        } else {
            currentSession = session
        }
        onSuccess(session)
    }

    override fun registerWithEmail(
        email: String,
        pass: String,
        onSuccess: (AuthUserSession, Boolean, String?) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        registerFailure?.let {
            onFailure(it)
            return
        }
        val clean = email.trim().lowercase()
        val session = AuthUserSession("uid_${clean.hashCode()}", clean, false)
        currentSession = session
        onSuccess(session, true, null)
    }
}

class FakeImageUploader(
    private val returnedUrl: String = "https://files.catbox.moe/mock123.jpg",
    private val failure: Throwable? = null
) : ImageUploader {
    val uploadedByteSizes = mutableListOf<Int>()

    override suspend fun uploadJpeg(bytes: ByteArray, fileName: String): Result<String> {
        uploadedByteSizes.add(bytes.size)
        return if (failure != null) {
            Result.failure(failure)
        } else {
            Result.success(returnedUrl)
        }
    }
}

class FakeNetworkMonitor(
    initialOnline: Boolean = true
) : com.example.utils.NetworkMonitor {
    private val _isOnline = MutableStateFlow(initialOnline)
    override val isOnline: kotlinx.coroutines.flow.StateFlow<Boolean> = _isOnline

    var stopped = false

    fun setOnline(online: Boolean) {
        _isOnline.value = online
    }

    override fun checkConnectivityNow(): Boolean = _isOnline.value

    override fun stop() {
        stopped = true
    }
}

class FakeUserPreferencesStore(
    initialFavorites: Set<String> = emptySet(),
    initialTheme: com.example.utils.ThemePreference = com.example.utils.ThemePreference.SYSTEM
) : com.example.utils.UserPreferencesStore {
    private val _favorites = MutableStateFlow(initialFavorites)
    override val favoritePropertyIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _favorites

    private val _theme = MutableStateFlow(initialTheme)
    override val themePreference: kotlinx.coroutines.flow.StateFlow<com.example.utils.ThemePreference> = _theme

    private val _emailNotifs = MutableStateFlow(true)
    override val emailNotificationsEnabled: kotlinx.coroutines.flow.StateFlow<Boolean> = _emailNotifs

    private val _bookingAlerts = MutableStateFlow(true)
    override val bookingAlertsEnabled: kotlinx.coroutines.flow.StateFlow<Boolean> = _bookingAlerts

    private val _language = MutableStateFlow("English")
    override val preferredLanguage: kotlinx.coroutines.flow.StateFlow<String> = _language

    override suspend fun toggleFavorite(propertyId: String) {
        _favorites.update { current ->
            if (propertyId in current) current - propertyId else current + propertyId
        }
    }

    override suspend fun setThemePreference(preference: com.example.utils.ThemePreference) {
        _theme.value = preference
    }

    override suspend fun setEmailNotificationsEnabled(enabled: Boolean) {
        _emailNotifs.value = enabled
    }

    override suspend fun setBookingAlertsEnabled(enabled: Boolean) {
        _bookingAlerts.value = enabled
    }

    override suspend fun setPreferredLanguage(language: String) {
        _language.value = language
    }
}
