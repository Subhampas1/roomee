package com.example.data

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
        return try {
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("reqtype", "fileupload")
                .addFormDataPart(
                    "fileToUpload",
                    fileName.ifBlank { "image.jpg" },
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
                if (normalized.isBlank() || normalized.contains(" ") || normalized.length > 1000) {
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

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        }
    }
}
