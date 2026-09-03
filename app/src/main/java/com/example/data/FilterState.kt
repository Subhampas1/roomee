package com.example.data

data class FilterState(
    val gender: String = "All",
    val locality: String = "All",
    val minPrice: Float = 1000f,
    val maxPrice: Float = 7000f,
    val sortOrder: String = "Default",
    val accommodationType: String = "All", // "All", "Hostel", "Room"
    val landmark: String = "None",
    val maxDistanceKm: Float = 5f
)
