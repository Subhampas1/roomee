package com.example.data

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

interface ImageUploader {
    suspend fun uploadJpeg(bytes: ByteArray, fileName: String = "image_${UUID.randomUUID()}.jpg"): Result<String>
}

class CatboxImageUploader(
    private val endpointUrl: String = DEFAULT_UPLOAD_URL,
    private val client: OkHttpClient = sharedClient
) : ImageUploader {

    override suspend fun uploadJpeg(bytes: ByteArray, fileName: String): Result<String> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Image payload is empty"))
        }
        if (bytes.size > MAX_UPLOAD_BYTES) {
            return Result.failure(IllegalArgumentException("Image payload exceeds 10 MB limit"))
        }
        val safeFileName = fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(80)
            .ifBlank { "image.jpg" }

        return try {
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("reqtype", "fileupload")
                .addFormDataPart(
                    "fileToUpload",
                    safeFileName,
                    bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
                )
                .build()

            val request = Request.Builder()
                .url(endpointUrl)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException("Upload failed with HTTP ${response.code}"))
                }
                val rawBody = response.body?.string()?.trim().orEmpty()
                val normalized = when {
                    rawBody.startsWith("https://") -> rawBody
                    rawBody.startsWith("http://") -> rawBody.replaceFirst("http://", "https://")
                    else -> ""
                }
                val host = runCatching { URI(normalized).host?.lowercase() }.getOrNull()
                if (
                    normalized.isBlank() ||
                    normalized.contains(" ") ||
                    normalized.length > 1000 ||
                    host !in ALLOWED_IMAGE_HOSTS
                ) {
                    Result.failure(IllegalStateException("Unexpected upload response"))
                } else {
                    Result.success(normalized)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val DEFAULT_UPLOAD_URL = "https://catbox.moe/user/api.php"
        const val MAX_UPLOAD_BYTES = 10 * 1024 * 1024
        val ALLOWED_IMAGE_HOSTS = setOf("files.catbox.moe", "catbox.moe")

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        }
    }
}
