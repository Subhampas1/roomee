package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirestoreProvider
import com.example.ui.components.MapTileMath
import com.example.utils.AppStorageManager
import com.example.utils.LocationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppStorageAndMapConfigTest {

    @Test
    fun cacheLimits_areStrictlyBoundedBelowDefaults() {
        assertEquals(15L * 1024L * 1024L, AppStorageManager.MAX_IMAGE_CACHE_BYTES)
        assertEquals(10L * 1024L * 1024L, FirestoreProvider.MAX_FIRESTORE_CACHE_BYTES)
    }

    @Test
    fun trimCachesIfNeeded_removesLegacyDirsAndStaleTempFiles() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cacheDir = app.cacheDir
        val legacyCoilDir = File(cacheDir, "image_cache").apply {
            mkdirs()
            File(this, "old_tile.png").writeBytes(ByteArray(2048))
        }
        val staleTemp = File(cacheDir, "temp_upload.tmp").apply {
            writeBytes(ByteArray(1024))
            setLastModified(System.currentTimeMillis() - (48L * 60L * 60L * 1000L))
        }
        val freshTemp = File(cacheDir, "temp_active.tmp").apply {
            writeBytes(ByteArray(512))
            setLastModified(System.currentTimeMillis())
        }

        AppStorageManager.trimCachesIfNeeded(app)

        assertFalse("Legacy image_cache directory should be deleted", legacyCoilDir.exists())
        assertFalse("Stale temp file (>24h) should be deleted", staleTemp.exists())
        assertTrue("Fresh temp file should be preserved", freshTemp.exists())

        freshTemp.delete()
    }

    @Test
    fun pruneDirectoryToLimit_evictsOldestFilesWhilePreservingJournal() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dir = File(app.cacheDir, "test_prune_dir").apply {
            deleteRecursively()
            mkdirs()
        }
        val journal = File(dir, "journal").apply {
            writeText("coil-journal")
            setLastModified(1000L)
        }
        val oldest = File(dir, "tile_1").apply {
            writeBytes(ByteArray(6000))
            setLastModified(2000L)
        }
        val middle = File(dir, "tile_2").apply {
            writeBytes(ByteArray(6000))
            setLastModified(3000L)
        }
        val newest = File(dir, "tile_3").apply {
            writeBytes(ByteArray(6000))
            setLastModified(4000L)
        }

        AppStorageManager.pruneDirectoryToLimit(
            directory = dir,
            maxBytes = 10_000L,
            protectedNames = setOf("journal", "journal.tmp")
        )

        assertTrue("Protected journal must remain intact", journal.exists())
        assertFalse("Oldest cache file must be evicted first", oldest.exists())
        assertFalse("Second oldest file must be evicted to drop within 80% target", middle.exists())
        assertTrue("Newest cache file within budget should stay", newest.exists())
        assertTrue(AppStorageManager.directorySizeBytes(dir) <= 10_000L)

        dir.deleteRecursively()
    }

    @Test
    fun keylessMapConfiguration_buildsValidGeoUriAndTileMath() {
        val uri = LocationUtils.buildMapsUri("Scholar Stay", "Matwari, Hazaribagh", 24.0045, 85.3620)
        assertTrue(uri.toString().startsWith("geo:24.0045,85.362"))

        val (tx, ty) = MapTileMath.latLngToWorldTile(23.9935, 85.3585, zoom = 15)
        val (lat, lng) = MapTileMath.worldTileToLatLng(tx, ty, zoom = 15)
        assertTrue(lat in 23.98..24.01)
        assertTrue(lng in 85.34..85.37)
    }
}
