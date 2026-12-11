@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.CatboxImageUploader
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.viewmodel.RoomeeViewModel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeImageUploadSecurityTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var app: Application
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val requestCount = AtomicInteger(0)
    private var responseCode = 200
    private var responseLocation: String? = null
    private var responseBody = "https://files.catbox.moe/safe.jpg"

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        app = ApplicationProvider.getApplicationContext()
        requestCount.set(0)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/upload") { exchange ->
            requestCount.incrementAndGet()
            exchange.requestBody.readBytes()
            responseLocation?.let { exchange.responseHeaders.add("Location", it) }
            val bytes = responseBody.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(responseCode, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}/upload"
    }

    @After
    fun tearDown() {
        server.stop(0)
        Dispatchers.resetMain()
    }

    @Test
    fun catboxUploader_rejectsOversizedPayloadsRedirectsAndUnallowlistedHosts() = runTest(testDispatcher) {
        val uploader = CatboxImageUploader(endpointUrl = baseUrl)

        // 1. Oversized (> 10 MB) fails before hitting network
        val oversized = ByteArray(CatboxImageUploader.MAX_UPLOAD_BYTES + 1)
        val overRes = uploader.uploadJpeg(oversized, "../../evil.jpg")
        assertTrue(overRes.isFailure)
        assertEquals(0, requestCount.get())

        // 2. Unallowlisted host / javascript: URL in response MUST fail
        responseCode = 200
        responseLocation = null
        responseBody = "https://evil.example.com/payload.jpg"
        assertTrue(uploader.uploadJpeg(byteArrayOf(1, 2, 3), "room.jpg").isFailure)

        responseBody = "javascript:alert(1)"
        assertTrue(uploader.uploadJpeg(byteArrayOf(1, 2, 3), "room.jpg").isFailure)

        // 3. HTTP 302 redirect MUST NOT be followed silently (sharedClient has followRedirects = false)
        responseCode = 302
        responseLocation = "https://evil.example.com/ssrf"
        responseBody = ""
        assertTrue(uploader.uploadJpeg(byteArrayOf(1, 2, 3), "room.jpg").isFailure)
    }

    @Test
    fun addListing_rejectsNonImageUriBytesInsteadOfUploadingRawArbitraryFile() = runTest(testDispatcher) {
        val fakeUploader = FakeImageUploader()
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister"))
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_h", "host@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, fakeUploader, initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        val nonImageFile = File(app.cacheDir, "malicious_script.txt").apply {
            writeText("not a valid bitmap or jpeg image")
        }
        val uri = Uri.fromFile(nonImageFile)

        val latch = java.util.concurrent.CountDownLatch(1)
        var completed = false
        vm.addListing(
            listing = PropertyListing(
                title = "Safe PG",
                locality = "Matwari",
                rentPerMonth = 4500,
                ownerPhone = "9999988888",
                imageUrl = "javascript:alert(1)"
            ),
            uris = listOf(uri),
            context = app
        ) {
            completed = it
            latch.countDown()
        }
        assertTrue(latch.await(5, java.util.concurrent.TimeUnit.SECONDS))

        assertTrue(completed)
        // Raw text bytes must NOT have been uploaded!
        assertTrue(fakeUploader.uploadedByteSizes.isEmpty())
        val saved = repo.listingsState.value.first()
        // Unsafe imageUrl sanitized and ownerPhone redacted on public listing
        assertEquals("", saved.imageUrl)
        assertEquals("", saved.ownerPhone)

        nonImageFile.delete()
    }
}
