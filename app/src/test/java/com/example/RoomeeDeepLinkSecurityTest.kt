@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.notifications.RoomeeNotificationHelper
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeDeepLinkSecurityTest {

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

    @Test
    fun unauthenticatedIntentTargetingBookings_isIgnored() {
        val repo = FakeRoomeeDataSource()
        val vm = RoomeeViewModel(app, repo, FakeAuthSessionProvider(null), FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        val craftedIntent = Intent(app, MainActivity::class.java).apply {
            putExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET, RoomeeNotificationHelper.NAV_BOOKINGS)
        }

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeApp(viewModel = vm, launchIntent = craftedIntent)
            }
        }
        composeTestRule.waitForIdle()

        // Signed-out user must NOT be navigated to BookingsScreen
        composeTestRule.onAllNodesWithTag("bookings_signin_button").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Admin").assertCountEquals(0)
    }

    @Test
    fun craftedIntentTargetingUnauthorizedChatThread_doesNotOpenVictimsChat() {
        val prop = PropertyListing(
            id = "prop_1",
            title = "Sunrise PG",
            locality = "Matwari",
            rentPerMonth = 4500,
            ownerEmail = "host@roomee.com",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "attacker@roomee.com", name = "Attacker", role = "Room Finder"),
                UserProfile(email = "victim@roomee.com", name = "Victim", role = "Room Finder"),
                UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
            ),
            initialListings = listOf(prop)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_att", "attacker@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        val craftedIntent = Intent(app, MainActivity::class.java).apply {
            putExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET, RoomeeNotificationHelper.NAV_PROPERTY)
            putExtra(RoomeeNotificationHelper.EXTRA_PROPERTY_ID, "prop_1")
            putExtra(RoomeeNotificationHelper.EXTRA_OPEN_CHAT, true)
            putExtra(RoomeeNotificationHelper.EXTRA_FINDER_EMAIL, "victim@roomee.com")
        }

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeApp(viewModel = vm, launchIntent = craftedIntent)
            }
        }
        composeTestRule.waitForIdle()

        // Attacker must NOT see victim's auto-opened chat sheet
        composeTestRule.onAllNodesWithTag("chat_messages_list").assertCountEquals(0)
    }

    @Test
    fun pathTraversalPropertyIdIntent_isRejected() {
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder"))
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        val traversalIntent = Intent(app, MainActivity::class.java).apply {
            putExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET, RoomeeNotificationHelper.NAV_PROPERTY)
            putExtra(RoomeeNotificationHelper.EXTRA_PROPERTY_ID, "../../users/admin@roomee.com")
        }

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeApp(viewModel = vm, launchIntent = traversalIntent)
            }
        }
        composeTestRule.waitForIdle()

        // Should stay on Home and NOT display Property not found screen from path traversal
        composeTestRule.onAllNodesWithText("Property not found").assertCountEquals(0)
    }
}
