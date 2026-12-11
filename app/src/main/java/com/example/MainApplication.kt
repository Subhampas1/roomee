package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.notifications.FcmPushManager
import com.example.notifications.RoomeeNotificationHelper
import com.example.notifications.RoomeeUpdatesWorker
import com.example.utils.DataStoreUserPreferences
import com.google.firebase.FirebaseApp

class MainApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        RoomeeNotificationHelper.createNotificationChannels(this)
        runCatching {
            val prefs = DataStoreUserPreferences(this)
            FcmPushManager.syncTopicSubscriptions(
                bookingAlerts = prefs.bookingAlertsEnabled.value,
                newListingAlerts = prefs.newListingAlertsEnabled.value,
                messageAlerts = prefs.messageAlertsEnabled.value,
                periodicUpdates = prefs.periodicUpdatesEnabled.value
            )
            if (prefs.periodicUpdatesEnabled.value) {
                RoomeeUpdatesWorker.schedulePeriodicUpdates(this)
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("roomee_image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .crossfade(250)
            .respectCacheHeaders(false)
            .build()
    }
}
