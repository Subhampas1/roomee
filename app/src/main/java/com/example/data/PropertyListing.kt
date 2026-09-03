package com.example.data

data class PropertyListing(
    var id: String = "",
    val title: String = "",
    val description: String = "",
    val locality: String = "", // Matwari, Korrah Chowk, etc.
    val rentPerMonth: Int = 0,
    val deposit: Int = 0,
    val roomType: String = "", // "Single Room", "Shared Room", "PG"
    val roomsAvailable: Int = 1,
    val genderAllowed: String = "", // "Boys", "Girls", "Co-ed"
    val amenities: String = "", // Comma separated for now
    val ownerName: String = "",
    val ownerPhone: String = "",
    val ownerEmail: String = "",
    val lat: Double = 23.9935,
    val lng: Double = 85.3585,
    val isVerified: Boolean = false,
    val imageUrl: String = "",
    val imageUrls: String = "" // comma separated
)
