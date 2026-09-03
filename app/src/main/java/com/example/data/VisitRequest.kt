package com.example.data

data class VisitRequest(
    var id: String = "",
    val propertyId: String = "",
    val propertyTitle: String = "",
    val date: String = "",
    val timeSlot: String = "",
    val status: String = "Pending",
    val requesterEmail: String = "",
    val requesterName: String = ""
)
