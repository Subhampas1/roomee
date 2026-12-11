package com.example.notifications

import com.example.data.AppNotification
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType
import org.json.JSONArray
import org.json.JSONObject

object NotificationJsonCodec {
    private const val MAX_PERSISTED_ITEMS = 50

    fun encode(items: List<AppNotification>): String {
        val array = JSONArray()
        items
            .sortedByDescending { it.timestamp }
            .take(MAX_PERSISTED_ITEMS)
            .forEach { item ->
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("message", item.message)
                    put("category", item.category.name)
                    put("targetType", item.targetType.name)
                    put("targetId", item.targetId)
                    put("finderEmail", item.finderEmail)
                    put("timestamp", item.timestamp)
                    put("isRead", item.isRead)
                }
                array.put(obj)
            }
        return array.toString()
    }

    fun decode(raw: String): List<AppNotification> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val title = obj.optString("title", "").trim()
                    val message = obj.optString("message", "").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    val cat = runCatching {
                        NotificationCategory.valueOf(obj.optString("category", NotificationCategory.REGULAR_UPDATE.name))
                    }.getOrDefault(NotificationCategory.REGULAR_UPDATE)
                    val targetType = runCatching {
                        NotificationTargetType.valueOf(obj.optString("targetType", NotificationTargetType.NONE.name))
                    }.getOrDefault(NotificationTargetType.NONE)

                    add(
                        AppNotification(
                            id = id,
                            title = title,
                            message = message,
                            category = cat,
                            targetType = targetType,
                            targetId = obj.optString("targetId", ""),
                            finderEmail = obj.optString("finderEmail", ""),
                            timestamp = obj.optLong("timestamp", 0L),
                            isRead = obj.optBoolean("isRead", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
