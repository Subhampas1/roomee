package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId
    var id: String = "",
    val propertyId: String = "",
    val finderEmail: String = "",
    val senderEmail: String = "",
    val ownerEmail: String = "",
    val text: String = "",
    val timestamp: Long = 0
)
