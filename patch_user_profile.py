import re

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'r') as f:
    content = f.read()

user_profile_logic_old = """    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentUserProfile: StateFlow<UserProfile?> = _currentUserEmail.flatMapLatest { email ->
        if (email != null) {
            userDao.getUserProfile(email)
        } else {
            flowOf(null)
        }
    }.stateIn("""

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
    }.stateIn("""

content = content.replace(user_profile_logic_old, user_profile_logic_new)

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'w') as f:
    f.write(content)
