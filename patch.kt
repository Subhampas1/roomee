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
