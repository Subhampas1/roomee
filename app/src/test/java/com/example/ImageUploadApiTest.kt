package com.example

import com.example.data.CatboxImageUploader
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class ImageUploadApiTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val requestCount = AtomicInteger(0)
    private val lastMethod = AtomicReference("")
    private val lastContentType = AtomicReference("")
    private val lastBodyText = AtomicReference("")

    private var responseCode = 200
    private var responseBody = "https://files.catbox.moe/sample_img.jpg"

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/upload") { exchange ->
            requestCount.incrementAndGet()
            lastMethod.set(exchange.requestMethod)
            lastContentType.set(exchange.requestHeaders.getFirst("Content-Type") ?: "")
            val bytes = exchange.requestBody.readBytes()
            lastBodyText.set(String(bytes, Charsets.UTF_8))

            val respBytes = responseBody.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(responseCode, respBytes.size.toLong())
            exchange.responseBody.use { it.write(respBytes) }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}/upload"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun uploadJpeg_sendsMultipartPostAndReturnsHttpsUrl() = runTest {
        responseCode = 200
        responseBody = "https://files.catbox.moe/test_photo.jpg\n"
        val uploader = CatboxImageUploader(endpointUrl = baseUrl, client = OkHttpClient())

        val result = uploader.uploadJpeg("fake-jpeg-bytes".toByteArray(), "room_photo.jpg")

        assertTrue(result.isSuccess)
        assertEquals("https://files.catbox.moe/test_photo.jpg", result.getOrNull())
        assertEquals(1, requestCount.get())
        assertEquals("POST", lastMethod.get())
        assertTrue(lastContentType.get().startsWith("multipart/form-data"))
        assertTrue(lastBodyText.get().contains("name=\"reqtype\""))
        assertTrue(lastBodyText.get().contains("fileupload"))
        assertTrue(lastBodyText.get().contains("name=\"fileToUpload\""))
        assertTrue(lastBodyText.get().contains("room_photo.jpg"))
        assertTrue(lastBodyText.get().contains("fake-jpeg-bytes"))
    }

    @Test
    fun uploadJpeg_upgradesHttpUrlToHttps() = runTest {
        responseCode = 200
        responseBody = "http://files.catbox.moe/legacy_link.jpg"
        val uploader = CatboxImageUploader(endpointUrl = baseUrl, client = OkHttpClient())

        val result = uploader.uploadJpeg(byteArrayOf(1, 2, 3), "photo.jpg")

        assertTrue(result.isSuccess)
        assertEquals("https://files.catbox.moe/legacy_link.jpg", result.getOrNull())
    }

    @Test
    fun uploadJpeg_failsGracefullyOnHttp500() = runTest {
        responseCode = 500
        responseBody = "Internal Server Error"
        val uploader = CatboxImageUploader(endpointUrl = baseUrl, client = OkHttpClient())

        val result = uploader.uploadJpeg(byteArrayOf(1, 2, 3), "photo.jpg")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("500") == true)
    }

    @Test
    fun uploadJpeg_rejectsMalformedHtmlErrorResponse() = runTest {
        responseCode = 200
        responseBody = "<html><body>Rate limited</body></html>"
        val uploader = CatboxImageUploader(endpointUrl = baseUrl, client = OkHttpClient())

        val result = uploader.uploadJpeg(byteArrayOf(1, 2, 3), "photo.jpg")

        assertTrue(result.isFailure)
    }

    @Test
    fun uploadJpeg_rejectsEmptyPayloadWithoutMakingNetworkRequest() = runTest {
        val uploader = CatboxImageUploader(endpointUrl = baseUrl, client = OkHttpClient())

        val result = uploader.uploadJpeg(byteArrayOf(), "empty.jpg")

        assertTrue(result.isFailure)
        assertEquals(0, requestCount.get())
    }
}
