@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppNotification
import com.example.data.AuthUserSession
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType
import com.example.data.UserProfile
import com.example.notifications.AndroidSystemNotifier
import com.example.notifications.FcmPushManager
import com.example.notifications.RoomeeNotificationHelper
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeNotificationSecurityTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var app: Application

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun remoteFcmPayload_rejectsPathTraversalAndCapsLengths() {
        val longTitle = "A".repeat(300)
        val longBody = "B".repeat(1200)
        val parsed = FcmPushManager.parseRemoteMessage(
            notificationTitle = longTitle,
            notificationBody = longBody,
            data = mapOf(
                "category" to "message",
                "propertyId" to "../../users/admin",
                "finderEmail" to "evil/../../admin@roomee.com",
                "openChat" to "true"
            ),
            messageId = "../bad_msg_id"
        )
        assertNotNull(parsed)
        assertEquals(150, parsed!!.title.length)
        assertEquals(600, parsed.message.length)
        // Path traversal propertyId and finderEmail MUST be dropped
        assertEquals("", parsed.targetId)
        assertEquals("", parsed.finderEmail)
        assertEquals(NotificationTargetType.NONE, parsed.targetType)
        assertFalse(parsed.id.contains(".."))
    }

    @Test
    fun systemNotification_usesPrivateVisibilityAndSanitizesLaunchExtras() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        val unsafeNotif = AppNotification(
            id = "n_sec_1",
            title = "Booking Confirmed",
            message = "Private booking code RM-99999",
            category = NotificationCategory.BOOKING_CONFIRMATION,
            targetType = NotificationTargetType.CHAT,
            targetId = "../users/secret",
            finderEmail = "bad/email@roomee.com",
            timestamp = 1000L
        )
        AndroidSystemNotifier(app).notify(unsafeNotif)

        val posted = shadowNm.allNotifications.last()
        assertEquals(Notification.VISIBILITY_PRIVATE, posted.visibility)

        val intent = RoomeeNotificationHelper.buildLaunchIntent(app, unsafeNotif)
        assertEquals(RoomeeNotificationHelper.NAV_NOTIFICATIONS, intent.getStringExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET))
        assertFalse(intent.hasExtra(RoomeeNotificationHelper.EXTRA_PROPERTY_ID))
        assertFalse(intent.hasExtra(RoomeeNotificationHelper.EXTRA_FINDER_EMAIL))
    }

    @Test
    fun logout_clearsStoredNotificationsAndFcmToken() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder", fcmToken = "fcm_tok_123")
            )
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
        val prefs = FakeUserPreferencesStore().apply {
            setFcmToken("fcm_tok_123")
            saveNotificationsJson("[{\"id\":\"msg_1\",\"title\":\"Secret Chat\",\"message\":\"OTP or phone\"}]")
        }
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true), preferencesStore = prefs)
        val job = backgroundScope.launch { vm.notifications.collect {} }
        advanceUntilIdle()

        assertTrue(vm.notifications.value.any { it.id == "msg_1" })
        vm.logout()
        advanceUntilIdle()

        assertEquals("", prefs.fcmToken.value)
        assertEquals("", prefs.storedNotificationsJson.value)
        assertTrue(vm.notifications.value.none { it.id == "msg_1" })
        assertEquals("", repo.usersState.value.first().fcmToken)
        job.cancel()
    }
}
