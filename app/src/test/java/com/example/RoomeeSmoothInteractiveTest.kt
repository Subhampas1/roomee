@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasTestTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.ThemePreference
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
class RoomeeSmoothInteractiveTest {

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

    private fun buildListings(count: Int): List<PropertyListing> {
        return (1..count).map { idx ->
            PropertyListing(
                id = "prop_$idx",
                title = "Roomee Stay $idx",
                locality = if (idx % 2 == 0) "Matwari" else "VBU Road",
                rentPerMonth = 3000 + idx * 250,
                deposit = 3000,
                roomType = "Single Room",
                roomsAvailable = 2,
                genderAllowed = "Boys",
                amenities = "Wi-Fi,RO Water",
                ownerEmail = "host@roomee.com",
                isVerified = idx % 2 == 1
            )
        }
    }

    @Test
    fun viewModel_lazyPaginationPreferencesAndRealRefreshWorkCorrectly() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(initialListings = buildListings(15))
        val prefs = FakeUserPreferencesStore()
        val vm = RoomeeViewModel(
            application = app,
            repository = repo,
            authProvider = FakeAuthSessionProvider(),
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs
        )

        assertEquals(RoomeeViewModel.DEFAULT_PAGE_SIZE, vm.listingsPageLimit.value)
        vm.loadMoreListings(totalAvailable = 15)
        advanceUntilIdle()
        assertEquals(12, vm.listingsPageLimit.value)

        vm.loadMoreListings(totalAvailable = 15)
        advanceUntilIdle()
        assertEquals(15, vm.listingsPageLimit.value)

        // Filter update resets page size back to first batch
        vm.updateFilter { it.copy(gender = "Boys") }
        assertEquals(RoomeeViewModel.DEFAULT_PAGE_SIZE, vm.listingsPageLimit.value)

        // Favorites & Theme preferences update reactively
        vm.toggleFavorite("prop_1")
        vm.setThemePreference(ThemePreference.DARK)
        assertEquals(setOf("prop_1"), vm.favoritePropertyIds.value)
        assertEquals(ThemePreference.DARK, vm.themePreference.value)

        // Pull-to-refresh delegates to repository when online and clears isRefreshing
        vm.refreshListings()
        advanceUntilIdle()
        assertEquals(1, repo.refreshCallCount)
        assertFalse(vm.isRefreshing.value)

        // Offline refresh must not leave isRefreshing stuck true
        val offlineMonitor = FakeNetworkMonitor(false)
        val offlineVm = RoomeeViewModel(
            application = app,
            repository = repo,
            authProvider = FakeAuthSessionProvider(),
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = offlineMonitor,
            preferencesStore = prefs
        )
        offlineVm.refreshListings()
        advanceUntilIdle()
        assertFalse(offlineVm.isRefreshing.value)
        assertEquals(1, repo.refreshCallCount)
    }

    @Test
    fun homeScreen_paginatesLargeFeedsAndFiltersSavedShortlist() {
        val repo = FakeRoomeeDataSource(initialListings = buildListings(10))
        val prefs = FakeUserPreferencesStore()
        val vm = RoomeeViewModel(
            application = app,
            repository = repo,
            authProvider = FakeAuthSessionProvider(),
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeScreen(
                    viewModel = vm,
                    onPropertyClick = {},
                    onAddPropertyClick = {}
                )
            }
        }

        // First page shows 6 items; Stay 8 should not be loaded yet before scrolling to footer
        composeTestRule.onNodeWithText("Roomee Stay 1").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Roomee Stay 8").assertCountEquals(0)

        // Scroll to bottom of first page -> lazy loading automatically appends remaining 4 stays
        composeTestRule.onNodeWithTag("home_listings_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("Roomee Stay 6"))
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            vm.listingsPageLimit.value == 10
        }
        composeTestRule.onNodeWithTag("home_listings_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("Roomee Stay 8"))
        composeTestRule.onNodeWithText("Roomee Stay 8").assertIsDisplayed()

        // Scroll back to top and favorite Roomee Stay 1
        composeTestRule.onNodeWithTag("home_scroll_to_top_fab").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("favorite_button_prop_1").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("favorite_button_prop_1").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onNodeWithTag("home_quick_filters_row")
                .performScrollToNode(hasTestTag("chip_saved_stays"))
            composeTestRule.onAllNodesWithText("Saved (1)").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("chip_saved_stays").performClick()

        composeTestRule.onNodeWithText("Roomee Stay 1").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Roomee Stay 2").assertCountEquals(0)
    }

    @Test
    fun propertyDetails_displaysLandmarkDistancesAndTogglesFavorite() {
        val prop = PropertyListing(
            id = "p_zoom",
            title = "VBU Scholar Residency",
            locality = "VBU Road",
            rentPerMonth = 4800,
            deposit = 3500,
            roomsAvailable = 2,
            genderAllowed = "Boys",
            lat = 24.0110,
            lng = 85.3620,
            imageUrl = "https://example.com/a.jpg",
            imageUrls = "https://example.com/a.jpg,https://example.com/b.jpg",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(initialListings = listOf(prop))
        val prefs = FakeUserPreferencesStore()
        val vm = RoomeeViewModel(
            application = app,
            repository = repo,
            authProvider = FakeAuthSessionProvider(),
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                PropertyDetailsScreen(
                    propertyId = "p_zoom",
                    viewModel = vm,
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText("VBU • 0.0 km").assertIsDisplayed()
        composeTestRule.onNodeWithTag("details_favorite_button").performClick()
        assertTrue("p_zoom" in vm.favoritePropertyIds.value)
    }

    @Test
    fun bookingsScreen_filtersByLiveSearchQuery() {
        val finder = UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder")
        val req1 = VisitRequest(
            id = "b1",
            propertyId = "p1",
            propertyTitle = "Alpha Student PG",
            locality = "Matwari",
            bookingType = "Book Room",
            date = "Dec 20, 2026",
            bookingCode = "RM-111AA",
            status = "Pending",
            requesterEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com",
            createdAt = 200L
        )
        val req2 = VisitRequest(
            id = "b2",
            propertyId = "p2",
            propertyTitle = "Beta Girls Hostel",
            locality = "Korrah Chowk",
            bookingType = "Schedule Visit",
            date = "Dec 22, 2026",
            bookingCode = "RM-999ZZ",
            status = "Accepted",
            requesterEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com",
            createdAt = 100L
        )
        val repo = FakeRoomeeDataSource(initialUsers = listOf(finder), initialRequests = listOf(req1, req2))
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
        val vm = RoomeeViewModel(
            application = app,
            repository = repo,
            authProvider = auth,
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                BookingsScreen(viewModel = vm)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Alpha Student PG").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("bookings_search_toggle").performClick()
        composeTestRule.onNodeWithTag("bookings_search_input").performTextInput("RM-999ZZ")
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Beta Girls Hostel").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Beta Girls Hostel").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Alpha Student PG").assertCountEquals(0)
    }
}
