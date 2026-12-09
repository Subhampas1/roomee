package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class VisitRequest(
    @DocumentId
    var id: String = "",
    val propertyId: String = "",
    val propertyTitle: String = "",
    val locality: String = "",
    val propertyImageUrl: String = "",
    val bookingType: String = "Schedule Visit", // "Schedule Visit", "Book Room", or "Callback Request"
    val date: String = "",
    val timeSlot: String = "",
    val roomsRequested: Int = 1,
    val stayDurationMonths: Int = 6,
    val monthlyRent: Int = 0,
    val securityDeposit: Int = 0,
    val notes: String = "",
    val hostResponseNote: String = "",
    val bookingCode: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val status: String = "Pending",
    val requesterEmail: String = "",
    val requesterName: String = "",
    val requesterPhone: String = "",
    val requesterUid: String = "",
    val ownerEmail: String = ""
)
