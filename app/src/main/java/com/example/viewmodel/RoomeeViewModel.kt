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
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuthSessionProvider
import com.example.data.AuthUserSession
import com.example.data.CatboxImageUploader
import com.example.data.ChatMessage
import com.example.data.FilterState
import com.example.data.FirebaseAuthSessionProvider
import com.example.data.ImageUploader
import com.example.data.ListingRepository
import com.example.data.PropertyListing
import com.example.data.RoomeeDataSource
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.mockListings
import com.example.utils.AndroidNetworkMonitor
import com.example.utils.DataStoreUserPreferences
import com.example.utils.LocationUtils
import com.example.utils.NetworkMonitor
import com.example.utils.OperationType
import com.example.utils.ThemePreference
import com.example.utils.UserPreferencesStore
import com.example.utils.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

class RoomeeViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: RoomeeDataSource = ListingRepository(),
    private val authProvider: AuthSessionProvider = FirebaseAuthSessionProvider(),
    private val imageUploader: ImageUploader = CatboxImageUploader(),
    private val initialLoadingDelayMs: Long = 1200L,
    private val networkMonitor: NetworkMonitor = AndroidNetworkMonitor(application),
    private val preferencesStore: UserPreferencesStore = DataStoreUserPreferences(application)
) : AndroidViewModel(application) {

    companion object {
        const val DEFAULT_PAGE_SIZE = 6
    }

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val favoritePropertyIds: StateFlow<Set<String>> = preferencesStore.favoritePropertyIds
    val themePreference: StateFlow<ThemePreference> = preferencesStore.themePreference
    val emailNotificationsEnabled: StateFlow<Boolean> = preferencesStore.emailNotificationsEnabled
    val bookingAlertsEnabled: StateFlow<Boolean> = preferencesStore.bookingAlertsEnabled
    val preferredLanguage: StateFlow<String> = preferencesStore.preferredLanguage

    private val authListener: (AuthUserSession?) -> Unit = { session ->
        val nextEmail = session?.email?.trim()?.lowercase()
        if (_currentUserEmail.value != nextEmail) {
            _currentUserEmail.value = nextEmail
        }
    }

    private val _currentUserEmail = MutableStateFlow(
        authProvider.currentVerifiedUser()?.email?.trim()?.lowercase()
    )
    val currentUserEmail: StateFlow<String?> = _currentUserEmail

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

    private val _isLoading = MutableStateFlow(initialLoadingDelayMs > 0L)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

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
        val email = _currentUserEmail.value?.trim()?.lowercase()
        return email == "subham@roomee.com" ||
            currentUserProfile.value?.role.equals("Admin", ignoreCase = true) ||
            _userRole.value.equals("Admin", ignoreCase = true)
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
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                if (requireInternet("refresh listings")) {
                    repository.refreshListings()
                    _listingsPageLimit.value = DEFAULT_PAGE_SIZE
                }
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

    fun setBookingAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setBookingAlertsEnabled(enabled)
        }
    }

    fun setPreferredLanguage(language: String) {
        viewModelScope.launch {
            preferencesStore.setPreferredLanguage(language)
        }
    }

    fun loginWithGoogleToken(idToken: String) {
        if (!requireInternet("sign in")) return
        authProvider.signInWithGoogleToken(
            idToken = idToken,
            onSuccess = { session ->
                _currentUserEmail.value = session.email
            },
            onFailure = { e ->
                showToast("Login failed: ${e.localizedMessage ?: "Unknown error"}")
            }
        )
    }

    fun loginWithEmail(email: String, pass: String, context: Context, onComplete: () -> Unit) {
        if (!requireInternet("sign in")) {
            onComplete()
            return
        }
        val cleanEmail = email.trim().lowercase()
        authProvider.signInWithEmail(
            email = cleanEmail,
            pass = pass,
            onSuccess = { session ->
                if (!session.isEmailVerified && session.email != "subham@roomee.com") {
                    showToast("Please verify your email before signing in.", Toast.LENGTH_LONG)
                    authProvider.signOut()
                    _currentUserEmail.value = null
                    onComplete()
                    return@signInWithEmail
                }

                if (session.email == "subham@roomee.com") {
                    val profile = UserProfile(
                        email = "subham@roomee.com",
                        name = "Subham",
                        phone = "",
                        role = "Admin",
                        bio = "System Administrator"
                    )
                    viewModelScope.launch {
                        try {
                            repository.saveUserProfile(profile)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            handleFirestoreError(e, OperationType.WRITE, "users/${session.email}")
                        }
                    }
                }
                _currentUserEmail.value = session.email
                onComplete()
            },
            onFailure = { e ->
                showToast("Login failed: ${e.localizedMessage ?: "Invalid credentials"}")
                onComplete()
            }
        )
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
            onSuccess = { session, verificationSent, verificationError ->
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

                if (session.email == "subham@roomee.com") {
                    val profile = UserProfile(
                        email = "subham@roomee.com",
                        name = "Subham",
                        phone = "",
                        role = "Admin",
                        bio = "System Administrator"
                    )
                    viewModelScope.launch {
                        try {
                            repository.saveUserProfile(profile)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            handleFirestoreError(e, OperationType.WRITE, "users/${session.email}")
                        }
                    }
                    _currentUserEmail.value = session.email
                } else {
                    authProvider.signOut()
                    _currentUserEmail.value = null
                }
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
                    cleanEmail == "subham@roomee.com" -> "Admin"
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
        try {
            authProvider.signOut()
        } catch (e: Exception) {
            Log.e("RoomeeViewModel", "Sign out error", e)
        }
        _currentUserEmail.value = null
        _userRole.value = null
    }

    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState

    val uiState: StateFlow<List<PropertyListing>> = combine(
        repository.allListings,
        _filterState
    ) { listings, filters ->
        val filtered = listings.filter { listing ->
            val matchesGender = filters.gender == "All" || listing.genderAllowed.equals(filters.gender, ignoreCase = true)
            val matchesLocality = filters.locality == "All" || listing.locality.equals(filters.locality, ignoreCase = true)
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

            matchesGender && matchesLocality && matchesPrice && matchesAccommodation && matchesLandmark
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

    init {
        try {
            authProvider.addAuthStateListener(authListener)
        } catch (_: Exception) {
        }

        viewModelScope.launch {
            currentUserProfile.collect { profile ->
                _userRole.value = profile?.role
            }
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

    fun updateFilter(update: (FilterState) -> FilterState) {
        _filterState.update(update)
        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
    }

    fun clearFilters() {
        _filterState.value = FilterState()
        _listingsPageLimit.value = DEFAULT_PAGE_SIZE
    }

    private fun readCompressedImageBytes(context: Context, uri: Uri): ByteArray? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val maxDim = 1600
            var sampleSize = 1
            val width = boundsOptions.outWidth
            val height = boundsOptions.outHeight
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
            }
            if (bitmap != null) {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                bitmap.recycle()
                out.toByteArray()
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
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
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        if (activeEmail.isNullOrBlank()) {
            showToast("Please sign in to publish a listing", Toast.LENGTH_LONG)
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
                val sanitizedListing = listing.copy(
                    title = listing.title.trim().take(150),
                    description = listing.description.trim().take(2000),
                    locality = listing.locality.trim().take(120),
                    rentPerMonth = listing.rentPerMonth.coerceAtLeast(0),
                    deposit = listing.deposit.coerceAtLeast(0),
                    roomsAvailable = listing.roomsAvailable.coerceAtLeast(1),
                    ownerName = listing.ownerName.trim().take(120),
                    ownerPhone = listing.ownerPhone.trim().take(30),
                    ownerEmail = activeEmail,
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
                                uploadedUrls.add(url)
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

    @OptIn(ExperimentalCoroutinesApi::class)
    val visitRequests: StateFlow<List<VisitRequest>> = combine(
        _currentUserEmail,
        currentUserProfile
    ) { email, profile ->
        email to profile?.role
    }.flatMapLatest { (email, role) ->
        if (email.isNullOrBlank()) {
            flowOf(emptyList())
        } else {
            when (role) {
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
        }
    }.map { list ->
        list.sortedWith(
            compareByDescending<VisitRequest> { it.createdAt }
                .thenBy { if (it.status == "Pending") 0 else 1 }
        )
    }.catch { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.LIST, "visit_requests")
        emit(emptyList())
    }.stateIn(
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

    private fun generateBookingCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..5).map { chars.random() }.joinToString("")
        return "RM-$suffix"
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
        if (email.isNullOrBlank()) {
            showToast("Please sign in to submit a request")
            onResult(false, null)
            return
        }
        if (propertyId.isBlank()) {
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
        val resolvedOwnerEmail = ownerEmail.ifBlank { listing?.ownerEmail ?: "" }.trim().lowercase().take(254)
        val uid = session?.uid ?: ""
        val now = System.currentTimeMillis()
        val bookingCode = generateBookingCode()

        val request = VisitRequest(
            propertyId = propertyId.trim().take(128),
            propertyTitle = safeTitle,
            locality = (listing?.locality ?: "").trim().take(120),
            propertyImageUrl = (listing?.imageUrl ?: "").trim().take(1000),
            bookingType = normalizedType,
            date = safeDate,
            timeSlot = safeTimeSlot,
            roomsRequested = safeRooms,
            stayDurationMonths = stayDurationMonths.coerceIn(1, 36),
            monthlyRent = (listing?.rentPerMonth ?: 0).coerceAtLeast(0),
            securityDeposit = (listing?.deposit ?: 0).coerceAtLeast(0),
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
            ownerEmail = resolvedOwnerEmail
        )

        viewModelScope.launch {
            try {
                repository.insertVisitRequest(request)
                onResult(true, request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Backward compatibility: if live Firestore rules haven't added 'Callback Request' yet,
                // store cleanly as 'Schedule Visit' with [Callback Request] marker so the host still gets the phone & callback UI.
                if (e is FirebaseFirestoreException &&
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
                    normalizedType == "Callback Request"
                ) {
                    try {
                        val compatNote = buildString {
                            append("[Callback Request")
                            if (safeTimeSlot.isNotBlank()) append(" • ").append(safeTimeSlot)
                            append("]")
                            val trimmedNote = notes.trim()
                            if (trimmedNote.isNotBlank()) append(" ").append(trimmedNote)
                        }.take(500)
                        val compatRequest = request.copy(
                            bookingType = "Schedule Visit",
                            notes = compatNote
                        )
                        repository.insertVisitRequest(compatRequest)
                        onResult(true, compatRequest)
                        return@launch
                    } catch (compatErr: Exception) {
                        handleFirestoreError(compatErr, OperationType.CREATE, "visit_requests")
                    }
                }
                handleFirestoreError(e, OperationType.CREATE, "visit_requests")
                val msg = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "Permission denied by Firestore rules. Please update visit_requests rules in Firebase Console."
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
                val safeListing = if (isCurrentUserAdmin()) {
                    listing
                } else {
                    listing.copy(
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
                    cleanEmail == "subham@roomee.com" -> "Admin"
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
        val activeEmail = _currentUserEmail.value?.trim()?.lowercase()
        if (activeEmail.isNullOrBlank()) {
            showToast("Please sign in to update booking status")
            return
        }
        val existingRequest = visitRequests.value.find { it.id == id }
        val listing = existingRequest?.let { req -> allListingsRaw.value.find { it.id == req.propertyId } }
        val isRequester = existingRequest?.requesterEmail?.equals(activeEmail, ignoreCase = true) == true
        val isOwner = existingRequest?.ownerEmail?.equals(activeEmail, ignoreCase = true) == true ||
            listing?.ownerEmail?.equals(activeEmail, ignoreCase = true) == true

        val isAuthorized = when {
            isCurrentUserAdmin() -> true
            status == "Cancelled" -> isRequester
            status in listOf("Accepted", "Rejected", "Pending") -> isOwner
            else -> false
        }
        if (!isAuthorized) {
            showToast("Unauthorized booking action")
            return
        }

        viewModelScope.launch {
            try {
                repository.updateVisitRequestStatus(id, status, hostResponseNote)

                if (
                    status == "Accepted" &&
                    existingRequest != null &&
                    existingRequest.status != "Accepted" &&
                    existingRequest.bookingType == "Book Room" &&
                    existingRequest.propertyId.isNotBlank()
                ) {
                    try {
                        val targetListing = listing ?: repository.getListingById(existingRequest.propertyId)
                        if (targetListing != null && targetListing.roomsAvailable > 0) {
                            val updatedCount = (targetListing.roomsAvailable - existingRequest.roomsRequested).coerceAtLeast(0)
                            repository.updateListingRoomsAvailable(targetListing.id, updatedCount)
                        }
                    } catch (e: Exception) {
                        Log.w("RoomeeViewModel", "Room availability sync skipped: ${e.message}")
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
