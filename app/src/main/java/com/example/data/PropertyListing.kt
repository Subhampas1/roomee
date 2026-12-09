package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@Keep
@IgnoreExtraProperties
data class PropertyListing(
    @DocumentId
    var id: String = "",
    val title: String = "",
    val description: String = "",
    val locality: String = "", // Matwari, Korrah Chowk, etc.
    val rentPerMonth: Int = 0,
    val deposit: Int = 0,
    val roomType: String = "", // "Single Bed", "Double Bed", "1BHK", "2BHK"
    val roomsAvailable: Int = 1,
    val genderAllowed: String = "", // "Boys", "Girls"
    val amenities: String = "", // Comma separated for now
    val ownerName: String = "",
    val ownerPhone: String = "",
    val ownerEmail: String = "",
    val lat: Double = 23.9935,
    val lng: Double = 85.3585,
    @get:PropertyName("isVerified")
    @set:PropertyName("isVerified")
    var isVerified: Boolean = false,
    val imageUrl: String = "",
    val imageUrls: String = "" // comma separated
)
