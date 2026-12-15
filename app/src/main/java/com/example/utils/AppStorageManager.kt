package com.example.utils

import android.content.Context
import androidx.work.WorkManager
import java.io.File

object AppStorageManager {
    const val IMAGE_CACHE_DIR_NAME = "roomee_image_cache"
    const val MAX_IMAGE_CACHE_BYTES = 15L * 1024L * 1024L // 15 MB strict cap
    private const val STALE_TEMP_MAX_AGE_MS = 24L * 60L * 60L * 1000L

    private val LEGACY_CACHE_DIRS = listOf(
        "image_cache",
        "okhttp",
        "http-cache",
        "webview_cache"
    )

    fun trimCachesIfNeeded(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cacheRoot = context.cacheDir ?: return

        // 1. Remove legacy or unused cache directories from earlier app builds
        LEGACY_CACHE_DIRS.forEach { legacyDirName ->
            runCatching {
                val legacyDir = File(cacheRoot, legacyDirName)
                if (legacyDir.exists()) {
                    legacyDir.deleteRecursively()
                }
            }
        }

        // 2. Clean stale temporary files created in cacheDir
        deleteStaleTempFiles(cacheRoot, nowMs)

        // 3. Enforce strict 15 MB budget on the active Coil image disk cache
        val imageCacheDir = File(cacheRoot, IMAGE_CACHE_DIR_NAME)
        if (imageCacheDir.exists() && imageCacheDir.isDirectory) {
            pruneDirectoryToLimit(
                directory = imageCacheDir,
                maxBytes = MAX_IMAGE_CACHE_BYTES,
                protectedNames = setOf("journal", "journal.tmp")
            )
        }

        // 4. Prune completed WorkManager history so androidx.work.workdb stays compact
        runCatching {
            WorkManager.getInstance(context.applicationContext).pruneWork()
        }
    }

    fun deleteStaleTempFiles(
        cacheRoot: File,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val children = cacheRoot.listFiles() ?: return
        children.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name.lowercase()
            val isTemp = name.endsWith(".tmp") || name.startsWith("temp_") || name.startsWith("upload_")
            if (isTemp && (nowMs - file.lastModified()) >= STALE_TEMP_MAX_AGE_MS) {
                runCatching { file.delete() }
            }
        }
    }

    fun pruneDirectoryToLimit(
        directory: File,
        maxBytes: Long,
        protectedNames: Set<String> = emptySet()
    ) {
        if (!directory.exists() || !directory.isDirectory) return
        val allFiles = directory.walkTopDown()
            .filter { it.isFile }
            .toList()

        var totalBytes = allFiles.sumOf { it.length() }
        if (totalBytes <= maxBytes) return

        val targetBytes = (maxBytes * 8L) / 10L
        val evictable = allFiles
            .filterNot { it.name in protectedNames }
            .sortedBy { it.lastModified() }

        for (file in evictable) {
            if (totalBytes <= targetBytes) break
            val size = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                totalBytes -= size
            }
        }
    }

    fun directorySizeBytes(directory: File): Long {
        if (!directory.exists()) return 0L
        return directory.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }
}
