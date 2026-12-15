package com.example.data

import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

object FirestoreProvider {
    const val DATABASE_NAME = "roomee"
    const val MAX_FIRESTORE_CACHE_BYTES = 10L * 1024L * 1024L // 10 MB cap (prevents 100 MB default growth)

    @Volatile
    private var configuredInstance: FirebaseFirestore? = null

    fun getDatabase(): FirebaseFirestore {
        configuredInstance?.let { return it }
        synchronized(this) {
            configuredInstance?.let { return it }
            val instance = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), DATABASE_NAME)
            runCatching {
                val cacheSettings = PersistentCacheSettings.newBuilder()
                    .setSizeBytes(MAX_FIRESTORE_CACHE_BYTES)
                    .build()
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(cacheSettings)
                    .build()
                instance.firestoreSettings = settings
            }
            configuredInstance = instance
            return instance
        }
    }
}
