package com.example.data

data class ChatMessage(
    var id: String = "",
    val propertyId: String = "",
    val finderEmail: String = "",
    val senderEmail: String = "",
    val text: String = "",
    val timestamp: Long = 0
)
