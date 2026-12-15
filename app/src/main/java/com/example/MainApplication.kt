package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.notifications.FcmPushManager
import com.example.notifications.RoomeeNotificationHelper
import com.example.notifications.RoomeeUpdatesWorker
import com.example.utils.AppStorageManager
import com.example.utils.DataStoreUserPreferences
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainApplication : Application(), ImageLoaderFactory {
    private val appStartupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        RoomeeNotificationHelper.createNotificationChannels(this)
        appStartupScope.launch {
            runCatching {
                AppStorageManager.trimCachesIfNeeded(this@MainApplication)
            }
            runCatching {
                val prefs = DataStoreUserPreferences(this@MainApplication)
                FcmPushManager.syncTopicSubscriptions(
                    bookingAlerts = prefs.bookingAlertsEnabled.value,
                    newListingAlerts = prefs.newListingAlertsEnabled.value,
                    messageAlerts = prefs.messageAlertsEnabled.value,
                    periodicUpdates = prefs.periodicUpdatesEnabled.value
                )
                if (prefs.periodicUpdatesEnabled.value) {
                    RoomeeUpdatesWorker.schedulePeriodicUpdates(this@MainApplication)
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve(AppStorageManager.IMAGE_CACHE_DIR_NAME))
                    .maxSizeBytes(AppStorageManager.MAX_IMAGE_CACHE_BYTES)
                    .build()
            }
            .crossfade(250)
            .respectCacheHeaders(true)
            .build()
    }
}
