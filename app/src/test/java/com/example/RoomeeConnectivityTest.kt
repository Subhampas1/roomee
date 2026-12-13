package com.example

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.AndroidNetworkMonitor
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeConnectivityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun androidNetworkMonitor_detectsOfflineWhenNoActiveNetwork() {
        val context = app()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        requireNotNull(activeNetwork)

        // Online: transport + NET_CAPABILITY_INTERNET
        val onlineCaps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(onlineCaps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(onlineCaps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(cm).setNetworkCapabilities(activeNetwork, onlineCaps)

        val monitor = AndroidNetworkMonitor(context)
        assertTrue(monitor.checkConnectivityNow())
        assertTrue(monitor.isOnline.value)

        // Offline: transport present without NET_CAPABILITY_INTERNET
        val noInternetCaps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(noInternetCaps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(cm).setNetworkCapabilities(activeNetwork, noInternetCaps)
        assertFalse(monitor.checkConnectivityNow())
        assertFalse(monitor.isOnline.value)

        // Offline: airplane mode / no active network
        shadowOf(cm).setActiveNetworkInfo(null)
        shadowOf(cm).clearAllNetworks()
        assertFalse(monitor.checkConnectivityNow())
        assertFalse(monitor.isOnline.value)

        monitor.stop()
    }

    @Test
    fun viewModel_blocksNetworkMutationsWhenOffline_andResumesWhenOnline() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val finder = UserProfile(email = "finder@roomee.com", name = "Finder", phone = "9876543210", role = "Room Finder")
                val prop = PropertyListing(id = "p1", title = "VBU PG", locality = "VBU Road", rentPerMonth = 4000, roomsAvailable = 2, ownerEmail = "host@roomee.com")
                val existingReq = VisitRequest(id = "r1", propertyId = "p1", propertyTitle = "VBU PG", date = "Dec 24, 2026", status = "Pending", requesterEmail = "finder@roomee.com", ownerEmail = "host@roomee.com")

                val repo = FakeRoomeeDataSource(
                    initialListings = listOf(prop),
                    initialUsers = listOf(finder),
                    initialRequests = listOf(existingReq)
                )
                val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
                val networkMonitor = FakeNetworkMonitor(initialOnline = false)
                val vm = RoomeeViewModel(app(), repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = networkMonitor)

                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allListingsRaw.collect {} }
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.currentUserProfile.collect {} }
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.visitRequests.collect {} }

                assertFalse(vm.isOnline.value)
                assertFalse(vm.refreshConnectivity())

                // Offline booking rejected immediately
                var bookingOk = true
                vm.submitVisitRequest("p1", "VBU PG", "Dec 25, 2026", bookingType = "Book Room") { ok, _ ->
                    bookingOk = ok
                }
                assertFalse(bookingOk)
                assertEquals(1, repo.requestsState.value.size)

                // Offline listing creation rejected immediately
                var listingOk = true
                vm.addListing(PropertyListing(title = "New PG", locality = "Matwari", rentPerMonth = 4500), emptyList(), app()) {
                    listingOk = it
                }
                assertFalse(listingOk)
                assertEquals(1, repo.listingsState.value.size)

                // Offline profile update, chat, and booking cancel rejected
                var profileOk = true
                vm.saveProfile(finder.copy(name = "Updated")) { profileOk = it }
                assertFalse(profileOk)
                vm.sendMessage("p1", "finder@roomee.com", "Hello")
                assertTrue(repo.messagesState.value.isEmpty())
                vm.updateVisitStatus("r1", "Cancelled")
                assertEquals("Pending", repo.requestsState.value.first().status)

                // Restore internet -> actions work again
                networkMonitor.setOnline(true)
                assertTrue(vm.refreshConnectivity())

                var onlineBookingOk = false
                vm.submitVisitRequest("p1", "VBU PG", "Dec 25, 2026", bookingType = "Book Room") { ok, _ ->
                    onlineBookingOk = ok
                }
                assertTrue(onlineBookingOk)
                assertEquals(2, repo.requestsState.value.size)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun roomeeApp_showsOfflineDialogAndBannerWhenOffline_andHidesWhenBackOnline() {
        val networkMonitor = FakeNetworkMonitor(initialOnline = false)
        val repo = FakeRoomeeDataSource()
        val vm = RoomeeViewModel(app(), repo, FakeAuthSessionProvider(), FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = networkMonitor)

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeApp(vm)
            }
        }

        // Both dialog and top banner explain internet requirement
        composeTestRule.onNodeWithTag("offline_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Internet Connection Required").assertIsDisplayed()
        composeTestRule.onNodeWithTag("offline_banner").assertIsDisplayed()

        // Dismiss dialog -> persistent top banner remains visible
        composeTestRule.onNodeWithTag("offline_dialog_dismiss_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("offline_dialog").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithTag("offline_banner").assertIsDisplayed()

        // Clicking Retry while still offline keeps banner displayed
        composeTestRule.onNodeWithTag("offline_retry_button").performClick()
        composeTestRule.onNodeWithTag("offline_banner").assertIsDisplayed()

        // Internet restored -> banner disappears automatically
        networkMonitor.setOnline(true)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("offline_banner").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun offlineSettings_prioritizesMobileDataIntents() {
        val actions = com.example.ui.components.buildMobileDataSettingsIntents().map { it.action }
        assertEquals(android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS, actions.first())
        assertTrue(actions.contains(android.provider.Settings.ACTION_NETWORK_OPERATOR_SETTINGS))
        assertTrue(actions.contains(android.provider.Settings.ACTION_SETTINGS))
        assertTrue(actions.indexOf(android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS) < actions.indexOf(android.provider.Settings.ACTION_WIRELESS_SETTINGS))
    }
}
