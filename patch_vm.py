import re

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'r') as f:
    content = f.read()

# Remove Room imports
content = re.sub(r'import androidx\.room\.Room\n', '', content)
content = re.sub(r'import com\.example\.data\.AppDatabase\n', '', content)
content = re.sub(r'import com\.example\.data\.UserDao\n', '', content)
content = re.sub(r'import com\.example\.data\.mockListings\n', '', content)

# Initialize ListingRepository directly
content = re.sub(r'private val db = Room.*?\.build\(\)\s*private val repository = ListingRepository\(db\.listingDao\(\)\)\s*private val userDao = db\.userDao\(\)', 
                 'private val repository = ListingRepository()\n    private val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()', content, flags=re.DOTALL)

# Modify user profile logic
user_profile_logic_old = """    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentUserProfile: StateFlow<UserProfile?> = _currentUserEmail.flatMapLatest { email ->
        if (email != null) {
            userDao.getUserProfile(email)
        } else {
            flowOf(null)
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)"""
user_profile_logic_new = """    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentUserProfile: StateFlow<UserProfile?> = _currentUserEmail.flatMapLatest { email ->
        if (email != null) {
            kotlinx.coroutines.flow.callbackFlow {
                val sub = db.collection("users").document(email).addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && snapshot.exists()) {
                        trySend(snapshot.toObject(UserProfile::class.java))
                    } else {
                        trySend(null)
                    }
                }
                kotlinx.coroutines.channels.awaitClose { sub.remove() }
            }
        } else {
            flowOf(null)
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)"""
content = content.replace(user_profile_logic_old, user_profile_logic_new)

# Modify saveProfile
save_profile_old = """    fun saveProfile(profile: UserProfile) {
        viewModelScope.launch {
            userDao.insertProfile(profile)
            _userRole.value = profile.role
        }
    }"""
save_profile_new = """    fun saveProfile(profile: UserProfile) {
        viewModelScope.launch {
            db.collection("users").document(profile.email).set(profile).kotlinx.coroutines.tasks.await()
            _userRole.value = profile.role
        }
    }"""
content = content.replace(save_profile_old, save_profile_new)

# Modify init { insertSeedData }
init_block_old = """    init {
        // Seed mock data if needed
        viewModelScope.launch {
            try {
                if (repository.allListings.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList()).value.isEmpty()) {
                    repository.insertSeedData(mockListings)
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }"""
init_block_new = """    init {}"""
content = content.replace(init_block_old, init_block_new)

# Modify submitVisitRequest
submit_vr_old = """    fun submitVisitRequest(propertyId: Int, propertyTitle: String, date: String, timeSlot: String) {"""
submit_vr_new = """    fun submitVisitRequest(propertyId: String, propertyTitle: String, date: String, timeSlot: String) {"""
content = content.replace(submit_vr_old, submit_vr_new)

# Modify updateVisitStatus
update_vs_old = """    fun updateVisitStatus(id: Int, status: String) {"""
update_vs_new = """    fun updateVisitStatus(id: String, status: String) {"""
content = content.replace(update_vs_old, update_vs_new)

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'w') as f:
    f.write(content)
