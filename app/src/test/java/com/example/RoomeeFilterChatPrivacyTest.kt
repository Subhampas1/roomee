@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.mockListings
import com.example.data.normalizeGenderDisplay
import com.example.data.normalizeRoomTypeDisplay
import com.example.ui.components.ChatSheet
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeFilterChatPrivacyTest {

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

    private fun TestScope.activateFlows(vm: RoomeeViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allListingsRaw.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.currentUserProfile.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.visitRequests.collect {} }
    }

    @Test
    fun seedDataAndDisplayHelpers_excludeSingleRoomAndCoedTags() {
        mockListings.forEach { listing ->
            assertFalse("Co-ed must be removed from SeedData", listing.genderAllowed.equals("Co-ed", ignoreCase = true))
            assertFalse("Single Room must be removed from SeedData", listing.roomType.equals("Single Room", ignoreCase = true))
            assertTrue(
                "Room type should be Single Bed, Double Bed, 1BHK, or 2BHK",
                listing.roomType in listOf("Single Bed", "Double Bed", "1BHK", "2BHK")
            )
        }
        assertEquals("Single Bed", normalizeRoomTypeDisplay("Single Room"))
        assertEquals("Double Bed", normalizeRoomTypeDisplay("Shared Room"))
        assertEquals("1BHK", normalizeRoomTypeDisplay("Private Flat"))
        assertEquals("", normalizeGenderDisplay("Co-ed"))
    }

    @Test
    fun viewModel_filtersBySingleBedDoubleBed1Bhk2Bhk() = runTest(testDispatcher) {
        val listings = listOf(
            PropertyListing(id = "1", title = "S1", locality = "Matwari", roomType = "Single Bed", genderAllowed = "Boys", rentPerMonth = 3500),
            PropertyListing(id = "2", title = "D1", locality = "Matwari", roomType = "Double Bed", genderAllowed = "Boys", rentPerMonth = 3000),
            PropertyListing(id = "3", title = "B1", locality = "Matwari", roomType = "1BHK", genderAllowed = "Girls", rentPerMonth = 6500),
            PropertyListing(id = "4", title = "B2", locality = "Matwari", roomType = "2BHK", genderAllowed = "Boys", rentPerMonth = 9000)
        )
        val repo = FakeRoomeeDataSource(initialListings = listings)
        val vm = RoomeeViewModel(app, repo, FakeAuthSessionProvider(), FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        vm.updateFilter { it.copy(accommodationType = "Single Bed") }
        assertEquals(listOf("1"), vm.uiState.value.map { it.id })

        vm.updateFilter { it.copy(accommodationType = "Double Bed") }
        assertEquals(listOf("2"), vm.uiState.value.map { it.id })

        vm.updateFilter { it.copy(accommodationType = "1BHK") }
        assertEquals(listOf("3"), vm.uiState.value.map { it.id })

        vm.updateFilter { it.copy(accommodationType = "2BHK") }
        assertEquals(listOf("4"), vm.uiState.value.map { it.id })
    }

    @Test
    fun homeScreen_collapsedAndExpandedBudgetAndRoomFiltersWorkWithoutCoedOrSingleRoom() {
        val listings = listOf(
            PropertyListing(id = "p_low", title = "Budget Single Bed", locality = "Babu Gaon", roomType = "Single Bed", genderAllowed = "Boys", rentPerMonth = 3200),
            PropertyListing(id = "p_high", title = "Executive 2BHK Flat", locality = "Matwari", roomType = "2BHK", genderAllowed = "Boys", rentPerMonth = 9500)
        )
        val repo = FakeRoomeeDataSource(initialListings = listings)
        val vm = RoomeeViewModel(app, repo, FakeAuthSessionProvider(), FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeScreen(viewModel = vm, onPropertyClick = {}, onAddPropertyClick = {})
            }
        }

        // Legacy labels must never appear
        composeTestRule.onAllNodesWithText("Co-ed", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Single Room", substring = true).assertCountEquals(0)

        // Open collapsed quick Budget/Expenses panel
        composeTestRule.onNodeWithTag("home_quick_filters_row").performScrollToNode(hasTestTag("chip_budget_filter"))
        composeTestRule.onNodeWithTag("chip_budget_filter").performClick()
        composeTestRule.onNodeWithTag("quick_budget_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("Under ₹4k").performClick()

        composeTestRule.onNodeWithTag("home_listings_list").performScrollToNode(hasText("Budget Single Bed"))
        composeTestRule.onNodeWithText("Budget Single Bed").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Executive 2BHK Flat").assertCountEquals(0)

        // Open expanded Filter sheet and verify expanded budget card + 2BHK/Single Bed options
        composeTestRule.onNodeWithTag("home_filters_button").performClick()
        composeTestRule.onNodeWithTag("expanded_budget_card").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Co-ed", substring = true).assertCountEquals(0)
        composeTestRule.onNodeWithTag("clear_filters_button").performClick()
        composeTestRule.onNodeWithTag("apply_filters_button").performClick()

        composeTestRule.onNodeWithTag("chip_budget_filter").performClick()
        composeTestRule.onNodeWithTag("home_listings_list").performScrollToNode(hasText("Executive 2BHK Flat"))
        composeTestRule.onNodeWithText("Executive 2BHK Flat").assertIsDisplayed()
    }

    @Test
    fun propertyDetails_hidesOwnerPhoneFromUser_andSubmitsCallbackRequestWithUserPhone() {
        val finder = UserProfile(email = "finder@roomee.com", name = "Rohan", phone = "", role = "Room Finder")
        val property = PropertyListing(
            id = "p_priv",
            title = "Privacy Verified Stay",
            locality = "Matwari",
            rentPerMonth = 4500,
            deposit = 4500,
            roomType = "Single Bed",
            roomsAvailable = 2,
            genderAllowed = "Boys",
            ownerName = "Host Ramesh",
            ownerPhone = "9988776655",
            ownerEmail = "host@roomee.com",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(initialListings = listOf(property), initialUsers = listOf(finder))
        val auth = FakeAuthSessionProvider(AuthUserSession("u_find", "finder@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                PropertyDetailsScreen(propertyId = "p_priv", viewModel = vm, onBack = {})
            }
        }

        // User must NEVER see Call Host or owner mobile number
        composeTestRule.onAllNodesWithText("Call Host").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("9988776655", substring = true).assertCountEquals(0)

        // Request Call opens callback dialog and submits user's mobile number to host
        composeTestRule.onNodeWithTag("details_request_call_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("callback_phone_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Request a Callback").assertIsDisplayed()
        composeTestRule.onNodeWithTag("callback_submit_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("callback_phone_input").performScrollTo().performTextReplacement("9123456789")
        composeTestRule.onNodeWithTag("callback_submit_button").assertIsEnabled().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Callback Request Sent!").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Callback Request Sent!").assertIsDisplayed()
        assertEquals(1, repo.requestsState.value.size)
        val created = repo.requestsState.value.first()
        assertEquals("Callback Request", created.bookingType)
        assertEquals("9123456789", created.requesterPhone)
    }

    @Test
    fun bookingsScreen_hidesOwnerPhoneFromFinder_butShowsRequesterPhoneAndDirectCallToOwner() {
        val finder = UserProfile(email = "finder@roomee.com", name = "Student A", phone = "9123456789", role = "Room Finder")
        val owner = UserProfile(email = "host@roomee.com", name = "Host Ramesh", phone = "9988776655", role = "Room Lister")
        val listing = PropertyListing(
            id = "p1",
            title = "VBU Single Bed Stay",
            locality = "VBU Road",
            rentPerMonth = 4000,
            roomType = "Single Bed",
            genderAllowed = "Boys",
            ownerName = "Host Ramesh",
            ownerPhone = "9988776655",
            ownerEmail = "host@roomee.com"
        )
        val callbackReq = VisitRequest(
            id = "cb_1",
            propertyId = "p1",
            propertyTitle = "VBU Single Bed Stay",
            locality = "VBU Road",
            bookingType = "Callback Request",
            date = "Dec 20, 2026",
            timeSlot = "Evening (4–8)",
            bookingCode = "RM-777CB",
            status = "Pending",
            requesterEmail = "finder@roomee.com",
            requesterName = "Student A",
            requesterPhone = "9123456789",
            ownerEmail = "host@roomee.com",
            createdAt = 500L
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(finder, owner),
            initialListings = listOf(listing),
            initialRequests = listOf(callbackReq)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_find", "finder@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                BookingsScreen(viewModel = vm)
            }
        }

        // Finder view: sees Callback Request, NEVER sees Call Applicant or owner's mobile number
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("VBU Single Bed Stay").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Callback Request").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("9988776655", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("booking_call_applicant_button").assertCountEquals(0)

        // Owner view: sees applicant mobile number directly & enabled Call Applicant button
        auth.setSession(AuthUserSession("u_host", "host@roomee.com", true))
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("booking_call_applicant_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("bookings_list").performTouchInput { swipeUp() }
        composeTestRule.onNodeWithTag("applicant_phone_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("9123456789").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booking_call_applicant_button").assertIsEnabled()
    }

    @Test
    fun chatSheet_sendsMessagesOnline_andPreservesDraftWhenOffline() = runTest(testDispatcher) {
        val finder = UserProfile(email = "finder@roomee.com", name = "Student", role = "Room Finder")
        val listing = PropertyListing(id = "p_chat", title = "VBU 1BHK", locality = "VBU Road", ownerName = "Amit", ownerEmail = "host@roomee.com")
        val repo = FakeRoomeeDataSource(initialUsers = listOf(finder), initialListings = listOf(listing))
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
        val network = FakeNetworkMonitor(true)
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = network)

        // Offline sendMessage callback returns false cleanly
        network.setOnline(false)
        var offlineResult = true
        vm.sendMessage("p_chat", "finder@roomee.com", "Hello?") { ok -> offlineResult = ok }
        assertFalse(offlineResult)
        assertTrue(repo.messagesState.value.isEmpty())

        // Online ChatSheet sends and renders message
        network.setOnline(true)
        composeTestRule.setContent {
            MyApplicationTheme {
                ChatSheet(
                    propertyId = "p_chat",
                    finderEmail = "finder@roomee.com",
                    chatTitle = "Amit",
                    propertySubtitle = "VBU 1BHK",
                    viewModel = vm,
                    onDismissRequest = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("chat_message_input").performTextInput("Is 1BHK free?")
        composeTestRule.onNodeWithTag("chat_send_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            repo.messagesState.value.size == 1
        }
        composeTestRule.onNodeWithText("Is 1BHK free?").assertIsDisplayed()
    }
}
