package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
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
            enableLights(true)
            lightColor = 0xFF059669.toInt()
        }

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            context.getString(R.string.notif_channel_messages_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_messages_desc)
            enableLights(true)
            lightColor = 0xFF4F46E5.toInt()
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            context.getString(R.string.notif_channel_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_updates_desc)
            enableLights(true)
            lightColor = 0xFF4F46E5.toInt()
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

    fun dedupeKey(notification: AppNotification): String {
        val cleanTitle = notification.title.trim().lowercase()
        val cleanMessage = notification.message.trim().lowercase()
        return when {
            notification.id.startsWith("digest_") -> "digest|$cleanTitle|$cleanMessage"
            notification.id.startsWith("test_push_") -> notification.id
            notification.id.isNotBlank() -> notification.id
            else -> "${notification.category.name}|$cleanTitle|$cleanMessage|${notification.targetId}"
        }
    }
}

class AndroidSystemNotifier(private val context: Context) : SystemNotifier {
    override fun notify(notification: AppNotification) {
        if (!RoomeeNotificationHelper.hasNotificationPermission(context)) return
        RoomeeNotificationHelper.createNotificationChannels(context)

        val intent = RoomeeNotificationHelper.buildLaunchIntent(context, notification)
        val stableNotifId = RoomeeNotificationHelper.dedupeKey(notification).hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            stableNotifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = RoomeeNotificationHelper.channelIdFor(notification.category)
        val priority = when (notification.category) {
            NotificationCategory.BOOKING_CONFIRMATION,
            NotificationCategory.MESSAGE -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        val accentColor = when (notification.category) {
            NotificationCategory.BOOKING_CONFIRMATION -> 0xFF059669.toInt()
            NotificationCategory.NEW_LISTING -> 0xFF0284C7.toInt()
            NotificationCategory.MESSAGE,
            NotificationCategory.REGULAR_UPDATE -> 0xFF4F46E5.toInt()
        }

        val badgeLabel = when (notification.category) {
            NotificationCategory.BOOKING_CONFIRMATION -> context.getString(R.string.notif_badge_booking)
            NotificationCategory.MESSAGE -> context.getString(R.string.notif_badge_message)
            NotificationCategory.NEW_LISTING -> context.getString(R.string.notif_badge_new_stay)
            NotificationCategory.REGULAR_UPDATE -> context.getString(R.string.notif_badge_update)
        }

        val notifCategory = when (notification.category) {
            NotificationCategory.MESSAGE -> NotificationCompat.CATEGORY_MESSAGE
            NotificationCategory.BOOKING_CONFIRMATION -> NotificationCompat.CATEGORY_STATUS
            NotificationCategory.NEW_LISTING,
            NotificationCategory.REGULAR_UPDATE -> NotificationCompat.CATEGORY_RECOMMENDATION
        }

        val safeTitle = notification.title
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
        val safeMessage = notification.message
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(180)
        val timestamp = notification.timestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
        val largeIconBitmap = buildRoundedBrandIcon(context)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(accentColor)
            .setSubText(badgeLabel)
            .setContentTitle(safeTitle)
            .setContentText(safeMessage)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(safeTitle)
                    .bigText(safeMessage)
            )
            .setCategory(notifCategory)
            .setPriority(priority)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(timestamp)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        when (notification.targetType) {
            NotificationTargetType.BOOKINGS ->
                builder.addAction(0, context.getString(R.string.view_bookings), pendingIntent)
            NotificationTargetType.CHAT ->
                builder.addAction(0, context.getString(R.string.notif_action_open_chat), pendingIntent)
            NotificationTargetType.PROPERTY ->
                builder.addAction(0, context.getString(R.string.notif_action_view_stay), pendingIntent)
            NotificationTargetType.NONE -> Unit
        }

        if (largeIconBitmap != null) {
            builder.setLargeIcon(largeIconBitmap)
        }

        try {
            NotificationManagerCompat.from(context).notify(stableNotifId, builder.build())
        } catch (_: SecurityException) {
            // Permission may be revoked at runtime between check and notify
        }
    }

    private fun buildRoundedBrandIcon(context: Context): Bitmap? {
        return runCatching {
            val raw = BitmapFactory.decodeResource(context.resources, R.drawable.roomee_app_icon)
                ?: return null
            val sizePx = runCatching {
                context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
            }.getOrDefault(128).coerceIn(64, 192)
            val scaled = Bitmap.createScaledBitmap(raw, sizePx, sizePx, true)
            val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, sizePx, sizePx)
            val rectF = RectF(rect)
            val cornerRadius = sizePx * 0.24f
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, rect, rect, paint)
            if (scaled != raw) scaled.recycle()
            output
        }.getOrNull()
    }
}
