package com.example.data

data class FilterState(
    val gender: String = "All",
    val locality: String = "All",
    val minPrice: Float = 0f,
    val maxPrice: Float = 25000f,
    val sortOrder: String = "Default",
    val accommodationType: String = "All", // "All", "Single Bed", "Double Bed", "1BHK", "2BHK"
    val landmark: String = "None",
    val maxDistanceKm: Float = 5f
)

fun normalizeRoomTypeDisplay(raw: String): String {
    return when (raw.trim().lowercase()) {
        "single room", "single", "single bed" -> "Single Bed"
        "shared room", "shared", "double bed", "pg" -> "Double Bed"
        "private flat", "1bhk", "1 bhk" -> "1BHK"
        "2bhk", "2 bhk" -> "2BHK"
        else -> raw.trim().ifBlank { "Single Bed" }
    }
}

fun normalizeGenderDisplay(raw: String): String {
    val cleaned = raw.trim()
    return if (cleaned.equals("Co-ed", ignoreCase = true) || cleaned.equals("Coed", ignoreCase = true)) {
        ""
    } else {
        cleaned
    }
}
