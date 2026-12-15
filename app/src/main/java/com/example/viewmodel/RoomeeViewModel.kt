package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppNotification
import com.example.data.AuthSessionProvider
import com.example.data.AuthUserSession
import com.example.data.CatboxImageUploader
import com.example.data.ChatMessage
import com.example.data.FilterState
import com.example.data.FirebaseAuthSessionProvider
import com.example.data.ImageUploader
import com.example.data.ListingRepository
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType
import com.example.data.PlatformAnnouncement
import com.example.data.PropertyListing
import com.example.data.RoomeeDataSource
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.effectiveDeposit
import com.example.data.mockListings
import com.example.data.normalizeRoomTypeDisplay
import com.example.notifications.AndroidSystemNotifier
import com.example.notifications.FcmPushManager
import com.example.notifications.NotificationJsonCodec
import com.example.notifications.RoomeeNotificationHelper
import com.example.notifications.RoomeeUpdatesDigestEngine
import com.example.notifications.RoomeeUpdatesWorker
import com.example.notifications.SystemNotifier
import com.example.utils.AndroidNetworkMonitor
import com.example.utils.DataStoreUserPreferences
import com.example.utils.JharkhandDistricts
import com.example.utils.LocationUtils
import com.example.utils.NetworkMonitor
import com.example.utils.OperationType
import com.example.utils.ThemePreference
import com.example.utils.UserPreferencesStore
import com.example.utils.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import com.example.R
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.util.UUID

class RoomeeViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: RoomeeDataSource = ListingRepository(),
    private val authProvider: AuthSessionProvider = FirebaseAuthSessionProvider(),
    private val imageUploader: ImageUploader = CatboxImageUploader(),
    private val initialLoadingDelayMs: Long = 1200L,
    private val networkMonitor: NetworkMonitor = AndroidNetworkMonitor(application),
    private val preferencesStore: UserPreferencesStore = DataStoreUserPreferences(application),
    private val systemNotifier: SystemNotifier = AndroidSystemNotifier(application),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    companion object {
        const val DEFAULT_PAGE_SIZE = 6
    }

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val favoritePropertyIds: StateFlow<Set<String>> = preferencesStore.favoritePropertyIds
    val themePreference: StateFlow<ThemePreference> = preferencesStore.themePreference
    val emailNotificationsEnabled: StateFlow<Boolean> = preferencesStore.emailNotificationsEnabled
    val bookingAlertsEnabled: StateFlow<Boolean> = preferencesStore.bookingAlertsEnabled
    val newListingAlertsEnabled: StateFlow<Boolean> = preferencesStore.newListingAlertsEnabled
    val messageAlertsEnabled: StateFlow<Boolean> = preferencesStore.messageAlertsEnabled
    val periodicUpdatesEnabled: StateFlow<Boolean> = preferencesStore.periodicUpdatesEnabled
    val preferredLanguage: StateFlow<String> = preferencesStore.preferredLanguage
    val selectedDistrict: StateFlow<String> = preferencesStore.selectedDistrict
    val hasCompletedOnboarding: StateFlow<Boolean> = preferencesStore.hasCompletedOnboarding

    private val _preferencesLoaded = MutableStateFlow(false)
    val preferencesLoaded: StateFlow<Boolean> = _preferencesLoaded

    private val authListener: (AuthUserSession?) -> Unit = { session ->
        val nextEmail = session?.email?.trim()?.lowercase()
        if (_currentUserEmail.value != nextEmail) {
            _currentUserEmail.value = nextEmail
        }
        val nextName = session?.displayName?.trim()?.takeIf { it.isNotBlank() }
        if (_currentUserDisplayName.value != nextName) {
            _currentUserDisplayName.value = nextName
        }
    }

    private val _currentUserEmail = MutableStateFlow(
        authProvider.currentVerifiedUser()?.email?.trim()?.lowercase()
    )
    val currentUserEmail: StateFlow<String?> = _currentUserEmail

    private val _currentUserDisplayName = MutableStateFlow(
        authProvider.currentVerifiedUser()?.displayName?.trim()?.takeIf { it.isNotBlank() }
    )
    val currentUserDisplayName: StateFlow<String?> = _currentUserDisplayName

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUserProfile: StateFlow<UserProfile?> = _currentUserEmail.flatMapLatest { email ->
        if (!email.isNullOrBlank() && !email.contains("/")) {
            repository.observeUserProfile(email)
        } else {
            flowOf(null)
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.GET, "users")
        emit(null)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private val _userRole = MutableStateFlow<String?>(null)
    val userRole: StateFlow<String?> = _userRole

    private val _unverifiedLoginEmail = MutableStateFlow<String?>(null)
    val unverifiedLoginEmail: StateFlow<String?> = _unverifiedLoginEmail

    private val _isLoading = MutableStateFlow(initialLoadingDelayMs > 0L)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _isRefreshingNotifications = MutableStateFlow(false)
    val isRefreshingNotifications: StateFlow<Boolean> = _isRefreshingNotifications

    private val _isDetectingLocation = MutableStateFlow(false)
    val isDetectingLocation: StateFlow<Boolean> = _isDetectingLocation

    private var refreshJob: Job? = null
    private var digestRefreshJob: Job? = null

    private val _listingsPageLimit = MutableStateFlow(DEFAULT_PAGE_SIZE)
    val listingsPageLimit: StateFlow<Int> = _listingsPageLimit

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore

    private fun showToast(message: String, duration: Int = Toast.LENGTH_SHORT) {
        try {
            val ctx = getApplication<Application>()
            if (Looper.myLooper() == Looper.getMainLooper()) {
                Toast.makeText(ctx, message, duration).show()
            } else {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(ctx, message, duration).show()
                }
            }
        } catch (_: Exception) {
            // Safe fallback in headless unit test environments
        }
    }

    private fun isCurrentUserAdmin(): Boolean {
        val session = authProvider.currentVerifiedUser() ?: return false
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase() ?: return false
        if (!session.isEmailVerified || !session.email.equals(activeEmail, ignoreCase = true)) {
            return false
        }
        val profile = currentUserProfile.value
        return profile != null &&
            profile.email.equals(activeEmail, ignoreCase = true) &&
            profile.role.equals("Admin", ignoreCase = true)
    }

    fun refreshConnectivity(): Boolean {
        val online = networkMonitor.checkConnectivityNow()
        if (!online) {
            showToast(
                "No internet connection. Connect to Wi-Fi or mobile data so Roomee works effectively.",
                Toast.LENGTH_LONG
            )
        }
        return online
    }

    private fun requireInternet(actionName: String): Boolean {
        val online = networkMonitor.checkConnectivityNow()
        if (!online) {
            showToast(
                "Internet connection required to $actionName. Please connect to Wi-Fi or mobile data.",
                Toast.LENGTH_LONG
            )
            return false
        }
        return true
    }

    fun refreshListings() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _isRefreshing.value = true
            try {
                if (requireInternet("refresh listings")) {
                    withTimeout(12_000L) {
                        repository.refreshListings()
                    }
                    _listingsPageLimit.value = DEFAULT_PAGE_SIZE
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, "listings")
                showToast("Couldn't refresh stays right now. Please try again.")
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun loadMoreListings(totalAvailable: Int) {
        if (_isLoadingMore.value || _listingsPageLimit.value >= totalAvailable) return
        _isLoadingMore.value = true
        try {
            _listingsPageLimit.update { current ->
                (current + DEFAULT_PAGE_SIZE).coerceAtMost(totalAvailable)
            }
        } finally {
            _isLoadingMore.value = false
        }
    }

    fun resetListingsPagination() {
        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
    }

    fun toggleFavorite(propertyId: String) {
        if (propertyId.isBlank()) return
        viewModelScope.launch {
            preferencesStore.toggleFavorite(propertyId)
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            preferencesStore.setThemePreference(preference)
        }
    }

    fun setEmailNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setEmailNotificationsEnabled(enabled)
        }
    }

    private fun syncTopicsNow() {
        FcmPushManager.syncTopicSubscriptions(
            bookingAlerts = bookingAlertsEnabled.value,
            newListingAlerts = newListingAlertsEnabled.value,
            messageAlerts = messageAlertsEnabled.value,
            periodicUpdates = periodicUpdatesEnabled.value
        )
    }

    fun syncPushRegistrations() {
        syncTopicsNow()
        if (periodicUpdatesEnabled.value) {
            runCatching { RoomeeUpdatesWorker.schedulePeriodicUpdates(getApplication()) }
        }
        FcmPushManager.syncTokenAsync(getApplication(), _currentUserEmail.value) { token ->
            val email = _currentUserEmail.value?.trim()?.lowercase()
            if (!email.isNullOrBlank()) {
                viewModelScope.launch {
                    runCatching { repository.updateUserFcmToken(email, token) }
                }
            }
        }
    }

    fun sendTestMobilePush() {
        val notif = AppNotification(
            id = "test_push_${System.currentTimeMillis()}",
            title = "Roomee Mobile Push Ready",
            message = "Alerts active for bookings, messages, and new stays.",
            category = NotificationCategory.REGULAR_UPDATE,
            targetType = NotificationTargetType.NONE,
            timestamp = System.currentTimeMillis()
        )
        pushNotification(notif, dispatchSystemAlert = true)
    }

    fun setBookingAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setBookingAlertsEnabled(enabled)
            syncTopicsNow()
        }
    }

    fun setNewListingAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setNewListingAlertsEnabled(enabled)
            syncTopicsNow()
        }
    }

    fun setMessageAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setMessageAlertsEnabled(enabled)
            syncTopicsNow()
        }
    }

    fun setPeriodicUpdatesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setPeriodicUpdatesEnabled(enabled)
            syncTopicsNow()
            runCatching {
                val ctx = getApplication<Application>()
                if (enabled) {
                    RoomeeUpdatesWorker.schedulePeriodicUpdates(ctx)
                } else {
                    RoomeeUpdatesWorker.cancelPeriodicUpdates(ctx)
                }
            }
        }
    }

    fun setPreferredLanguage(language: String) {
        viewModelScope.launch {
            preferencesStore.setPreferredLanguage(language)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesStore.setOnboardingCompleted(true)
        }
    }

    fun loginWithGoogleToken(idToken: String, onComplete: () -> Unit = {}) {
        if (!requireInternet("sign in")) {
            onComplete()
            return
        }
        authProvider.signInWithGoogleToken(
            idToken = idToken,
            onSuccess = { session ->
                if (!session.isEmailVerified) {
                    showToast("Google account email must be verified.", Toast.LENGTH_LONG)
                    authProvider.signOut()
                    _currentUserEmail.value = null
                    _currentUserDisplayName.value = null
                    onComplete()
                    return@signInWithGoogleToken
                }
                _currentUserDisplayName.value = session.displayName?.trim()?.takeIf { it.isNotBlank() }
                _currentUserEmail.value = session.email.trim().lowercase()
                onComplete()
            },
            onFailure = { e ->
                showToast("Google sign-in failed: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG)
                onComplete()
            }
        )
    }

    fun clearUnverifiedLoginNotice() {
        _unverifiedLoginEmail.value = null
    }

    fun loginWithEmail(email: String, pass: String, context: Context, onComplete: () -> Unit) {
        if (!requireInternet("sign in")) {
            onComplete()
            return
        }
        _unverifiedLoginEmail.value = null
        val cleanEmail = email.trim().lowercase()
        authProvider.signInWithEmail(
            email = cleanEmail,
            pass = pass,
            onSuccess = { session ->
                if (!session.isEmailVerified) {
                    _unverifiedLoginEmail.value = cleanEmail
                    showToast("Please verify your email before signing in.", Toast.LENGTH_LONG)
                    authProvider.signOut()
                    _currentUserEmail.value = null
                    _currentUserDisplayName.value = null
                    onComplete()
                    return@signInWithEmail
                }
                _unverifiedLoginEmail.value = null
                _currentUserEmail.value = session.email.trim().lowercase()
                onComplete()
            },
            onFailure = { e ->
                showToast("Login failed: ${e.localizedMessage ?: "Invalid credentials"}")
                onComplete()
            }
        )
    }

    fun resendVerificationEmail(email: String, pass: String, onComplete: () -> Unit = {}) {
        if (!requireInternet("resend verification email")) {
            onComplete()
            return
        }
        val cleanEmail = email.trim().lowercase()
        authProvider.resendVerificationEmail(cleanEmail, pass) { success, message ->
            showToast(
                message ?: if (success) "Verification email sent." else "Could not resend verification email.",
                Toast.LENGTH_LONG
            )
            onComplete()
        }
    }

    fun registerWithEmail(email: String, pass: String, context: Context, onComplete: () -> Unit) {
        if (!requireInternet("register an account")) {
            onComplete()
            return
        }
        val cleanEmail = email.trim().lowercase()
        authProvider.registerWithEmail(
            email = cleanEmail,
            pass = pass,
            onSuccess = { _, verificationSent, verificationError ->
                if (verificationSent) {
                    showToast(
                        "Registration successful! Please check your email to verify your account.",
                        Toast.LENGTH_LONG
                    )
                } else {
                    showToast(
                        "Account created, but verification email failed: ${verificationError ?: ""}",
                        Toast.LENGTH_LONG
                    )
                }
                authProvider.signOut()
                _currentUserEmail.value = null
                _currentUserDisplayName.value = null
                onComplete()
            },
            onFailure = { e ->
                showToast("Registration failed: ${e.localizedMessage ?: "Unable to register"}")
                onComplete()
            }
        )
    }

    fun saveProfile(
        profile: UserProfile,
        context: Context? = null,
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (!requireInternet("save your profile")) {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            try {
                val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
                val cleanEmail = profile.email.trim().lowercase()
                if (cleanEmail.isBlank() || cleanEmail.contains("/")) {
                    showToast("Invalid profile email", Toast.LENGTH_LONG)
                    onComplete(false)
                    return@launch
                }
                if (activeEmail == null || (activeEmail != cleanEmail && !isCurrentUserAdmin())) {
                    showToast("Unauthorized profile modification", Toast.LENGTH_LONG)
                    onComplete(false)
                    return@launch
                }
                val safeRole = when {
                    isCurrentUserAdmin() && profile.role in listOf("Room Finder", "Room Lister", "Admin") -> profile.role
                    profile.role in listOf("Room Finder", "Room Lister") -> profile.role
                    else -> "Room Finder"
                }
                val preservedToken = profile.fcmToken
                    .ifBlank { currentUserProfile.value?.fcmToken.orEmpty() }
                    .ifBlank { preferencesStore.fcmToken.value }
                val finalProfile = profile.copy(
                    email = cleanEmail,
                    name = profile.name.trim().take(120),
                    phone = profile.phone.trim().take(30),
                    role = safeRole,
                    bio = profile.bio.trim().take(500),
                    gender = profile.gender.trim().take(30),
                    universityOrWorkplace = profile.universityOrWorkplace.trim().take(150),
                    fcmToken = preservedToken
                )
                repository.saveUserProfile(finalProfile)
                if (cleanEmail == activeEmail) {
                    _userRole.value = finalProfile.role
                }
                onComplete(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/${profile.email}")
                showToast("Failed to save profile: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG)
                onComplete(false)
            }
        }
    }

    fun logout() {
        val outgoingEmail = _currentUserEmail.value?.trim()?.lowercase()
        _currentUserEmail.value = null
        _currentUserDisplayName.value = null
        _userRole.value = null
        _eventNotifications.value = emptyList()
        try {
            authProvider.signOut()
        } catch (e: Exception) {
            Log.e("RoomeeViewModel", "Sign out error", e)
        }

        viewModelScope.launch {
            withContext(NonCancellable) {
                if (!outgoingEmail.isNullOrBlank()) {
                    runCatching { repository.clearUserFcmToken(outgoingEmail) }
                }
                runCatching { preferencesStore.clearAccountSessionData() }
                try {
                    CredentialManager.create(getApplication())
                        .clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state")
                }
            }
        }
    }

    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState

    val uiState: StateFlow<List<PropertyListing>> = combine(
        repository.allListings,
        _filterState
    ) { listings, filters ->
        val filtered = listings.filter { listing ->
            val matchesGender = filters.gender == "All" || listing.genderAllowed.equals(filters.gender, ignoreCase = true)
            val matchesDistrict = JharkhandDistricts.resolveDistrict(listing).equals(filters.district, ignoreCase = true)
            val matchesLocality = filters.locality == "All" ||
                listing.locality.equals(filters.locality, ignoreCase = true) ||
                listing.locality.startsWith("${filters.locality},", ignoreCase = true)
            val matchesPrice = listing.rentPerMonth in filters.minPrice.toInt()..filters.maxPrice.toInt()

            val matchesAccommodation = when (filters.accommodationType) {
                "Single Bed" -> listing.roomType.equals("Single Bed", ignoreCase = true) ||
                    listing.roomType.equals("Single Room", ignoreCase = true) ||
                    listing.roomType.contains("Single", ignoreCase = true)
                "Double Bed" -> listing.roomType.equals("Double Bed", ignoreCase = true) ||
                    listing.roomType.equals("Shared Room", ignoreCase = true) ||
                    listing.roomType.equals("PG", ignoreCase = true) ||
                    listing.roomType.contains("Double", ignoreCase = true) ||
                    listing.roomType.contains("Shared", ignoreCase = true)
                "1BHK" -> listing.roomType.equals("1BHK", ignoreCase = true) ||
                    listing.roomType.equals("Private Flat", ignoreCase = true) ||
                    listing.roomType.contains("1 BHK", ignoreCase = true)
                "2BHK" -> listing.roomType.equals("2BHK", ignoreCase = true) ||
                    listing.roomType.contains("2 BHK", ignoreCase = true) ||
                    listing.title.contains("2BHK", ignoreCase = true)
                "Hostels & PGs" -> listing.roomType.contains("PG", ignoreCase = true) ||
                    listing.roomType.contains("Shared", ignoreCase = true) ||
                    listing.roomType.contains("Double", ignoreCase = true) ||
                    listing.title.contains("Hostel", ignoreCase = true) ||
                    listing.title.contains("PG", ignoreCase = true)
                "Private Rooms" -> listing.roomType.contains("Room", ignoreCase = true) ||
                    listing.roomType.contains("Flat", ignoreCase = true) ||
                    listing.roomType.contains("Single Bed", ignoreCase = true) ||
                    listing.roomType.contains("BHK", ignoreCase = true)
                else -> true
            }

            val matchesLandmark = if (filters.landmark != "None") {
                val landmarkCoords = when (filters.landmark) {
                    "St. Columba's College" -> Pair(23.9985, 85.3582)
                    "VBU" -> Pair(24.0110, 85.3620)
                    "Annada College" -> Pair(23.9900, 85.3595)
                    else -> Pair(23.9935, 85.3585)
                }
                val dist = LocationUtils.calculateDistance(
                    landmarkCoords.first,
                    landmarkCoords.second,
                    listing.lat,
                    listing.lng
                )
                dist <= filters.maxDistanceKm
            } else {
                true
            }

            matchesGender && matchesDistrict && matchesLocality && matchesPrice && matchesAccommodation && matchesLandmark
        }

        when (filters.sortOrder) {
            "Price: Low to High" -> filtered.sortedBy { it.rentPerMonth }
            "Price: High to Low" -> filtered.sortedByDescending { it.rentPerMonth }
            else -> filtered
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.LIST, "listings")
        emit(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allListingsRaw: StateFlow<List<PropertyListing>> = repository.allListings
        .catch { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.LIST, "listings")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private data class ScopedRequestsSnapshot(
        val email: String?,
        val role: String?,
        val requests: List<VisitRequest>
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scopedVisitRequestsFlow: Flow<ScopedRequestsSnapshot> = combine(
        _currentUserEmail,
        currentUserProfile
    ) { email, profile ->
        email?.trim()?.lowercase() to profile?.role
    }.flatMapLatest { (email, role) ->
        if (email.isNullOrBlank()) {
            flowOf(ScopedRequestsSnapshot(null, null, emptyList()))
        } else {
            val baseFlow = when (role) {
                "Admin" -> repository.allVisitRequests
                "Room Lister" -> combine(
                    repository.getVisitRequestsByRequester(email),
                    repository.getVisitRequestsByOwner(email)
                ) { byRequester, byOwner ->
                    (byRequester + byOwner).distinctBy {
                        it.id.ifBlank { "${it.propertyId}_${it.requesterEmail}_${it.date}_${it.bookingType}" }
                    }
                }
                else -> repository.getVisitRequestsByRequester(email)
            }
            baseFlow.map { list -> ScopedRequestsSnapshot(email, role, list) }
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.LIST, "visit_requests")
        emit(ScopedRequestsSnapshot(_currentUserEmail.value?.trim()?.lowercase(), null, emptyList()))
    }

    val visitRequests: StateFlow<List<VisitRequest>> = scopedVisitRequestsFlow
        .map { snapshot ->
            snapshot.requests.sortedWith(
                compareByDescending<VisitRequest> { it.createdAt }
                    .thenBy { if (it.status == "Pending") 0 else 1 }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val pendingBookingsCount: StateFlow<Int> = visitRequests
        .combine(_currentUserEmail) { list, email ->
            if (email.isNullOrBlank()) 0 else list.count { it.status.equals("Pending", ignoreCase = true) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val _eventNotifications = MutableStateFlow(
        NotificationJsonCodec.decode(preferencesStore.storedNotificationsJson.value)
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val announcements: StateFlow<List<PlatformAnnouncement>> = _currentUserEmail
        .flatMapLatest { repository.allAnnouncements }
        .catch { e ->
            if (e is CancellationException) throw e
            val fsError = e as? FirebaseFirestoreException
            if (fsError?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.LIST, "announcements")
            }
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val notifications: StateFlow<List<AppNotification>> = combine(
        _eventNotifications,
        announcements,
        preferencesStore.readNotificationIds,
        preferencesStore.dismissedNotificationIds
    ) { events, announcementList, readIds, dismissedIds ->
        val announcementNotifs = announcementList
            .filter { it.title.isNotBlank() }
            .map { ann ->
                AppNotification(
                    id = "ann_${ann.id.ifBlank { ann.createdAt.toString() }}",
                    title = ann.title,
                    message = ann.message,
                    category = NotificationCategory.REGULAR_UPDATE,
                    targetType = if (ann.targetPropertyId.isNotBlank()) NotificationTargetType.PROPERTY else NotificationTargetType.NONE,
                    targetId = ann.targetPropertyId,
                    timestamp = ann.createdAt,
                    isRead = false
                )
            }

        (events + announcementNotifs)
            .filter { it.id !in dismissedIds }
            .distinctBy { it.id }
            .distinctBy { notif ->
                when {
                    notif.id.startsWith("digest_") -> "digest|${notif.title}|${notif.message}"
                    notif.category == NotificationCategory.MESSAGE -> "msg|${notif.id}"
                    else -> "${notif.category.name}|${notif.title}|${notif.message}|${notif.targetId}"
                }
            }
            .map { it.copy(isRead = it.isRead || it.id in readIds) }
            .sortedByDescending { it.timestamp }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val unreadNotificationsCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val postedSystemKeys = mutableSetOf<String>()

    private fun isAlertEnabledForCategory(category: NotificationCategory): Boolean = when (category) {
        NotificationCategory.BOOKING_CONFIRMATION -> bookingAlertsEnabled.value
        NotificationCategory.NEW_LISTING -> newListingAlertsEnabled.value
        NotificationCategory.MESSAGE -> messageAlertsEnabled.value
        NotificationCategory.REGULAR_UPDATE -> periodicUpdatesEnabled.value
    }

    private fun isAlreadyShownOrHandled(notification: AppNotification): Boolean {
        val key = RoomeeNotificationHelper.dedupeKey(notification)
        val shownIds = preferencesStore.shownNotificationIds.value
        val readIds = preferencesStore.readNotificationIds.value
        val dismissedIds = preferencesStore.dismissedNotificationIds.value
        return notification.id in postedSystemKeys ||
            key in postedSystemKeys ||
            notification.id in shownIds ||
            key in shownIds ||
            notification.id in readIds ||
            key in readIds ||
            notification.id in dismissedIds ||
            key in dismissedIds
    }

    private fun notifyOnceIfNeeded(notification: AppNotification, allowSystemAlert: Boolean) {
        if (!allowSystemAlert || !isAlertEnabledForCategory(notification.category)) return
        if (isAlreadyShownOrHandled(notification)) return
        val key = RoomeeNotificationHelper.dedupeKey(notification)
        postedSystemKeys.add(notification.id)
        postedSystemKeys.add(key)
        viewModelScope.launch {
            preferencesStore.markNotificationsShown(listOf(notification.id, key))
        }
        systemNotifier.notify(notification)
    }

    private fun isSameContentNotification(a: AppNotification, b: AppNotification): Boolean {
        if (a.id == b.id) return true
        if (a.category == NotificationCategory.MESSAGE || b.category == NotificationCategory.MESSAGE) {
            return false
        }
        return a.category == b.category &&
            a.title == b.title &&
            a.message == b.message &&
            a.targetId == b.targetId
    }

    private fun pushNotification(notification: AppNotification, dispatchSystemAlert: Boolean) {
        val key = RoomeeNotificationHelper.dedupeKey(notification)
        if (notification.id in preferencesStore.dismissedNotificationIds.value ||
            key in preferencesStore.dismissedNotificationIds.value
        ) {
            return
        }
        var inserted = false
        _eventNotifications.update { current ->
            if (current.any { isSameContentNotification(it, notification) || RoomeeNotificationHelper.dedupeKey(it) == key }) {
                current
            } else {
                inserted = true
                (listOf(notification) + current)
                    .sortedByDescending { it.timestamp }
                    .take(50)
            }
        }
        if (inserted) {
            viewModelScope.launch {
                preferencesStore.saveNotificationsJson(NotificationJsonCodec.encode(_eventNotifications.value))
            }
            notifyOnceIfNeeded(notification, allowSystemAlert = dispatchSystemAlert)
        }
    }

    fun markNotificationRead(id: String) {
        if (id.isBlank()) return
        _eventNotifications.update { list ->
            list.map { if (it.id == id) it.copy(isRead = true) else it }
        }
        viewModelScope.launch {
            preferencesStore.markNotificationRead(id)
            preferencesStore.saveNotificationsJson(NotificationJsonCodec.encode(_eventNotifications.value))
        }
    }

    fun markAllNotificationsRead() {
        val currentIds = notifications.value.map { it.id }
        _eventNotifications.update { list -> list.map { it.copy(isRead = true) } }
        viewModelScope.launch {
            preferencesStore.markNotificationsRead(currentIds)
            preferencesStore.saveNotificationsJson(NotificationJsonCodec.encode(_eventNotifications.value))
        }
    }

    fun clearNotifications() {
        val keys = notifications.value.flatMap { listOf(it.id, RoomeeNotificationHelper.dedupeKey(it)) }.distinct()
        _eventNotifications.value = emptyList()
        postedSystemKeys.addAll(keys)
        viewModelScope.launch {
            preferencesStore.clearAllNotifications(keys)
        }
    }

    fun refreshUpdatesDigest(force: Boolean = true) {
        if (force && digestRefreshJob?.isActive == true) return
        val job = viewModelScope.launch {
            if (force) _isRefreshingNotifications.value = true
            try {
                preferencesStore.awaitLoaded()
                val stored = NotificationJsonCodec.decode(preferencesStore.storedNotificationsJson.value)
                val dismissedIds = preferencesStore.dismissedNotificationIds.value
                if (stored.isNotEmpty()) {
                    _eventNotifications.update { current ->
                        (current + stored)
                            .filter { it.id !in dismissedIds }
                            .distinctBy { it.id }
                            .sortedByDescending { it.timestamp }
                            .take(50)
                    }
                }

                val now = System.currentTimeMillis()
                val lastTs = preferencesStore.lastDigestTimestamp.value
                if (!force) {
                    if (!periodicUpdatesEnabled.value) return@launch
                    if (lastTs > 0L && (now - lastTs) < RoomeeUpdatesDigestEngine.DIGEST_INTERVAL_MS) {
                        return@launch
                    }
                }

                if (force && networkMonitor.checkConnectivityNow()) {
                    runCatching {
                        withTimeout(10_000L) {
                            repository.refreshListings()
                        }
                    }
                }
                val currentListings = allListingsRaw.value.ifEmpty {
                    runCatching { repository.allListings.first() }.getOrDefault(emptyList())
                }
                val currentAnnouncements = announcements.value.ifEmpty {
                    runCatching { repository.allAnnouncements.first() }.getOrDefault(emptyList())
                }
                val digest = RoomeeUpdatesDigestEngine.buildDigestNotification(
                    listings = currentListings,
                    visitRequests = visitRequests.value,
                    announcements = currentAnnouncements,
                    userEmail = _currentUserEmail.value,
                    nowMs = now
                )
                if (digest != null) {
                    val digestKey = RoomeeNotificationHelper.dedupeKey(digest)
                    val alreadyHasSameDigest = _eventNotifications.value.any { existing ->
                        existing.id == digest.id ||
                            RoomeeNotificationHelper.dedupeKey(existing) == digestKey ||
                            (existing.id.startsWith("digest_") &&
                                existing.title == digest.title &&
                                existing.message == digest.message)
                    }
                    if (alreadyHasSameDigest) {
                        if (force) {
                            showToast("All caught up — no new updates")
                        }
                    } else if (!force && isAlreadyShownOrHandled(digest)) {
                        // Already shown, read, or dismissed earlier; do not re-trigger automatically
                    } else {
                        if (force && digest.id in preferencesStore.dismissedNotificationIds.value) {
                            preferencesStore.restoreDismissedNotification(digest.id)
                        }
                        if (force || digest.id !in preferencesStore.dismissedNotificationIds.value) {
                            var replacedOrInserted = false
                            _eventNotifications.update { current ->
                                val stillSame = current.any {
                                    it.id == digest.id ||
                                        RoomeeNotificationHelper.dedupeKey(it) == digestKey ||
                                        (it.id.startsWith("digest_") &&
                                            it.title == digest.title &&
                                            it.message == digest.message)
                                }
                                if (stillSame) {
                                    current
                                } else {
                                    replacedOrInserted = true
                                    val withoutOldDigests = current.filterNot { it.id.startsWith("digest_") }
                                    (listOf(digest) + withoutOldDigests)
                                        .sortedByDescending { it.timestamp }
                                        .take(50)
                                }
                            }
                            if (replacedOrInserted) {
                                preferencesStore.saveNotificationsJson(NotificationJsonCodec.encode(_eventNotifications.value))
                                notifyOnceIfNeeded(digest, allowSystemAlert = periodicUpdatesEnabled.value)
                            }
                        }
                    }
                } else if (force) {
                    showToast("No updates available yet")
                }
                preferencesStore.setLastDigestTimestamp(now)
            } finally {
                if (force) _isRefreshingNotifications.value = false
            }
        }
        if (force) {
            digestRefreshJob = job
        }
    }

    fun publishAnnouncement(
        title: String,
        message: String,
        category: String = "Update",
        targetPropertyId: String = "",
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (!requireInternet("publish announcement")) {
            onComplete(false)
            return
        }
        if (!isCurrentUserAdmin()) {
            showToast("Unauthorized: Admin privileges required")
            onComplete(false)
            return
        }
        val cleanTitle = title.trim().take(150)
        val cleanMessage = message.trim().take(600)
        if (cleanTitle.isBlank() || cleanMessage.isBlank()) {
            showToast("Please enter both an update title and message")
            onComplete(false)
            return
        }
        viewModelScope.launch {
            try {
                val announcement = PlatformAnnouncement(
                    title = cleanTitle,
                    message = cleanMessage,
                    category = category.trim().ifBlank { "Update" }.take(40),
                    targetPropertyId = targetPropertyId.trim().take(128),
                    createdAt = System.currentTimeMillis(),
                    createdBy = _currentUserEmail.value?.trim()?.lowercase().orEmpty()
                )
                repository.insertAnnouncement(announcement)
                showToast("Update published to all users!")
                onComplete(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fsErr = e as? FirebaseFirestoreException
                if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    showToast(
                        "Publish the updated firestore.rules (announcements) in Firebase Console first.",
                        Toast.LENGTH_LONG
                    )
                } else {
                    handleFirestoreError(e, OperationType.CREATE, "announcements")
                    showToast("Failed to publish update: ${e.localizedMessage ?: "Unknown error"}")
                }
                onComplete(false)
            }
        }
    }

    fun deleteAnnouncement(id: String) {
        if (!requireInternet("delete announcement")) return
        if (!isCurrentUserAdmin() || id.isBlank()) return
        viewModelScope.launch {
            try {
                repository.deleteAnnouncement(id)
                showToast("Announcement removed")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "announcements/$id")
            }
        }
    }

    init {
        try {
            authProvider.addAuthStateListener(authListener)
        } catch (_: Exception) {
        }

        viewModelScope.launch {
            preferencesStore.selectedDistrict
                .map { it.trim() }
                .distinctUntilChanged()
                .collect { saved ->
                    val resolved = JharkhandDistricts.findByNameOrAlias(saved)?.name
                    if (resolved != null && _filterState.value.district != resolved) {
                        _filterState.update { it.copy(district = resolved, locality = "All") }
                        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
                    }
                }
        }

        viewModelScope.launch {
            currentUserProfile.collect { profile ->
                _userRole.value = profile?.role
            }
        }

        viewModelScope.launch {
            var lastSyncedEmail: String? = null
            _currentUserEmail.collect { email ->
                val clean = email?.trim()?.lowercase()
                if (!clean.isNullOrBlank() && clean != lastSyncedEmail) {
                    lastSyncedEmail = clean
                    syncPushRegistrations()
                }
            }
        }

        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            val stored = NotificationJsonCodec.decode(preferencesStore.storedNotificationsJson.value)
            val dismissedIds = preferencesStore.dismissedNotificationIds.value
            if (stored.isNotEmpty()) {
                _eventNotifications.update { current ->
                    (current + stored)
                        .filter { it.id !in dismissedIds }
                        .distinctBy { it.id }
                        .sortedByDescending { it.timestamp }
                        .take(50)
                }
                stored.forEach { n ->
                    postedSystemKeys.add(n.id)
                    postedSystemKeys.add(RoomeeNotificationHelper.dedupeKey(n))
                }
            }
            postedSystemKeys.addAll(preferencesStore.shownNotificationIds.value)
            postedSystemKeys.addAll(preferencesStore.readNotificationIds.value)
            postedSystemKeys.addAll(dismissedIds)
        }

        // 1. Live New Listings & Verification Updates detector
        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            var baselineReady = false
            val knownListingIds = mutableSetOf<String>()
            val knownVerifiedIds = mutableSetOf<String>()
            var digestEvaluatedOnStartup = false

            repository.allListings
                .catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "listings")
                }
                .collect { listings ->
                    if (!baselineReady) {
                        listings.forEach { listing ->
                            if (listing.id.isNotBlank()) {
                                knownListingIds.add(listing.id)
                                if (listing.isVerified) knownVerifiedIds.add(listing.id)
                            }
                        }
                        baselineReady = true
                        if (!digestEvaluatedOnStartup && listings.isNotEmpty()) {
                            digestEvaluatedOnStartup = true
                            refreshUpdatesDigest(force = false)
                        }
                    } else {
                        val now = System.currentTimeMillis()
                        listings.forEach { listing ->
                            val id = listing.id
                            if (id.isNotBlank() && id !in knownListingIds) {
                                knownListingIds.add(id)
                                if (listing.isVerified) knownVerifiedIds.add(id)
                                pushNotification(
                                    AppNotification(
                                        id = "listing_new_$id",
                                        title = "New Stay in ${listing.locality}",
                                        message = "${listing.title} • ₹${listing.rentPerMonth}/mo • ${normalizeRoomTypeDisplay(listing.roomType)}",
                                        category = NotificationCategory.NEW_LISTING,
                                        targetType = NotificationTargetType.PROPERTY,
                                        targetId = id,
                                        timestamp = now
                                    ),
                                    dispatchSystemAlert = newListingAlertsEnabled.value
                                )
                            } else if (id.isNotBlank() && listing.isVerified && id !in knownVerifiedIds) {
                                knownVerifiedIds.add(id)
                                pushNotification(
                                    AppNotification(
                                        id = "listing_verified_$id",
                                        title = "Verified Stay",
                                        message = "${listing.title} • ${listing.locality} (₹${listing.rentPerMonth}/mo)",
                                        category = NotificationCategory.NEW_LISTING,
                                        targetType = NotificationTargetType.PROPERTY,
                                        targetId = id,
                                        timestamp = now
                                    ),
                                    dispatchSystemAlert = newListingAlertsEnabled.value
                                )
                            }
                        }
                    }
                }
        }

        // 2. Live Booking Confirmations & Request Updates detector
        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            var baselineKey: String? = null
            val knownRequestStatuses = mutableMapOf<String, String>()

            scopedVisitRequestsFlow.collect { snapshot ->
                val cleanEmail = snapshot.email
                if (cleanEmail.isNullOrBlank()) {
                    baselineKey = null
                    knownRequestStatuses.clear()
                    return@collect
                }
                val requests = snapshot.requests
                val nextKey = "${cleanEmail}|${snapshot.role.orEmpty()}"
                if (baselineKey != nextKey) {
                    knownRequestStatuses.clear()
                    requests.forEach { req ->
                        if (req.id.isNotBlank()) {
                            knownRequestStatuses[req.id] = req.status
                        }
                    }
                    baselineKey = nextKey
                } else {
                    val now = System.currentTimeMillis()
                    requests.forEach { req ->
                        if (req.id.isBlank()) return@forEach
                        val prevStatus = knownRequestStatuses[req.id]
                        if (prevStatus == null) {
                            knownRequestStatuses[req.id] = req.status
                            val isIncomingForHost = req.ownerEmail.equals(cleanEmail, ignoreCase = true) &&
                                !req.requesterEmail.equals(cleanEmail, ignoreCase = true)
                            val title = if (isIncomingForHost) {
                                "New ${req.bookingType}"
                            } else {
                                "${req.bookingType} Requested"
                            }
                            val body = if (isIncomingForHost) {
                                val senderLabel = req.requesterName.trim().ifBlank { "A student" }
                                "$senderLabel • ${req.propertyTitle} (${req.date})"
                            } else {
                                val codePart = if (req.bookingCode.isNotBlank()) " • #${req.bookingCode}" else ""
                                "${req.propertyTitle} • ${req.date}$codePart"
                            }
                            pushNotification(
                                AppNotification(
                                    id = "booking_new_${req.id}_${req.status}",
                                    title = title,
                                    message = body,
                                    category = NotificationCategory.BOOKING_CONFIRMATION,
                                    targetType = NotificationTargetType.BOOKINGS,
                                    targetId = req.propertyId,
                                    timestamp = now
                                ),
                                dispatchSystemAlert = bookingAlertsEnabled.value
                            )
                        } else if (!prevStatus.equals(req.status, ignoreCase = true)) {
                            knownRequestStatuses[req.id] = req.status
                            val (title, body) = when (req.status) {
                                "Accepted" -> {
                                    val slotPart = if (req.timeSlot.isNotBlank()) ", ${req.timeSlot}" else ""
                                    val codePart = if (req.bookingCode.isNotBlank()) " • #${req.bookingCode}" else ""
                                    "${req.bookingType} Confirmed" to
                                        "${req.propertyTitle} • ${req.date}$slotPart$codePart"
                                }
                                "Rejected" -> {
                                    val notePart = if (req.hostResponseNote.isNotBlank()) {
                                        " • ${req.hostResponseNote.trim().take(60)}"
                                    } else {
                                        ""
                                    }
                                    "${req.bookingType} Declined" to
                                        "${req.propertyTitle} • ${req.date}$notePart"
                                }
                                "Cancelled" -> "Booking Cancelled" to
                                    "${req.propertyTitle} • ${req.date}"
                                else -> "${req.bookingType} Updated" to
                                    "${req.propertyTitle} • ${req.status}"
                            }
                            pushNotification(
                                AppNotification(
                                    id = "booking_status_${req.id}_${req.status}_${req.updatedAt}",
                                    title = title,
                                    message = body,
                                    category = NotificationCategory.BOOKING_CONFIRMATION,
                                    targetType = NotificationTargetType.BOOKINGS,
                                    targetId = req.propertyId,
                                    timestamp = now
                                ),
                                dispatchSystemAlert = bookingAlertsEnabled.value
                            )
                        }
                    }
                }
            }
        }

        // 3. Live Incoming Chat Messages detector
        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            var baselineEmail: String? = null
            val knownMessageIds = mutableSetOf<String>()

            @OptIn(ExperimentalCoroutinesApi::class)
            _currentUserEmail.flatMapLatest { email ->
                if (email.isNullOrBlank()) {
                    flowOf(null to emptyList<ChatMessage>())
                } else {
                    repository.observeIncomingMessages(email)
                        .catch { e ->
                            if (e is CancellationException) throw e
                            handleFirestoreError(e, OperationType.LIST, "messages")
                            emit(emptyList())
                        }
                        .map { email to it }
                }
            }.collect { (email, messages) ->
                val cleanEmail = email?.trim()?.lowercase()
                if (cleanEmail.isNullOrBlank()) {
                    baselineEmail = null
                    knownMessageIds.clear()
                    return@collect
                }
                if (baselineEmail != cleanEmail) {
                    knownMessageIds.clear()
                    messages.forEach { msg ->
                        val msgKey = msg.id.ifBlank { "${msg.propertyId}_${msg.senderEmail}_${msg.timestamp}" }
                        knownMessageIds.add(msgKey)
                    }
                    baselineEmail = cleanEmail
                } else {
                    messages.forEach { msg ->
                        val msgKey = msg.id.ifBlank { "${msg.propertyId}_${msg.senderEmail}_${msg.timestamp}" }
                        if (msgKey !in knownMessageIds) {
                            knownMessageIds.add(msgKey)
                            if (!msg.senderEmail.equals(cleanEmail, ignoreCase = true)) {
                                val propTitle = allListingsRaw.value.find { it.id == msg.propertyId }?.title ?: "Roomee Stay"
                                val senderRoleLabel = if (msg.senderEmail.equals(msg.finderEmail, ignoreCase = true)) "Finder" else "Host"
                                pushNotification(
                                    AppNotification(
                                        id = "msg_$msgKey",
                                        title = "$senderRoleLabel • $propTitle",
                                        message = msg.text.trim(),
                                        category = NotificationCategory.MESSAGE,
                                        targetType = NotificationTargetType.CHAT,
                                        targetId = msg.propertyId,
                                        finderEmail = msg.finderEmail,
                                        timestamp = msg.timestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
                                    ),
                                    dispatchSystemAlert = messageAlertsEnabled.value
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Admin Announcements system alert detector
        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            var baselineReady = false
            val knownAnnouncementIds = mutableSetOf<String>()

            repository.allAnnouncements
                .catch { e ->
                    if (e is CancellationException) throw e
                }
                .collect { list ->
                    if (!baselineReady) {
                        list.forEach { ann ->
                            if (ann.id.isNotBlank()) {
                                knownAnnouncementIds.add(ann.id)
                                postedSystemKeys.add("ann_${ann.id}")
                            }
                        }
                        baselineReady = true
                    } else {
                        list.forEach { ann ->
                            if (ann.id.isNotBlank() && ann.id !in knownAnnouncementIds) {
                                knownAnnouncementIds.add(ann.id)
                                val notif = AppNotification(
                                    id = "ann_${ann.id}",
                                    title = ann.title.trim(),
                                    message = ann.message.trim(),
                                    category = NotificationCategory.REGULAR_UPDATE,
                                    targetType = if (ann.targetPropertyId.isNotBlank()) NotificationTargetType.PROPERTY else NotificationTargetType.NONE,
                                    targetId = ann.targetPropertyId,
                                    timestamp = ann.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                                )
                                notifyOnceIfNeeded(notif, allowSystemAlert = periodicUpdatesEnabled.value)
                            }
                        }
                    }
                }
        }

        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            _preferencesLoaded.value = true
        }

        if (initialLoadingDelayMs > 0L) {
            viewModelScope.launch {
                repository.allListings.collect { list ->
                    if (list.isNotEmpty()) {
                        _isLoading.value = false
                    }
                }
            }
            viewModelScope.launch {
                delay(initialLoadingDelayMs)
                _isLoading.value = false
            }
        }
    }

    override fun onCleared() {
        try {
            authProvider.removeAuthStateListener(authListener)
        } catch (_: Exception) {
        }
        try {
            networkMonitor.stop()
        } catch (_: Exception) {
        }
        super.onCleared()
    }

    fun selectDistrict(district: String) {
        val canonical = JharkhandDistricts.findByNameOrAlias(district)?.name ?: return
        _filterState.update { it.copy(district = canonical, locality = "All") }
        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
        viewModelScope.launch {
            preferencesStore.setSelectedDistrict(canonical)
        }
    }

    suspend fun hasSavedDistrict(): Boolean {
        preferencesStore.awaitLoaded()
        return preferencesStore.selectedDistrict.value.trim().isNotBlank()
    }

    fun autoSelectDistrictFromLocation(
        force: Boolean = false,
        onResult: (String?) -> Unit = {}
    ) {
        viewModelScope.launch {
            preferencesStore.awaitLoaded()
            val alreadySelected = preferencesStore.selectedDistrict.value.trim()
            if (!force && alreadySelected.isNotBlank()) {
                onResult(JharkhandDistricts.findByNameOrAlias(alreadySelected)?.name ?: alreadySelected)
                return@launch
            }
            if (!LocationUtils.hasLocationPermission(getApplication())) {
                onResult(null)
                return@launch
            }
            _isDetectingLocation.value = true
            val result = try {
                withContext(ioDispatcher) {
                    runCatching { LocationUtils.detectDistrictResult(getApplication()) }.getOrNull()
                }
            } finally {
                _isDetectingLocation.value = false
            }
            val detected = result?.district
            if (detected != null) {
                selectDistrict(detected)
                if (force) {
                    showToast(getApplication<Application>().getString(R.string.location_detected_city, detected))
                }
                onResult(detected)
            } else {
                if (force) {
                    val msgRes = if (result?.hasFix == true) {
                        R.string.location_outside_jharkhand
                    } else {
                        R.string.location_fix_unavailable
                    }
                    showToast(getApplication<Application>().getString(msgRes))
                }
                onResult(null)
            }
        }
    }

    fun detectCurrentPinLocation(
        onResult: (lat: Double?, lng: Double?, district: String?, locality: String?) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (!LocationUtils.hasLocationPermission(ctx)) {
                onResult(null, null, null, null)
                return@launch
            }
            _isDetectingLocation.value = true
            try {
                val resolved = withContext(ioDispatcher) {
                    val coords = runCatching { LocationUtils.detectCurrentCoordinates(ctx) }.getOrNull()
                        ?: return@withContext null
                    val (lat, lng) = coords
                    val district = runCatching { LocationUtils.resolveDistrictFromCoordinates(ctx, lat, lng) }.getOrNull()
                    val locality = runCatching { LocationUtils.reverseGeocodeLocality(ctx, lat, lng) }.getOrNull()
                    Triple(coords, district, locality)
                }
                if (resolved != null) {
                    val (coords, district, locality) = resolved
                    onResult(coords.first, coords.second, district, locality)
                } else {
                    showToast(ctx.getString(R.string.location_fix_unavailable))
                    onResult(null, null, null, null)
                }
            } finally {
                _isDetectingLocation.value = false
            }
        }
    }

    fun updateFilter(update: (FilterState) -> FilterState) {
        _filterState.update(update)
        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
    }

    fun clearFilters() {
        val currentDistrict = JharkhandDistricts.findByNameOrAlias(_filterState.value.district)?.name
            ?: JharkhandDistricts.DEFAULT_DISTRICT
        _filterState.value = FilterState(district = currentDistrict)
        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
    }

    private fun sanitizeHttpsUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains(" ")) {
            trimmed.take(1000)
        } else {
            ""
        }
    }

    private fun sanitizeHttpsUrlCsv(raw: String): String {
        return raw.split(",")
            .map { sanitizeHttpsUrl(it) }
            .filter { it.isNotBlank() }
            .joinToString(",")
            .take(5000)
    }

    private fun hasValidImageMagicBytes(header: ByteArray, length: Int): Boolean {
        if (length < 4) return false
        val isJpeg = header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        val isPng = length >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        val isGif = header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte()
        val isBmp = header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()
        val isWebp = length >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        val isHeifOrAvif = length >= 8 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        return isJpeg || isPng || isGif || isBmp || isWebp || isHeifOrAvif
    }

    private fun readCompressedImageBytes(context: Context, uri: Uri): ByteArray? {
        return try {
            val mimeType = context.contentResolver.getType(uri)?.trim()?.lowercase()
            if (mimeType != null && !mimeType.startsWith("image/")) {
                return null
            }
            val header = ByteArray(12)
            val headerLen = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.read(header)
            } ?: -1
            if (!hasValidImageMagicBytes(header, headerLen)) {
                return null
            }

            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val width = boundsOptions.outWidth
            val height = boundsOptions.outHeight
            if (width <= 0 || height <= 0) {
                return null
            }

            val maxDim = 1600
            var sampleSize = 1
            if (width > maxDim || height > maxDim) {
                val halfW = width / 2
                val halfH = height / 2
                while ((halfW / sampleSize) >= maxDim && (halfH / sampleSize) >= maxDim) {
                    sampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            bitmap.recycle()
            val compressed = out.toByteArray()
            if (compressed.isEmpty() || compressed.size > 5 * 1024 * 1024) null else compressed
        } catch (e: OutOfMemoryError) {
            Log.e("Upload", "OOM reading image", e)
            null
        } catch (e: Exception) {
            Log.e("Upload", "Error reading image", e)
            null
        }
    }

    fun addListing(
        listing: PropertyListing,
        uris: List<Uri>,
        context: Context,
        onComplete: (Boolean) -> Unit
    ) {
        if (!requireInternet("publish a listing")) {
            onComplete(false)
            return
        }
        val session = authProvider.currentVerifiedUser()
        val activeEmail = (session?.email ?: _currentUserEmail.value)?.trim()?.lowercase()
        if (session == null || !session.isEmailVerified || activeEmail.isNullOrBlank()) {
            showToast("Please sign in with a verified account to publish a listing", Toast.LENGTH_LONG)
            onComplete(false)
            return
        }
        if (listing.title.isBlank() || listing.locality.isBlank() || listing.rentPerMonth <= 0) {
            showToast("Please enter a valid title, locality, and monthly rent", Toast.LENGTH_LONG)
            onComplete(false)
            return
        }

        val appContext = getApplication<Application>().applicationContext
        viewModelScope.launch {
            var completedSuccessfully = false
            try {
                val safeLat = listing.lat.takeIf { !it.isNaN() && it in -90.0..90.0 } ?: 23.9935
                val safeLng = listing.lng.takeIf { !it.isNaN() && it in -180.0..180.0 } ?: 85.3585
                val safeDeposit = if (listing.roomType.isBlank()) {
                    listing.deposit
                } else {
                    effectiveDeposit(listing.roomType, listing.deposit)
                }
                val sanitizedListing = listing.copy(
                    title = listing.title.trim().take(150),
                    description = listing.description.trim().take(2000),
                    locality = listing.locality.trim().take(120),
                    rentPerMonth = listing.rentPerMonth.coerceIn(1, 1_000_000),
                    deposit = safeDeposit.coerceIn(0, 5_000_000),
                    roomsAvailable = listing.roomsAvailable.coerceIn(1, 500),
                    ownerName = listing.ownerName.trim().take(120),
                    // Do not expose host phone numbers in publicly-readable listings documents
                    ownerPhone = "",
                    ownerEmail = activeEmail,
                    lat = safeLat,
                    lng = safeLng,
                    imageUrl = sanitizeHttpsUrl(listing.imageUrl),
                    imageUrls = sanitizeHttpsUrlCsv(listing.imageUrls),
                    isVerified = if (isCurrentUserAdmin()) listing.isVerified else false
                )

                if (uris.isEmpty()) {
                    repository.insertListing(sanitizedListing)
                    completedSuccessfully = true
                    return@launch
                }

                val uploadedUrls = mutableListOf<String>()
                var uploadFailed = false

                withContext(Dispatchers.IO) {
                    for (uri in uris) {
                        val bytes = readCompressedImageBytes(appContext, uri)
                        if (bytes != null && bytes.isNotEmpty()) {
                            val result = imageUploader.uploadJpeg(bytes, "image_${UUID.randomUUID()}.jpg")
                            result.onSuccess { url ->
                                val cleanUrl = sanitizeHttpsUrl(url)
                                if (cleanUrl.isNotBlank()) uploadedUrls.add(cleanUrl) else uploadFailed = true
                            }.onFailure { err ->
                                Log.e("Upload", "Failed to upload image", err)
                                uploadFailed = true
                            }
                        } else {
                            uploadFailed = true
                        }
                    }
                }

                if (uploadFailed) {
                    showToast("Some images failed to upload, continuing with successful ones.", Toast.LENGTH_LONG)
                }

                val updatedListing = sanitizedListing.copy(
                    imageUrl = uploadedUrls.firstOrNull() ?: sanitizedListing.imageUrl,
                    imageUrls = if (uploadedUrls.isNotEmpty()) uploadedUrls.joinToString(",") else sanitizedListing.imageUrls
                )
                repository.insertListing(updatedListing)
                completedSuccessfully = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "listings")
                showToast("Failed to publish listing: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG)
            } finally {
                onComplete(completedSuccessfully)
            }
        }
    }

    private fun generateBookingCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..5).map { chars.random() }.joinToString("")
        return "RM-$suffix"
    }

    private fun isPastBookingDate(dateStr: String): Boolean {
        val formats = listOf("MMM dd, yyyy", "MMM d, yyyy", "yyyy-MM-dd")
        val todayCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        for (pattern in formats) {
            val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                isLenient = false
            }
            val parsed = runCatching { sdf.parse(dateStr.trim()) }.getOrNull()
            if (parsed != null) {
                return parsed.time < todayCal.timeInMillis
            }
        }
        return false
    }

    fun submitVisitRequest(
        propertyId: String,
        propertyTitle: String,
        date: String,
        timeSlot: String = "",
        ownerEmail: String = "",
        bookingType: String = "Schedule Visit",
        roomsRequested: Int = 1,
        stayDurationMonths: Int = 6,
        notes: String = "",
        contactPhone: String = "",
        onResult: (Boolean, VisitRequest?) -> Unit = { _, _ -> }
    ) {
        if (!requireInternet("submit a booking request")) {
            onResult(false, null)
            return
        }
        val session = authProvider.currentVerifiedUser()
        val email = (session?.email ?: _currentUserEmail.value)?.trim()?.lowercase()
        if (session == null || !session.isEmailVerified || email.isNullOrBlank()) {
            showToast("Please sign in with a verified account to submit a request")
            onResult(false, null)
            return
        }
        if (propertyId.isBlank() || propertyId.contains("/")) {
            showToast("Invalid property selected")
            onResult(false, null)
            return
        }

        val listing = allListingsRaw.value.find { it.id == propertyId }
        val normalizedType = when (bookingType.trim()) {
            "Book Room" -> "Book Room"
            "Callback Request" -> "Callback Request"
            else -> "Schedule Visit"
        }
        val safeRooms = roomsRequested.coerceIn(1, 20)

        val resolvedOwnerEmail = (listing?.ownerEmail?.takeIf { it.isNotBlank() } ?: ownerEmail)
            .trim()
            .lowercase()
            .take(254)
        if (resolvedOwnerEmail.isNotBlank() && resolvedOwnerEmail == email) {
            showToast("Hosts cannot submit booking requests for their own listing", Toast.LENGTH_LONG)
            onResult(false, null)
            return
        }

        if (normalizedType == "Book Room" && listing != null && listing.roomsAvailable < safeRooms) {
            val availMsg = if (listing.roomsAvailable <= 0) {
                "No rooms currently available for instant booking. Try scheduling a visit!"
            } else {
                "Only ${listing.roomsAvailable} room(s) available."
            }
            showToast(availMsg, Toast.LENGTH_LONG)
            onResult(false, null)
            return
        }

        val profile = currentUserProfile.value
        val safeDate = date.trim().take(60)
        if (safeDate.isBlank()) {
            showToast("Please select a date")
            onResult(false, null)
            return
        }
        if (isPastBookingDate(safeDate)) {
            showToast("Please select today or a future date", Toast.LENGTH_LONG)
            onResult(false, null)
            return
        }

        val duplicateExists = visitRequests.value.any {
            it.propertyId == propertyId &&
                it.requesterEmail.equals(email, ignoreCase = true) &&
                it.bookingType == normalizedType &&
                it.date == safeDate &&
                (it.status == "Pending" || it.status == "Accepted")
        }
        if (duplicateExists) {
            val dupLabel = if (normalizedType == "Callback Request") "callback request" else "$normalizedType request"
            showToast("You already have an active $dupLabel for this date.", Toast.LENGTH_LONG)
            onResult(false, null)
            return
        }

        val safeTitle = propertyTitle.trim().ifBlank { listing?.title ?: "Property Visit" }.take(150)
        val safeTimeSlot = timeSlot.trim().take(60)
        val name = (profile?.name?.trim()?.ifBlank { email } ?: email).take(120)
        val phone = contactPhone.trim().ifBlank { profile?.phone?.trim() ?: "" }.take(30)
        val uid = session.uid
        val now = System.currentTimeMillis()
        val bookingCode = generateBookingCode()

        viewModelScope.launch {
            try {
                val authoritativeListing = listing ?: repository.getListingById(propertyId)
                if (authoritativeListing == null) {
                    showToast("Selected property is no longer available", Toast.LENGTH_LONG)
                    onResult(false, null)
                    return@launch
                }
                val authoritativeOwner = authoritativeListing.ownerEmail.trim().lowercase().take(254)
                if (authoritativeOwner == email) {
                    showToast("Hosts cannot submit booking requests for their own listing", Toast.LENGTH_LONG)
                    onResult(false, null)
                    return@launch
                }
                if (normalizedType == "Book Room" && authoritativeListing.roomsAvailable < safeRooms) {
                    showToast("Only ${authoritativeListing.roomsAvailable} room(s) available.", Toast.LENGTH_LONG)
                    onResult(false, null)
                    return@launch
                }

                val request = VisitRequest(
                    propertyId = propertyId.trim().take(128),
                    propertyTitle = safeTitle.ifBlank { authoritativeListing.title.take(150) },
                    locality = authoritativeListing.locality.trim().take(120),
                    propertyImageUrl = sanitizeHttpsUrl(authoritativeListing.imageUrl),
                    bookingType = normalizedType,
                    date = safeDate,
                    timeSlot = safeTimeSlot,
                    roomsRequested = safeRooms,
                    stayDurationMonths = stayDurationMonths.coerceIn(1, 36),
                    monthlyRent = authoritativeListing.rentPerMonth.coerceAtLeast(0),
                    securityDeposit = if (authoritativeListing.roomType.isBlank()) {
                        authoritativeListing.deposit.coerceAtLeast(0)
                    } else {
                        effectiveDeposit(authoritativeListing.roomType, authoritativeListing.deposit)
                    },
                    notes = notes.trim().take(500),
                    hostResponseNote = "",
                    bookingCode = bookingCode,
                    createdAt = now,
                    updatedAt = now,
                    status = "Pending",
                    requesterEmail = email,
                    requesterName = name,
                    requesterPhone = phone,
                    requesterUid = uid,
                    ownerEmail = authoritativeOwner
                )
                repository.insertVisitRequest(request)
                onResult(true, request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "visit_requests")
                val msg = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "Permission denied by Firestore rules."
                } else {
                    "Failed to send request: ${e.localizedMessage ?: "Unknown error"}"
                }
                showToast(msg, Toast.LENGTH_LONG)
                onResult(false, null)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getChatMessages(propertyId: String, finderEmail: String): Flow<List<ChatMessage>> {
        val cleanFinder = finderEmail.trim().lowercase()
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        if (activeEmail.isNullOrBlank() || propertyId.isBlank() || cleanFinder.isBlank()) {
            return flowOf(emptyList())
        }

        if (isCurrentUserAdmin() || activeEmail == cleanFinder) {
            return repository.getMessagesForChat(propertyId, cleanFinder)
                .catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "messages")
                    emit(emptyList())
                }
        }

        return combine(repository.allListings, visitRequests) { list, requests ->
            val listingMatch = list.find { it.id == propertyId }?.ownerEmail?.trim()?.lowercase() == activeEmail
            val requestMatch = requests.any {
                it.propertyId == propertyId &&
                    it.requesterEmail.equals(cleanFinder, ignoreCase = true) &&
                    it.ownerEmail.trim().lowercase() == activeEmail
            }
            listingMatch || requestMatch
        }.flatMapLatest { isOwner ->
            if (isOwner) {
                repository.getMessagesForChat(propertyId, cleanFinder)
            } else {
                flowOf(emptyList())
            }
        }.catch { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.LIST, "messages")
            emit(emptyList())
        }
    }

    fun sendMessage(
        propertyId: String,
        finderEmail: String,
        text: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (!requireInternet("send a message")) {
            onComplete(false)
            return
        }
        val session = authProvider.currentVerifiedUser()
        val sender = (session?.email ?: _currentUserEmail.value)?.trim()?.lowercase()
        val cleanFinder = finderEmail.trim().lowercase()
        val trimmed = text.trim().take(2000)
        if (sender.isNullOrBlank() || propertyId.isBlank() || cleanFinder.isBlank() || trimmed.isEmpty()) {
            onComplete(false)
            return
        }

        viewModelScope.launch {
            try {
                val cachedListing = allListingsRaw.value.find { it.id == propertyId }
                    ?: repository.getListingById(propertyId)
                val fallbackOwner = visitRequests.value.find {
                    it.propertyId == propertyId && it.requesterEmail.equals(cleanFinder, ignoreCase = true)
                }?.ownerEmail
                val resolvedOwnerEmail = (cachedListing?.ownerEmail?.takeIf { it.isNotBlank() } ?: fallbackOwner ?: "")
                    .trim()
                    .lowercase()
                val canSend = isCurrentUserAdmin() || sender == cleanFinder ||
                    (resolvedOwnerEmail.isNotBlank() && sender == resolvedOwnerEmail)
                if (!canSend) {
                    showToast("Unauthorized message participant")
                    onComplete(false)
                    return@launch
                }

                repository.insertMessage(
                    ChatMessage(
                        propertyId = propertyId.trim().take(128),
                        finderEmail = cleanFinder,
                        senderEmail = sender,
                        ownerEmail = resolvedOwnerEmail,
                        text = trimmed,
                        timestamp = System.currentTimeMillis()
                    )
                )
                onComplete(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "messages")
                showToast("Failed to send message: ${e.localizedMessage ?: "Unknown error"}")
                onComplete(false)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allUsers: StateFlow<List<UserProfile>> = currentUserProfile.flatMapLatest { profile ->
        if (profile?.role == "Admin") {
            repository.allUsers
        } else {
            flowOf(emptyList())
        }
    }.catch { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.LIST, "users")
        emit(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun deleteListing(id: String, onComplete: () -> Unit = {}) {
        if (!requireInternet("delete this listing")) return
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        val listing = allListingsRaw.value.find { it.id == id }
        val isOwner = listing != null && listing.ownerEmail.equals(activeEmail, ignoreCase = true)
        if (!isCurrentUserAdmin() && !isOwner) {
            showToast("Unauthorized: only the host or admin can delete this listing")
            return
        }
        viewModelScope.launch {
            try {
                repository.deleteListing(id)
                showToast("Property removed successfully")
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "listings/$id")
                showToast("Failed to delete: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun togglePropertyVerification(id: String, isVerified: Boolean) {
        if (!requireInternet("update verification")) return
        if (!isCurrentUserAdmin()) {
            showToast("Unauthorized: Admin privileges required")
            return
        }
        viewModelScope.launch {
            try {
                repository.togglePropertyVerification(id, isVerified)
                val msg = if (isVerified) "Property verified!" else "Property marked unverified"
                showToast(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "listings/$id")
                showToast("Failed to update status: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun updateListing(listing: PropertyListing, onComplete: () -> Unit = {}) {
        if (!requireInternet("update this listing")) return
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        val existing = allListingsRaw.value.find { it.id == listing.id }
        val isOwner = existing != null && existing.ownerEmail.equals(activeEmail, ignoreCase = true)
        if (!isCurrentUserAdmin() && !isOwner) {
            showToast("Unauthorized: only the host or admin can edit this listing")
            return
        }
        viewModelScope.launch {
            try {
                val normalizedDeposit = if (listing.roomType.isBlank()) {
                    listing.deposit
                } else {
                    effectiveDeposit(listing.roomType, listing.deposit)
                }
                val safeListing = if (isCurrentUserAdmin()) {
                    listing.copy(deposit = normalizedDeposit.coerceIn(0, 5_000_000))
                } else {
                    listing.copy(
                        deposit = normalizedDeposit.coerceIn(0, 5_000_000),
                        ownerEmail = existing?.ownerEmail ?: listing.ownerEmail,
                        isVerified = existing?.isVerified ?: false
                    )
                }
                repository.insertListing(safeListing)
                showToast("Property updated successfully")
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "listings/${listing.id}")
                showToast("Failed to update property: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun updateUserRole(email: String, newRole: String) {
        if (!requireInternet("update user role")) return
        val cleanEmail = email.trim().lowercase()
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        val allowedRoles = listOf("Room Finder", "Room Lister", "Admin")
        if (newRole !in allowedRoles) {
            showToast("Invalid role")
            return
        }
        if (!isCurrentUserAdmin()) {
            showToast("Unauthorized: Admin privileges required")
            return
        }
        viewModelScope.launch {
            try {
                repository.updateUserRole(cleanEmail, newRole)
                if (cleanEmail == activeEmail) {
                    _userRole.value = newRole
                }
                showToast("User role changed to $newRole")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "users/$cleanEmail")
                showToast("Failed to update role: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun updateRole(newRole: String) {
        val currentEmail = _currentUserEmail.value?.trim()?.lowercase()
        val allowedRoles = listOf("Room Finder", "Room Lister", "Admin")
        if (newRole !in allowedRoles || (newRole == "Admin" && !isCurrentUserAdmin())) {
            showToast("Unauthorized role selection")
            return
        }
        _userRole.value = newRole
        if (!currentEmail.isNullOrEmpty()) {
            viewModelScope.launch {
                try {
                    repository.updateUserRole(currentEmail, newRole)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.UPDATE, "users/$currentEmail")
                }
            }
        }
    }

    fun updateUserProfile(profile: UserProfile, onComplete: () -> Unit = {}) {
        if (!requireInternet("update profile")) return
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        val cleanEmail = profile.email.trim().lowercase()
        if (cleanEmail.isBlank() || cleanEmail.contains("/")) {
            showToast("Invalid user email")
            return
        }
        if (activeEmail.isNullOrBlank() || (!isCurrentUserAdmin() && activeEmail != cleanEmail)) {
            showToast("Unauthorized profile update")
            return
        }
        viewModelScope.launch {
            try {
                val safeRole = when {
                    isCurrentUserAdmin() && profile.role in listOf("Room Finder", "Room Lister", "Admin") -> profile.role
                    profile.role in listOf("Room Finder", "Room Lister") -> profile.role
                    else -> "Room Finder"
                }
                val finalProfile = profile.copy(
                    email = cleanEmail,
                    name = profile.name.trim().take(120),
                    phone = profile.phone.trim().take(30),
                    role = safeRole,
                    bio = profile.bio.trim().take(500),
                    gender = profile.gender.trim().take(30),
                    universityOrWorkplace = profile.universityOrWorkplace.trim().take(150)
                )
                repository.updateUserProfile(finalProfile)
                if (finalProfile.email == activeEmail) {
                    _userRole.value = finalProfile.role
                }
                showToast("Profile updated")
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "users/$cleanEmail")
                showToast("Failed: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun deleteUser(email: String) {
        if (!requireInternet("delete user")) return
        if (!isCurrentUserAdmin()) {
            showToast("Unauthorized: Admin privileges required")
            return
        }
        val cleanEmail = email.trim().lowercase()
        viewModelScope.launch {
            try {
                repository.deleteUser(cleanEmail)
                showToast("User account deleted")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "users/$cleanEmail")
                showToast("Failed to delete user: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun deleteVisitRequest(id: String) {
        if (!requireInternet("delete booking request")) return
        if (!isCurrentUserAdmin()) {
            showToast("Unauthorized: Admin privileges required")
            return
        }
        viewModelScope.launch {
            try {
                repository.deleteVisitRequest(id)
                showToast("Booking request removed")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "visit_requests/$id")
                showToast("Failed to delete request: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun seedDefaultListings() {
        if (!requireInternet("seed default listings")) return
        if (!isCurrentUserAdmin()) {
            showToast("Unauthorized: Admin privileges required")
            return
        }
        viewModelScope.launch {
            try {
                mockListings.forEach { listing ->
                    repository.insertListing(listing)
                }
                showToast("Default properties seeded to Firestore!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "listings")
                showToast("Seeding failed: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun updateVisitStatus(id: String, status: String, hostResponseNote: String? = null) {
        if (!requireInternet("update booking status")) return
        val session = authProvider.currentVerifiedUser()
        val activeEmail = (session?.email ?: _currentUserEmail.value)?.trim()?.lowercase()
        if (session == null || !session.isEmailVerified || activeEmail.isNullOrBlank()) {
            showToast("Please sign in to update booking status")
            return
        }
        val existingRequest = visitRequests.value.find { it.id == id }
        val listing = existingRequest?.let { req -> allListingsRaw.value.find { it.id == req.propertyId } }
        val isRequester = existingRequest?.requesterEmail?.equals(activeEmail, ignoreCase = true) == true
        val isOwner = existingRequest?.ownerEmail?.equals(activeEmail, ignoreCase = true) == true ||
            listing?.ownerEmail?.equals(activeEmail, ignoreCase = true) == true
        val currentStatus = existingRequest?.status

        val validTransition = when {
            isCurrentUserAdmin() -> status in setOf("Pending", "Accepted", "Rejected", "Cancelled")
            status == "Cancelled" -> isRequester && (currentStatus == null || currentStatus in setOf("Pending", "Accepted"))
            status == "Accepted" -> isOwner && (currentStatus == null || currentStatus in setOf("Pending", "Accepted"))
            status == "Rejected" -> isOwner && (currentStatus == null || currentStatus == "Pending")
            else -> false
        }
        if (!validTransition) {
            showToast("Unauthorized or invalid booking transition")
            return
        }

        viewModelScope.launch {
            try {
                val handledAtomically = if (
                    status == "Accepted" &&
                    existingRequest != null &&
                    existingRequest.status == "Pending" &&
                    existingRequest.bookingType == "Book Room"
                ) {
                    repository.acceptBookRoomTransaction(id, hostResponseNote)
                } else {
                    false
                }

                if (!handledAtomically) {
                    repository.updateVisitRequestStatus(id, status, hostResponseNote)
                    if (
                        status == "Accepted" &&
                        existingRequest != null &&
                        existingRequest.status != "Accepted" &&
                        existingRequest.bookingType == "Book Room" &&
                        existingRequest.propertyId.isNotBlank()
                    ) {
                        val targetListing = listing ?: repository.getListingById(existingRequest.propertyId)
                        if (targetListing != null && targetListing.roomsAvailable > 0) {
                            val updatedCount = (targetListing.roomsAvailable - existingRequest.roomsRequested).coerceAtLeast(0)
                            repository.updateListingRoomsAvailable(targetListing.id, updatedCount)
                        }
                    }
                }
                val feedback = when (status) {
                    "Accepted" -> "Booking confirmed!"
                    "Rejected" -> "Request declined"
                    "Cancelled" -> "Booking cancelled"
                    else -> "Status updated"
                }
                showToast(feedback)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "visit_requests/$id")
                showToast("Failed to update booking: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }
}
