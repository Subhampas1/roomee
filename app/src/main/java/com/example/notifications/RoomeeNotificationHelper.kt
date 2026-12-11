package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppNotification
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType

interface SystemNotifier {
    fun notify(notification: AppNotification)
}

object RoomeeNotificationHelper {
    const val CHANNEL_BOOKINGS = "roomee_bookings"
    const val CHANNEL_MESSAGES = "roomee_messages"
    const val CHANNEL_UPDATES = "roomee_updates"

    const val EXTRA_NAV_TARGET = "roomee_nav_target"
    const val EXTRA_PROPERTY_ID = "roomee_property_id"
    const val EXTRA_OPEN_CHAT = "roomee_open_chat"
    const val EXTRA_FINDER_EMAIL = "roomee_finder_email"
    const val EXTRA_NOTIFICATION_ID = "roomee_notification_id"

    const val NAV_BOOKINGS = "bookings"
    const val NAV_PROPERTY = "property"
    const val NAV_NOTIFICATIONS = "notifications"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val bookingsChannel = NotificationChannel(
            CHANNEL_BOOKINGS,
            context.getString(R.string.notif_channel_bookings_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_bookings_desc)
        }

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            context.getString(R.string.notif_channel_messages_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_messages_desc)
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            context.getString(R.string.notif_channel_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_updates_desc)
        }

        manager.createNotificationChannels(listOf(bookingsChannel, messagesChannel, updatesChannel))
    }

    fun channelIdFor(category: NotificationCategory): String = when (category) {
        NotificationCategory.BOOKING_CONFIRMATION -> CHANNEL_BOOKINGS
        NotificationCategory.MESSAGE -> CHANNEL_MESSAGES
        NotificationCategory.NEW_LISTING,
        NotificationCategory.REGULAR_UPDATE -> CHANNEL_UPDATES
    }

    private fun isSafeTargetId(id: String): Boolean {
        val clean = id.trim()
        return clean.isNotBlank() &&
            clean.length <= 128 &&
            !clean.contains("/") &&
            !clean.contains("..") &&
            !clean.contains("?") &&
            !clean.contains("#")
    }

    fun buildLaunchIntent(context: Context, notification: AppNotification): Intent {
        val safeTargetId = notification.targetId.trim().takeIf { isSafeTargetId(it) }.orEmpty()
        val safeFinderEmail = notification.finderEmail.trim().lowercase().take(254)
            .takeIf { it.isNotBlank() && !it.contains("/") && !it.contains("..") && !it.contains(" ") }
            .orEmpty()
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIFICATION_ID, notification.id.take(128))
            when (notification.targetType) {
                NotificationTargetType.BOOKINGS -> {
                    putExtra(EXTRA_NAV_TARGET, NAV_BOOKINGS)
                }
                NotificationTargetType.PROPERTY -> {
                    if (safeTargetId.isNotBlank()) {
                        putExtra(EXTRA_NAV_TARGET, NAV_PROPERTY)
                        putExtra(EXTRA_PROPERTY_ID, safeTargetId)
                    } else {
                        putExtra(EXTRA_NAV_TARGET, NAV_NOTIFICATIONS)
                    }
                }
                NotificationTargetType.CHAT -> {
                    if (safeTargetId.isNotBlank()) {
                        putExtra(EXTRA_NAV_TARGET, NAV_PROPERTY)
                        putExtra(EXTRA_PROPERTY_ID, safeTargetId)
                        putExtra(EXTRA_OPEN_CHAT, true)
                        if (safeFinderEmail.isNotBlank()) {
                            putExtra(EXTRA_FINDER_EMAIL, safeFinderEmail)
                        }
                    } else {
                        putExtra(EXTRA_NAV_TARGET, NAV_NOTIFICATIONS)
                    }
                }
                NotificationTargetType.NONE -> {
                    putExtra(EXTRA_NAV_TARGET, NAV_NOTIFICATIONS)
                }
            }
        }
    }
}

class AndroidSystemNotifier(private val context: Context) : SystemNotifier {
    override fun notify(notification: AppNotification) {
        if (!RoomeeNotificationHelper.hasNotificationPermission(context)) return
        RoomeeNotificationHelper.createNotificationChannels(context)

        val intent = RoomeeNotificationHelper.buildLaunchIntent(context, notification)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notification.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = RoomeeNotificationHelper.channelIdFor(notification.category)
        val priority = when (notification.category) {
            NotificationCategory.BOOKING_CONFIRMATION,
            NotificationCategory.MESSAGE -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        val safeTitle = notification.title.trim().take(150)
        val safeMessage = notification.message.trim().take(600)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(safeTitle)
            .setContentText(safeMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(safeMessage))
            .setPriority(priority)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notification.id.hashCode(), builder.build())
        } catch (_: SecurityException) {
            // Permission may be revoked at runtime between check and notify
        }
    }
}
