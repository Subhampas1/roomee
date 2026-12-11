package com.example.utils

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

private fun maskEmail(raw: String?): String? {
    val clean = raw?.trim()?.lowercase()?.takeIf { it.contains("@") } ?: return null
    val parts = clean.split("@", limit = 2)
    val local = parts.getOrElse(0) { "" }
    val domain = parts.getOrElse(1) { "" }
    val prefix = local.take(1).ifBlank { "*" }
    return "$prefix***@$domain"
}

private fun maskPath(path: String?): String? {
    if (path.isNullOrBlank()) return null
    return path.split("/").joinToString("/") { segment ->
        if (segment.contains("@")) maskEmail(segment) ?: "***" else segment
    }
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val isDebug = BuildConfig.DEBUG
    val authInfoJson = if (isDebug) {
        val providerInfoList = currentUser?.providerData?.map { provider ->
            JSONObject().apply {
                put("providerId", provider.providerId)
                put("email", provider.email)
            }
        } ?: emptyList()

        JSONObject().apply {
            put("userId", currentUser?.uid)
            put("email", currentUser?.email)
            put("emailVerified", currentUser?.isEmailVerified)
            put("tenantId", currentUser?.tenantId)
            put("providerInfo", JSONArray(providerInfoList))
        }
    } else {
        JSONObject().apply {
            put("signedIn", currentUser != null)
            put("email", maskEmail(currentUser?.email))
            put("emailVerified", currentUser?.isEmailVerified ?: false)
        }
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError::class.java.simpleName)
        put("operationType", operationType.value)
        put("path", if (isDebug) path else maskPath(path))
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    if (isDebug) {
        Log.e("FirestoreError", "Firestore Error: $jsonString")
    } else {
        Log.e("FirestoreError", "Firestore Error (${operationType.value}) on ${maskPath(path) ?: "unknown"}")
    }
    return jsonString
}
