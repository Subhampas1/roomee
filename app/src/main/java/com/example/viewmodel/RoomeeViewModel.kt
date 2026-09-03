package com.example.viewmodel
import kotlinx.coroutines.channels.awaitClose

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import android.widget.Toast
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ListingRepository
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.FilterState
import com.example.utils.LocationUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class RoomeeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ListingRepository()
    private val db = com.google.firebase.firestore.FirebaseFirestore.getInstance(com.google.firebase.FirebaseApp.getInstance(), "roomee")

    private val _currentUserEmail = MutableStateFlow<String?>(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email)
    val currentUserEmail: StateFlow<String?> = _currentUserEmail

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentUserProfile: StateFlow<UserProfile?> = _currentUserEmail.flatMapLatest { email ->
        if (email != null) {
            kotlinx.coroutines.flow.callbackFlow<UserProfile?> {
                val sub = db.collection("users").document(email).addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && snapshot.exists()) {
                        trySend(snapshot.toObject(UserProfile::class.java))
                    } else {
                        trySend(null)
                    }
                }
                awaitClose { sub.remove() }
            }
        } else {
            flowOf(null)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private val _userRole = MutableStateFlow<String?>(null)
    val userRole: StateFlow<String?> = _userRole

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    fun refreshListings() {
        viewModelScope.launch {
            _isRefreshing.value = true
            kotlinx.coroutines.delay(1200) // Simulate network delay
            _isRefreshing.value = false
        }
    }

    fun loginWithGoogleToken(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnSuccessListener { result ->
                _currentUserEmail.value = result.user?.email
            }
            .addOnFailureListener { e ->
                Toast.makeText(getApplication(), "Login failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    fun loginWithEmail(email: String, pass: String, context: android.content.Context, onComplete: () -> Unit) {
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, pass)
            .addOnSuccessListener { result ->
                if (result.user?.isEmailVerified == false && email.trim() != "subham@roomee.com") {
                    Toast.makeText(context, "Please verify your email before signing in.", Toast.LENGTH_LONG).show()
                    FirebaseAuth.getInstance().signOut()
                    onComplete()
                    return@addOnSuccessListener
                }
                
                if (email.trim() == "subham@roomee.com") {
                    val profile = UserProfile(
                        email = "subham@roomee.com",
                        name = "Subham",
                        phone = "",
                        role = "Admin",
                        bio = "System Administrator"
                    )
                    db.collection("users").document(email).set(profile)
                }
                _currentUserEmail.value = result.user?.email
                onComplete()
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Login failed: ${e.message}", Toast.LENGTH_SHORT).show()
                onComplete()
            }
    }

    fun registerWithEmail(email: String, pass: String, context: android.content.Context, onComplete: () -> Unit) {
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, pass)
            .addOnSuccessListener { result ->
                result.user?.sendEmailVerification()?.addOnCompleteListener {
                    Toast.makeText(context, "Registration successful! Please check your email to verify your account.", Toast.LENGTH_LONG).show()
                    
                    if (email.trim() == "subham@roomee.com") {
                        val profile = UserProfile(
                            email = "subham@roomee.com",
                            name = "Subham",
                            phone = "",
                            role = "Admin",
                            bio = "System Administrator"
                        )
                        db.collection("users").document(email).set(profile)
                        _currentUserEmail.value = result.user?.email
                    } else {
                        FirebaseAuth.getInstance().signOut()
                        _currentUserEmail.value = null
                    }
                    onComplete()
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Registration failed: ${e.message}", Toast.LENGTH_SHORT).show()
                onComplete()
            }
    }

    fun saveProfile(profile: UserProfile, context: android.content.Context? = null) {
        viewModelScope.launch {
            try {
                val finalProfile = if (profile.email.trim() == "subham@roomee.com") {
                    profile.copy(role = "Admin")
                } else {
                    profile
                }
                db.collection("users").document(finalProfile.email).set(finalProfile).await()
                _userRole.value = finalProfile.role
            } catch (e: Exception) {
                android.util.Log.e("RoomeeViewModel", "Failed to save profile", e)
                context?.let {
                    Toast.makeText(it, "Failed to save data: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    fun logout() {
        FirebaseAuth.getInstance().signOut()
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
            val matchesLocality = filters.locality == "All" || listing.locality == filters.locality
            val matchesPrice = listing.rentPerMonth in filters.minPrice.toInt()..filters.maxPrice.toInt()
            
            val matchesAccommodation = when (filters.accommodationType) {
                "Hostels & PGs" -> listing.roomType.contains("PG", ignoreCase = true) || listing.title.contains("Hostel", ignoreCase = true) || listing.title.contains("PG", ignoreCase = true)
                "Private Rooms" -> listing.roomType.contains("Room", ignoreCase = true) || listing.roomType.contains("Flat", ignoreCase = true)
                else -> true
            }

            val matchesLandmark = if (filters.landmark != "None") {
                val landmarkCoords = when (filters.landmark) {
                    "St. Columba's College" -> Pair(23.9985, 85.3582)
                    "VBU" -> Pair(24.0110, 85.3620)
                    "Annada College" -> Pair(23.9900, 85.3595)
                    else -> Pair(23.9935, 85.3585) // Center of Hazaribagh
                }
                val dist = LocationUtils.calculateDistance(landmarkCoords.first, landmarkCoords.second, listing.lat, listing.lng)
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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        // Keep userRole in sync with profile
        viewModelScope.launch {
            currentUserProfile.collect { profile ->
                if (profile != null) {
                    _userRole.value = profile.role
                }
            }
        }

        // Show skeleton effect for a moment
        viewModelScope.launch {
            kotlinx.coroutines.delay(1200)
            _isLoading.value = false
        }
    }

    fun updateFilter(update: (FilterState) -> FilterState) {
        _filterState.update(update)
    }

    fun clearFilters() {
        _filterState.value = FilterState()
    }

    fun addListing(listing: PropertyListing, uris: List<android.net.Uri>, context: android.content.Context, onComplete: () -> Unit) {
        viewModelScope.launch {
            if (uris.isEmpty()) {
                repository.insertListing(listing)
                onComplete()
                return@launch
            }
            val uploadedUrls = mutableListOf<String>()
            var uploadFailed = false
            
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val client = okhttp3.OkHttpClient.Builder()
                    .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                
                for (uri in uris) {
                    try {
                        val inputStream = context.contentResolver.openInputStream(uri)
                        val bytes = inputStream?.readBytes()
                        inputStream?.close()
                        
                        if (bytes != null) {
                            val requestBody = okhttp3.MultipartBody.Builder()
                                .setType(okhttp3.MultipartBody.FORM)
                                .addFormDataPart("reqtype", "fileupload")
                                .addFormDataPart(
                                    "fileToUpload", 
                                    "image_${java.util.UUID.randomUUID()}.jpg", 
                                    okhttp3.RequestBody.create(null, bytes)
                                )
                                .build()
                                
                            val request = okhttp3.Request.Builder()
                                .url("https://catbox.moe/user/api.php")
                                .post(requestBody)
                                .build()
                                
                            val response = client.newCall(request).execute()
                            if (response.isSuccessful) {
                                val url = response.body?.string()
                                if (url != null && url.startsWith("http")) {
                                    uploadedUrls.add(url.trim())
                                } else {
                                    uploadFailed = true
                                }
                            } else {
                                uploadFailed = true
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("Upload", "Failed to upload image", e)
                        uploadFailed = true
                    }
                }
            }
            
            if (uploadFailed) {
                android.widget.Toast.makeText(context, "Some images failed to upload, continuing with successful ones.", android.widget.Toast.LENGTH_LONG).show()
            }
            val updatedListing = listing.copy(
                imageUrl = uploadedUrls.firstOrNull() ?: "",
                imageUrls = uploadedUrls.joinToString(",")
            )
            repository.insertListing(updatedListing)
            onComplete()
        }
    }

    val visitRequests: StateFlow<List<com.example.data.VisitRequest>> = combine(
        repository.allVisitRequests,
        _currentUserEmail,
        currentUserProfile,
        repository.allListings
    ) { requests, email, profile, listings ->
        if (email == null) return@combine emptyList()
        val role = profile?.role ?: "Room Finder"
        if (role == "Admin") {
            requests
        } else if (role == "Room Lister") {
            val ownedPropertyIds = listings.filter { it.ownerEmail == email }.map { it.id }
            requests.filter { it.requesterEmail == email || it.propertyId in ownedPropertyIds }
        } else {
            requests.filter { it.requesterEmail == email }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun submitVisitRequest(propertyId: String, propertyTitle: String, date: String, timeSlot: String) {
        val email = _currentUserEmail.value ?: return
        val name = currentUserProfile.value?.name ?: "Unknown"
        viewModelScope.launch {
            repository.insertVisitRequest(
                com.example.data.VisitRequest(
                    propertyId = propertyId,
                    propertyTitle = propertyTitle,
                    date = date,
                    timeSlot = timeSlot,
                    status = "Pending",
                    requesterEmail = email,
                    requesterName = name
                )
            )
        }
    }

    fun getChatMessages(propertyId: String, finderEmail: String): Flow<List<com.example.data.ChatMessage>> {
        return repository.getMessagesForChat(propertyId, finderEmail)
    }

    fun sendMessage(propertyId: String, finderEmail: String, text: String) {
        val sender = _currentUserEmail.value ?: return
        viewModelScope.launch {
            repository.insertMessage(
                com.example.data.ChatMessage(
                    propertyId = propertyId,
                    finderEmail = finderEmail,
                    senderEmail = sender,
                    text = text,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    val allListingsRaw: StateFlow<List<PropertyListing>> = repository.allListings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allUsers: StateFlow<List<UserProfile>> = repository.allUsers.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun deleteListing(id: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.deleteListing(id)
                Toast.makeText(getApplication(), "Property removed successfully", Toast.LENGTH_SHORT).show()
                onComplete()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed to delete: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun togglePropertyVerification(id: String, isVerified: Boolean) {
        viewModelScope.launch {
            try {
                repository.togglePropertyVerification(id, isVerified)
                val msg = if (isVerified) "Property verified!" else "Property marked unverified"
                Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed to update status: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateListing(listing: PropertyListing, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.insertListing(listing)
                Toast.makeText(getApplication(), "Property updated successfully", Toast.LENGTH_SHORT).show()
                onComplete()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed to update property: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateUserRole(email: String, newRole: String) {
        viewModelScope.launch {
            try {
                repository.updateUserRole(email, newRole)
                if (email == _currentUserEmail.value) {
                    _userRole.value = newRole
                }
                Toast.makeText(getApplication(), "User role changed to $newRole", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed to update role: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateRole(newRole: String) {
        val currentEmail = _currentUserEmail.value
        _userRole.value = newRole
        if (!currentEmail.isNullOrEmpty()) {
            updateUserRole(currentEmail, newRole)
        }
    }

    fun updateUserProfile(profile: UserProfile, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val finalProfile = if (profile.email.trim() == "subham@roomee.com") {
                    profile.copy(role = "Admin")
                } else {
                    profile
                }
                repository.updateUserProfile(finalProfile)
                if (finalProfile.email == _currentUserEmail.value) {
                    _userRole.value = finalProfile.role
                }
                Toast.makeText(getApplication(), "Profile updated", Toast.LENGTH_SHORT).show()
                onComplete()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun deleteUser(email: String) {
        viewModelScope.launch {
            try {
                repository.deleteUser(email)
                Toast.makeText(getApplication(), "User account deleted", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed to delete user: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun deleteVisitRequest(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteVisitRequest(id)
                Toast.makeText(getApplication(), "Booking request removed", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Failed to delete request: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun seedDefaultListings() {
        viewModelScope.launch {
            try {
                com.example.data.mockListings.forEach { listing ->
                    repository.insertListing(listing)
                }
                Toast.makeText(getApplication(), "Default properties seeded to Firestore!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(getApplication(), "Seeding failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateVisitStatus(id: String, status: String) {
        viewModelScope.launch {
            repository.updateVisitRequestStatus(id, status)
        }
    }
}
