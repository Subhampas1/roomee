package com.example.data

import com.example.utils.JharkhandDistricts

data class FilterState(
    val gender: String = "All",
    val district: String = JharkhandDistricts.DEFAULT_DISTRICT,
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
        "3bhk", "3 bhk" -> "3BHK"
        else -> raw.trim().ifBlank { "Single Bed" }
    }
}

fun isBhkRoomType(rawRoomType: String): Boolean {
    val clean = rawRoomType.trim().lowercase()
    val normalized = normalizeRoomTypeDisplay(rawRoomType).lowercase()
    return clean.contains("bhk") || clean == "private flat" || normalized.contains("bhk")
}

fun effectiveDeposit(roomType: String, deposit: Int): Int {
    return if (isBhkRoomType(roomType)) deposit.coerceAtLeast(0) else 0
}

fun normalizeGenderDisplay(raw: String): String {
    val cleaned = raw.trim()
    return if (cleaned.equals("Co-ed", ignoreCase = true) || cleaned.equals("Coed", ignoreCase = true)) {
        ""
    } else {
        cleaned
    }
}
