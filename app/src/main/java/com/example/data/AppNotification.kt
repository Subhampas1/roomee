package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class NotificationCategory(val label: String) {
    BOOKING_CONFIRMATION("Bookings"),
    NEW_LISTING("New Stays"),
    MESSAGE("Messages"),
    REGULAR_UPDATE("Updates")
}

enum class NotificationTargetType {
    NONE,
    PROPERTY,
    BOOKINGS,
    CHAT
}

data class AppNotification(
    val id: String,
    val title: String,
    val message: String,
    val category: NotificationCategory,
    val targetType: NotificationTargetType = NotificationTargetType.NONE,
    val targetId: String = "",
    val finderEmail: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class PlatformAnnouncement(
    @DocumentId
    var id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "Update",
    val targetPropertyId: String = "",
    val createdAt: Long = 0L,
    val createdBy: String = ""
)
