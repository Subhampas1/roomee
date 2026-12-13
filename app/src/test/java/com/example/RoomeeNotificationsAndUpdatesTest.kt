@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppNotification
import com.example.data.AuthUserSession
import com.example.data.ChatMessage
import com.example.data.NotificationCategory
import com.example.data.NotificationTargetType
import com.example.data.PlatformAnnouncement
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.notifications.AndroidSystemNotifier
import com.example.notifications.FcmPushManager
import com.example.notifications.NotificationJsonCodec
import com.example.notifications.RoomeeNotificationHelper
import com.example.notifications.RoomeeUpdatesDigestEngine
import com.example.ui.screens.NotificationsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.RoomeeViewModel
import org.junit.Assert.assertNull
import org.robolectric.Shadows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeNotificationsAndUpdatesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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

    private fun createViewModel(
        repo: FakeRoomeeDataSource,
        auth: FakeAuthSessionProvider = FakeAuthSessionProvider(),
        prefs: FakeUserPreferencesStore = FakeUserPreferencesStore(),
        notifier: FakeSystemNotifier = FakeSystemNotifier()
    ): RoomeeViewModel {
        return RoomeeViewModel(
            application = app,
            repository = repo,
            authProvider = auth,
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs,
            systemNotifier = notifier
        )
    }

    @Test
    fun liveDetectors_emitNotificationsForConfirmationsListingsAndMessages_withoutBaselineSpam() = runTest(testDispatcher) {
        val finderEmail = "student@roomee.com"
        val hostEmail = "host@roomee.com"
        val initialListing = PropertyListing(
            id = "prop_1",
            title = "Sunrise Residence",
            locality = "Matwari",
            rentPerMonth = 4500,
            roomType = "Single Bed",
            roomsAvailable = 2,
            ownerEmail = hostEmail,
            isVerified = false
        )
        val initialRequest = VisitRequest(
            id = "req_1",
            propertyId = "prop_1",
            propertyTitle = "Sunrise Residence",
            bookingType = "Book Room",
            date = "Dec 20, 2026",
            timeSlot = "10:00 AM",
            bookingCode = "RM-12345",
            status = "Pending",
            requesterEmail = finderEmail,
            ownerEmail = hostEmail
        )
        val repo = FakeRoomeeDataSource(
            initialListings = listOf(initialListing),
            initialRequests = listOf(initialRequest),
            initialUsers = listOf(
                UserProfile(email = finderEmail, name = "Aarav", role = "Room Finder"),
                UserProfile(email = hostEmail, name = "Host Ji", role = "Room Lister")
            ),
            initialMessages = listOf(
                ChatMessage(
                    id = "msg_0",
                    propertyId = "prop_1",
                    finderEmail = finderEmail,
                    senderEmail = finderEmail,
                    ownerEmail = hostEmail,
                    text = "Old baseline message",
                    timestamp = 1000L
                )
            )
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", finderEmail, true))
        val prefs = FakeUserPreferencesStore()
        // Mark digest already fresh so startup doesn't emit a digest automatically
        prefs.setLastDigestTimestamp(System.currentTimeMillis())
        val notifier = FakeSystemNotifier()

        val vm = createViewModel(repo, auth, prefs, notifier)
        val collectJob = backgroundScope.launch {
            vm.notifications.collect {}
        }
        val unreadJob = backgroundScope.launch {
            vm.unreadNotificationsCount.collect {}
        }
        advanceUntilIdle()

        // Baseline items must NOT spam alerts on startup
        assertTrue(notifier.postedNotifications.isEmpty())

        // 1. Booking confirmation status transition (Pending -> Accepted)
        repo.updateVisitRequestStatus("req_1", "Accepted", "Welcome!")
        advanceUntilIdle()
        assertTrue(
            vm.notifications.value.any {
                it.category == NotificationCategory.BOOKING_CONFIRMATION &&
                    it.title.contains("Confirmed", ignoreCase = true) &&
                    it.message.contains("RM-12345")
            }
        )

        // 2. New listing added + existing listing verified
        repo.insertListing(
            PropertyListing(
                id = "prop_2",
                title = "Green View Stay",
                locality = "VBU Road",
                rentPerMonth = 5200,
                roomType = "1BHK",
                roomsAvailable = 3,
                ownerEmail = hostEmail,
                isVerified = true
            )
        )
        repo.togglePropertyVerification("prop_1", true)
        advanceUntilIdle()
        assertTrue(
            vm.notifications.value.any {
                it.category == NotificationCategory.NEW_LISTING &&
                    it.title.contains("VBU Road") &&
                    it.targetId == "prop_2"
            }
        )
        assertTrue(
            vm.notifications.value.any {
                it.category == NotificationCategory.NEW_LISTING &&
                    it.title.contains("Verified Stay", ignoreCase = true) &&
                    it.targetId == "prop_1"
            }
        )

        // 3. Incoming message from host triggers notification; own message does not
        repo.insertMessage(
            ChatMessage(
                id = "msg_self",
                propertyId = "prop_1",
                finderEmail = finderEmail,
                senderEmail = finderEmail,
                ownerEmail = hostEmail,
                text = "Checking availability",
                timestamp = 2000L
            )
        )
        repo.insertMessage(
            ChatMessage(
                id = "msg_host",
                propertyId = "prop_1",
                finderEmail = finderEmail,
                senderEmail = hostEmail,
                ownerEmail = finderEmail,
                text = "Room is available for move-in!",
                timestamp = 3000L
            )
        )
        advanceUntilIdle()
        val messageNotifs = vm.notifications.value.filter { it.category == NotificationCategory.MESSAGE }
        assertEquals(1, messageNotifs.size)
        assertEquals("Room is available for move-in!", messageNotifs.first().message)
        assertEquals(NotificationTargetType.CHAT, messageNotifs.first().targetType)

        // System notifier received all 4 real-time alerts
        assertEquals(4, notifier.postedNotifications.size)
        assertEquals(4, vm.unreadNotificationsCount.value)

        collectJob.cancel()
        unreadJob.cancel()
    }

    @Test
    fun notificationPreferences_gateSystemAlertsAndDigestGenerationWorks() = runTest(testDispatcher) {
        val adminEmail = "subham@roomee.com"
        val repo = FakeRoomeeDataSource(
            initialListings = listOf(
                PropertyListing(
                    id = "prop_a",
                    title = "Campus Nest",
                    locality = "Matwari",
                    rentPerMonth = 4000,
                    roomType = "Single Bed",
                    roomsAvailable = 2,
                    isVerified = true
                )
            ),
            initialUsers = listOf(UserProfile(email = adminEmail, name = "Subham", role = "Admin"))
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("admin", adminEmail, true))
        val prefs = FakeUserPreferencesStore()
        prefs.setLastDigestTimestamp(System.currentTimeMillis())
        val notifier = FakeSystemNotifier()

        val vm = createViewModel(repo, auth, prefs, notifier)
        val collectJob = backgroundScope.launch { vm.notifications.collect {} }
        advanceUntilIdle()

        // Disable new listing & message system alerts
        vm.setNewListingAlertsEnabled(false)
        vm.setMessageAlertsEnabled(false)
        advanceUntilIdle()

        repo.insertListing(
            PropertyListing(
                id = "prop_b",
                title = "Quiet Corner",
                locality = "Korrah",
                rentPerMonth = 3800,
                roomType = "Double Bed",
                roomsAvailable = 1
            )
        )
        advanceUntilIdle()

        // In-app feed still records it, but system notifier suppressed it
        assertTrue(vm.notifications.value.any { it.targetId == "prop_b" })
        assertTrue(notifier.postedNotifications.isEmpty())

        // Admin publishes platform update -> appears as REGULAR_UPDATE + fires system alert
        var published = false
        vm.publishAnnouncement(
            title = "New Hazaribagh Stays Verified",
            message = "5 new student stays near VBU have been verified this week."
        ) { published = it }
        advanceUntilIdle()
        assertTrue(published)
        assertTrue(
            vm.notifications.value.any {
                it.category == NotificationCategory.REGULAR_UPDATE &&
                    it.title == "New Hazaribagh Stays Verified"
            }
        )
        assertEquals(1, notifier.postedNotifications.size)

        // Manual periodic digest refresh creates a digest update
        vm.refreshUpdatesDigest(force = true)
        advanceUntilIdle()
        assertEquals(
            1,
            vm.notifications.value.count {
                it.category == NotificationCategory.REGULAR_UPDATE &&
                    it.title.contains("Digest")
            }
        )

        // Repeated refreshes when data has not changed must NOT repeat/duplicate the notification
        val notifierCountBeforeRepeat = notifier.postedNotifications.size
        vm.refreshUpdatesDigest(force = true)
        advanceUntilIdle()
        vm.refreshUpdatesDigest(force = true)
        advanceUntilIdle()
        assertEquals(
            1,
            vm.notifications.value.count {
                it.category == NotificationCategory.REGULAR_UPDATE &&
                    it.title.contains("Digest")
            }
        )
        assertEquals(notifierCountBeforeRepeat, notifier.postedNotifications.size)

        // Clearing notifications and explicitly tapping refresh restores 1 digest without duplicating on next tap
        vm.clearNotifications()
        advanceUntilIdle()
        assertEquals(0, vm.notifications.value.size)
        vm.refreshUpdatesDigest(force = true)
        advanceUntilIdle()
        vm.refreshUpdatesDigest(force = true)
        advanceUntilIdle()
        assertEquals(
            1,
            vm.notifications.value.count {
                it.category == NotificationCategory.REGULAR_UPDATE &&
                    it.title.contains("Digest")
            }
        )

        collectJob.cancel()
    }

    @Test
    fun notificationHelperAndCodec_createChannelsBuildIntentsAndRoundTripJson() {
        RoomeeNotificationHelper.createNotificationChannels(app)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotNull(nm.getNotificationChannel(RoomeeNotificationHelper.CHANNEL_BOOKINGS))
        assertNotNull(nm.getNotificationChannel(RoomeeNotificationHelper.CHANNEL_MESSAGES))
        assertNotNull(nm.getNotificationChannel(RoomeeNotificationHelper.CHANNEL_UPDATES))

        val chatNotif = AppNotification(
            id = "n_chat_1",
            title = "New Message",
            message = "See you at 4 PM",
            category = NotificationCategory.MESSAGE,
            targetType = NotificationTargetType.CHAT,
            targetId = "prop_42",
            finderEmail = "finder@roomee.com",
            timestamp = 123456L,
            isRead = false
        )
        val intent = RoomeeNotificationHelper.buildLaunchIntent(app, chatNotif)
        assertEquals(RoomeeNotificationHelper.NAV_PROPERTY, intent.getStringExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET))
        assertEquals("prop_42", intent.getStringExtra(RoomeeNotificationHelper.EXTRA_PROPERTY_ID))
        assertTrue(intent.getBooleanExtra(RoomeeNotificationHelper.EXTRA_OPEN_CHAT, false))
        assertEquals("finder@roomee.com", intent.getStringExtra(RoomeeNotificationHelper.EXTRA_FINDER_EMAIL))

        val encoded = NotificationJsonCodec.encode(listOf(chatNotif))
        val decoded = NotificationJsonCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(chatNotif, decoded.first())
    }

    @Test
    fun digestEngine_buildsMeaningfulSummaryWhenDataExists() {
        val digestWithPending = RoomeeUpdatesDigestEngine.buildDigestNotification(
            listings = listOf(
                PropertyListing(
                    id = "p1",
                    title = "Royal PG",
                    locality = "Matwari",
                    rentPerMonth = 4800,
                    roomType = "Single Room",
                    roomsAvailable = 3,
                    isVerified = true
                )
            ),
            visitRequests = listOf(
                VisitRequest(id = "r1", propertyId = "p1", propertyTitle = "Royal PG", status = "Pending")
            ),
            announcements = emptyList(),
            userEmail = "student@roomee.com",
            nowMs = 900_000L
        )
        assertNotNull(digestWithPending)
        assertEquals("Roomee Digest", digestWithPending!!.title)
        assertEquals(NotificationCategory.REGULAR_UPDATE, digestWithPending.category)
        assertTrue(digestWithPending.message.contains("1 pending request"))
        assertTrue(digestWithPending.message.contains("1 room open"))
        assertFalse(digestWithPending.message.contains("(s)"))
        assertFalse(digestWithPending.message.contains("awaiting review"))
        assertFalse(digestWithPending.message.contains("across "))
        assertEquals(NotificationTargetType.BOOKINGS, digestWithPending.targetType)

        val spotlightDigest = RoomeeUpdatesDigestEngine.buildDigestNotification(
            listings = listOf(
                PropertyListing(
                    id = "p1",
                    title = "Royal PG",
                    locality = "Matwari",
                    rentPerMonth = 4800,
                    roomType = "Single Room",
                    roomsAvailable = 3,
                    isVerified = true
                )
            ),
            visitRequests = emptyList(),
            announcements = emptyList(),
            userEmail = "student@roomee.com",
            nowMs = 900_000L
        )
        assertNotNull(spotlightDigest)
        assertTrue(spotlightDigest!!.message.contains("Royal PG"))
        assertTrue(spotlightDigest.message.contains("Single Bed"))
        assertEquals(NotificationTargetType.PROPERTY, spotlightDigest.targetType)
    }

    @Test
    fun notificationsScreen_filtersMarksReadNavigatesAndClears() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesStore()
        val seededNotifs = listOf(
            AppNotification(
                id = "n1",
                title = "Booking Confirmed!",
                message = "Sunrise Residence confirmed for Dec 20",
                category = NotificationCategory.BOOKING_CONFIRMATION,
                targetType = NotificationTargetType.BOOKINGS,
                timestamp = 3000L
            ),
            AppNotification(
                id = "n2",
                title = "New Stay in Matwari",
                message = "Lotus Villa • ₹4200/mo",
                category = NotificationCategory.NEW_LISTING,
                targetType = NotificationTargetType.PROPERTY,
                targetId = "prop_lotus",
                timestamp = 2000L
            )
        )
        prefs.saveNotificationsJson(NotificationJsonCodec.encode(seededNotifs))
        prefs.setLastDigestTimestamp(System.currentTimeMillis())

        val vm = createViewModel(FakeRoomeeDataSource(), FakeAuthSessionProvider(), prefs)
        val collectJob = backgroundScope.launch { vm.notifications.collect {} }
        val unreadJob = backgroundScope.launch { vm.unreadNotificationsCount.collect {} }
        advanceUntilIdle()

        var openedBookingsCount = 0
        var openedPropertyId: String? = null

        composeTestRule.setContent {
            MyApplicationTheme {
                NotificationsScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenProperty = { id, _, _ -> openedPropertyId = id },
                    onOpenBookings = { openedBookingsCount++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(2, vm.unreadNotificationsCount.value)
        composeTestRule.onNodeWithText("Booking Confirmed!").assertIsDisplayed()
        composeTestRule.onNodeWithText("New Stay in Matwari").assertIsDisplayed()

        // Filter to New Stays only
        composeTestRule.onNodeWithTag("notif_filter_new_listing").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Booking Confirmed!").assertCountEquals(0)
        composeTestRule.onNodeWithText("New Stay in Matwari").assertIsDisplayed()

        // Tap New Stay card -> marks read & navigates to property
        composeTestRule.onNodeWithTag("notification_card_n2").performClick()
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        assertEquals("prop_lotus", openedPropertyId)
        assertEquals(1, vm.unreadNotificationsCount.value)

        // Reset filter to All and Mark all read
        composeTestRule.onNodeWithTag("notif_filter_all").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notifications_mark_all_read").performClick()
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        assertEquals(0, vm.unreadNotificationsCount.value)

        // Tap Booking card -> triggers bookings navigation
        composeTestRule.onNodeWithTag("notification_card_n1").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, openedBookingsCount)

        // Clear all notifications -> displays empty state
        composeTestRule.onNodeWithTag("notifications_clear_button").performClick()
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No updates yet").assertIsDisplayed()
        assertFalse(vm.notifications.value.any())

        collectJob.cancel()
        unreadJob.cancel()
    }

    @Test
    fun notificationsScreen_repeatedRefreshClicks_doNotDuplicateNotifications() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(
            initialListings = listOf(
                PropertyListing(
                    id = "prop_1",
                    title = "Campus Villa",
                    locality = "Matwari",
                    rentPerMonth = 4500,
                    roomType = "Single Bed",
                    roomsAvailable = 2,
                    isVerified = true
                )
            )
        )
        val prefs = FakeUserPreferencesStore()
        prefs.setLastDigestTimestamp(System.currentTimeMillis())

        val vm = createViewModel(repo, FakeAuthSessionProvider(), prefs)
        val collectJob = backgroundScope.launch { vm.notifications.collect {} }
        advanceUntilIdle()

        composeTestRule.setContent {
            MyApplicationTheme {
                NotificationsScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenProperty = { _, _, _ -> },
                    onOpenBookings = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Tap refresh icon 3 times consecutively
        repeat(3) {
            composeTestRule.onNodeWithTag("notifications_refresh_button").performClick()
            advanceUntilIdle()
            composeTestRule.waitForIdle()
        }

        // Only 1 digest notification should exist
        composeTestRule.onAllNodesWithText("Roomee Digest").assertCountEquals(1)
        assertEquals(1, vm.notifications.value.count { it.title == "Roomee Digest" })

        collectJob.cancel()
    }

    @Test
    fun fcmPushManager_parseRemoteMessage_mapsBookingsListingsChatAndUpdates() {
        val bookingPush = FcmPushManager.parseRemoteMessage(
            notificationTitle = "Visit Confirmed!",
            notificationBody = "Green View Stay confirmed for tomorrow 10 AM.",
            data = mapOf("category" to "booking_confirmation", "propertyId" to "prop_77"),
            messageId = "m100",
            nowMs = 5000L
        )
        assertNotNull(bookingPush)
        assertEquals("fcm_m100", bookingPush!!.id)
        assertEquals(NotificationCategory.BOOKING_CONFIRMATION, bookingPush.category)
        assertEquals(NotificationTargetType.BOOKINGS, bookingPush.targetType)
        assertEquals("prop_77", bookingPush.targetId)

        val listingPush = FcmPushManager.parseRemoteMessage(
            notificationTitle = null,
            notificationBody = null,
            data = mapOf(
                "title" to "New 1BHK in Korrah",
                "body" to "Campus Heights • ₹5500/mo",
                "category" to "new_listing",
                "propertyId" to "prop_88"
            ),
            messageId = "m101"
        )
        assertNotNull(listingPush)
        assertEquals(NotificationCategory.NEW_LISTING, listingPush!!.category)
        assertEquals(NotificationTargetType.PROPERTY, listingPush.targetType)
        assertEquals("prop_88", listingPush.targetId)

        val chatPush = FcmPushManager.parseRemoteMessage(
            notificationTitle = "Message from Host",
            notificationBody = "Yes, room 204 is open.",
            data = mapOf(
                "category" to "message",
                "propertyId" to "prop_88",
                "finderEmail" to "student@roomee.com",
                "openChat" to "true"
            ),
            messageId = "m102"
        )
        assertNotNull(chatPush)
        assertEquals(NotificationCategory.MESSAGE, chatPush!!.category)
        assertEquals(NotificationTargetType.CHAT, chatPush.targetType)
        assertEquals("student@roomee.com", chatPush.finderEmail)

        val updatePush = FcmPushManager.parseRemoteMessage(
            notificationTitle = "Roomee Weekly Digest",
            notificationBody = "3 newly verified rooms near VBU.",
            data = emptyMap(),
            messageId = "m103"
        )
        assertNotNull(updatePush)
        assertEquals(NotificationCategory.REGULAR_UPDATE, updatePush!!.category)
        assertEquals(NotificationTargetType.NONE, updatePush.targetType)

        assertNull(FcmPushManager.parseRemoteMessage(null, null, emptyMap()))
    }

    @Test
    fun androidSystemNotifier_postsStatusBarNotificationWhenPermissionGranted() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        val notif = AppNotification(
            id = "push_booking_1",
            title = "Booking Confirmed!",
            message = "Sunrise Residence confirmed for Dec 22.",
            category = NotificationCategory.BOOKING_CONFIRMATION,
            targetType = NotificationTargetType.BOOKINGS,
            targetId = "prop_1",
            timestamp = 10_000L
        )
        AndroidSystemNotifier(app).notify(notif)

        val posted = shadowNm.allNotifications
        assertTrue(posted.isNotEmpty())
        val androidNotif = posted.last()
        assertEquals(RoomeeNotificationHelper.CHANNEL_BOOKINGS, androidNotif.channelId)
        assertEquals("Booking Confirmed!", androidNotif.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Sunrise Residence confirmed for Dec 22.", androidNotif.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("Booking", androidNotif.extras.getString(Notification.EXTRA_SUB_TEXT))
        assertNull(androidNotif.extras.getString(Notification.EXTRA_SUMMARY_TEXT))
        assertTrue((androidNotif.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertEquals(0xFF059669.toInt(), androidNotif.color)
        assertTrue((androidNotif.actions?.size ?: 0) >= 1)
        assertNotNull(androidNotif.contentIntent)
    }

    @Test
    fun viewModel_sendTestMobilePush_andSaveProfilePreservesFcmToken() = runTest(testDispatcher) {
        val email = "finder@roomee.com"
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(
                    email = email,
                    name = "Riya",
                    phone = "9876543210",
                    role = "Room Finder",
                    fcmToken = "fcm_token_xyz"
                )
            )
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", email, true))
        val prefs = FakeUserPreferencesStore()
        prefs.setLastDigestTimestamp(System.currentTimeMillis())
        val notifier = FakeSystemNotifier()

        val vm = createViewModel(repo, auth, prefs, notifier)
        val notifJob = backgroundScope.launch { vm.notifications.collect {} }
        val profileJob = backgroundScope.launch { vm.currentUserProfile.collect {} }
        advanceUntilIdle()

        vm.sendTestMobilePush()
        advanceUntilIdle()
        assertEquals(1, notifier.postedNotifications.size)
        assertEquals("Roomee Mobile Push Ready", notifier.postedNotifications.first().title)

        // Saving edited profile without specifying token must preserve existing fcmToken
        var saved = false
        vm.saveProfile(
            UserProfile(
                email = email,
                name = "Riya Sharma",
                phone = "9876543210",
                role = "Room Finder",
                fcmToken = ""
            )
        ) { saved = it }
        advanceUntilIdle()
        assertTrue(saved)
        assertEquals("fcm_token_xyz", repo.usersState.value.first { it.email == email }.fcmToken)

        notifJob.cancel()
        profileJob.cancel()
    }

    @Test
    fun notifications_doNotRepeatAcrossAppRestartsAndBaselineEmissions() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(
            initialListings = listOf(
                PropertyListing(
                    id = "prop_1",
                    title = "Campus Nest",
                    locality = "Matwari",
                    rentPerMonth = 4500,
                    roomType = "Single Bed",
                    roomsAvailable = 2,
                    isVerified = true
                )
            )
        )
        repo.announcementsState.value = listOf(
            PlatformAnnouncement(
                id = "ann_existing",
                title = "Welcome to Roomee",
                message = "Explore verified stays across Hazaribagh.",
                createdAt = 10_000L
            )
        )
        val prefs = FakeUserPreferencesStore()
        val notifier1 = FakeSystemNotifier()

        // First app session: initial startup shows digest once, does NOT spam existing baseline announcement
        val vm1 = createViewModel(repo, FakeAuthSessionProvider(), prefs, notifier1)
        val job1 = backgroundScope.launch { vm1.notifications.collect {} }
        advanceUntilIdle()
        assertEquals(1, notifier1.postedNotifications.size)
        assertEquals("Roomee Digest", notifier1.postedNotifications.first().title)

        // New announcement arrives live -> fires once
        repo.insertAnnouncement(
            PlatformAnnouncement(
                id = "ann_live_2",
                title = "Weekend Offer",
                message = "Zero brokerage on Matwari rooms.",
                createdAt = 20_000L
            )
        )
        advanceUntilIdle()
        assertEquals(2, notifier1.postedNotifications.size)
        job1.cancel()

        // Simulate restart: reset digest timestamp as if interval elapsed & launch fresh ViewModel with same prefs
        prefs.setLastDigestTimestamp(0L)
        val notifier2 = FakeSystemNotifier()
        val vm2 = createViewModel(repo, FakeAuthSessionProvider(), prefs, notifier2)
        val job2 = backgroundScope.launch { vm2.notifications.collect {} }
        advanceUntilIdle()
        vm2.refreshUpdatesDigest(force = false)
        advanceUntilIdle()

        // Neither the previously shown digest nor existing announcements may be re-posted
        assertTrue(notifier2.postedNotifications.isEmpty())
        job2.cancel()
    }

    @Test
    fun notificationDedupeKeyAndSystemNotifier_behaveConsistently() {
        val digestA = AppNotification(
            id = "digest_1",
            title = "Roomee Digest",
            message = "1 room open",
            category = NotificationCategory.REGULAR_UPDATE,
            timestamp = 100L
        )
        val digestB = AppNotification(
            id = "digest_2",
            title = "Roomee Digest",
            message = "1 room open",
            category = NotificationCategory.REGULAR_UPDATE,
            timestamp = 999L
        )
        assertEquals(
            RoomeeNotificationHelper.dedupeKey(digestA),
            RoomeeNotificationHelper.dedupeKey(digestB)
        )

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        AndroidSystemNotifier(app).notify(
            AppNotification(
                id = "ann_none_1",
                title = "Platform Maintenance",
                message = "Brief window tonight at 11 PM.",
                category = NotificationCategory.REGULAR_UPDATE,
                targetType = NotificationTargetType.NONE,
                timestamp = 50_000L
            )
        )
        val posted = shadowNm.allNotifications.last()
        assertEquals("Update", posted.extras.getString(Notification.EXTRA_SUB_TEXT))
        assertTrue(posted.actions.isNullOrEmpty())
    }
}
