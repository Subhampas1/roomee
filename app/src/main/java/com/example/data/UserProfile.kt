package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val role: String = "",
    val bio: String = "",
    val gender: String = "",
    val universityOrWorkplace: String = "",
    val fcmToken: String = ""
)
