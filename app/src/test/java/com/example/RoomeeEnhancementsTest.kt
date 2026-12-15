@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.effectiveDeposit
import com.example.data.isBhkRoomType
import com.example.ui.components.MapTileMath
import com.example.ui.screens.AddPropertyScreen
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InteractiveOnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.AppLanguages
import com.example.utils.JharkhandDistricts
import com.example.utils.LocationUtils
import com.example.utils.ProvideAppLocale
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
class RoomeeEnhancementsTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.preferredLanguage.collect {} }
    }

    @Test
    fun jharkhandDistricts_containsAll24DistrictsAndResolvesAliases() {
        assertEquals(24, JharkhandDistricts.all.size)
        assertEquals(24, JharkhandDistricts.names.distinct().size)

        val ranchiListing = PropertyListing(id = "r1", title = "Lalpur Stay", locality = "Lalpur, Ranchi")
        val jamshedpurListing = PropertyListing(id = "j1", title = "Bistupur PG", locality = "Bistupur")
        val hazaribaghListing = PropertyListing(id = "h1", title = "VBU Hostel", locality = "Matwari")

        assertEquals("Ranchi", JharkhandDistricts.resolveDistrict(ranchiListing))
        assertEquals("East Singhbhum", JharkhandDistricts.resolveDistrict(jamshedpurListing))
        assertEquals("Hazaribagh", JharkhandDistricts.resolveDistrict(hazaribaghListing))
        assertEquals("Lalpur, Ranchi", JharkhandDistricts.buildLocalityWithDistrict("Lalpur", "Ranchi"))
        assertEquals("Lalpur, Ranchi", JharkhandDistricts.buildLocalityWithDistrict("Lalpur, Ranchi", "Ranchi"))

        val uri = LocationUtils.buildMapsUri("Lalpur Stay", "Lalpur, Ranchi", 23.3441, 85.3096)
        assertTrue(uri.toString().startsWith("geo:23.3441,85.3096"))

        assertEquals("Ranchi", JharkhandDistricts.findDistrictByLocation(23.3441, 85.3096)?.name)
        assertEquals(null, JharkhandDistricts.findDistrictByLocation(37.422, -122.084))
    }

    @Test
    fun bhkOnlyDeposit_enforcedInHelpersAndViewModel() = runTest(testDispatcher) {
        assertFalse(isBhkRoomType("Single Bed"))
        assertFalse(isBhkRoomType("Double Bed"))
        assertTrue(isBhkRoomType("1BHK"))
        assertTrue(isBhkRoomType("2BHK"))
        assertTrue(isBhkRoomType("3BHK"))

        assertEquals(0, effectiveDeposit("Single Bed", 5000))
        assertEquals(0, effectiveDeposit("Double Bed", 3500))
        assertEquals(6000, effectiveDeposit("1BHK", 6000))

        val hostSession = AuthUserSession("host-uid", "host@roomee.com", isEmailVerified = true)
        val hostProfile = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val repo = FakeRoomeeDataSource(initialUsers = listOf(hostProfile))
        val vm = RoomeeViewModel(
            app,
            repo,
            FakeAuthSessionProvider(hostSession),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )
        activateFlows(vm)

        var singleAdded = false
        vm.addListing(
            PropertyListing(
                title = "Single Bed Test",
                locality = "Lalpur, Ranchi",
                rentPerMonth = 3500,
                deposit = 4000,
                roomType = "Single Bed",
                roomsAvailable = 2,
                ownerEmail = "host@roomee.com"
            ),
            emptyList(),
            app
        ) { singleAdded = it }
        assertTrue(singleAdded)
        assertEquals(0, repo.insertedListings.first().deposit)

        var bhkAdded = false
        vm.addListing(
            PropertyListing(
                title = "1BHK Test",
                locality = "Lalpur, Ranchi",
                rentPerMonth = 7500,
                deposit = 7500,
                roomType = "1BHK",
                roomsAvailable = 1,
                ownerEmail = "host@roomee.com"
            ),
            emptyList(),
            app
        ) { bhkAdded = it }
        assertTrue(bhkAdded)
        assertEquals(7500, repo.insertedListings.last().deposit)
    }

    @Test
    fun homeScreen_showsJharkhandDistrictSelectorNoAltTextAndMapIcon() = runTest(testDispatcher) {
        val listings = listOf(
            PropertyListing(
                id = "hzb_1",
                title = "Hazaribagh Student Room",
                locality = "Matwari, Hazaribagh",
                rentPerMonth = 3200,
                roomType = "Single Bed",
                roomsAvailable = 2,
                lat = 23.9935,
                lng = 85.3585
            ),
            PropertyListing(
                id = "rnc_1",
                title = "Ranchi Lalpur Flat",
                locality = "Lalpur, Ranchi",
                rentPerMonth = 7000,
                deposit = 7000,
                roomType = "1BHK",
                roomsAvailable = 1,
                lat = 23.3441,
                lng = 85.3096
            )
        )
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(initialListings = listings),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeScreen(
                    viewModel = vm,
                    onPropertyClick = {},
                    onAddPropertyClick = {},
                    onNavigateToNotifications = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Roomee").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Curated student stays & rooms").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("All Jharkhand").assertCountEquals(0)
        composeTestRule.onNodeWithTag("home_district_selector")
            .assertIsDisplayed()
            .assertTextContains("Hazaribagh")
        composeTestRule.onAllNodesWithTag("home_language_button").assertCountEquals(0)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Hazaribagh Student Room").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("home_listings_list")
            .performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.35f) }
        composeTestRule.onNodeWithTag("card_view_in_map_hzb_1").assertIsDisplayed()

        // Open compact district dialog: All Jharkhand must be absent, Use Current Location present
        composeTestRule.onNodeWithTag("home_district_selector").performClick()
        composeTestRule.onAllNodesWithTag("district_option_All").assertCountEquals(0)
        composeTestRule.onNodeWithTag("district_use_location_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("district_search_input").performTextInput("Ranchi")
        composeTestRule.onNodeWithTag("district_option_Ranchi").performClick()

        composeTestRule.onNodeWithTag("home_district_selector").assertTextContains("Ranchi")
        assertEquals("Ranchi", vm.selectedDistrict.value)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Ranchi Lalpur Flat").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Ranchi Lalpur Flat").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Hazaribagh Student Room").assertCountEquals(0)

        // Clearing other filters preserves the remembered city
        vm.clearFilters()
        assertEquals("Ranchi", vm.filterState.value.district)
    }

    @Test
    fun locationAutoDetection_selectsCityWhenPermittedAndPreservesManualChoice() = runTest(testDispatcher) {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val dhanbadLoc = android.location.Location(android.location.LocationManager.NETWORK_PROVIDER).apply {
            latitude = 23.7957
            longitude = 86.4304
            time = System.currentTimeMillis()
        }
        org.robolectric.Shadows.shadowOf(lm).setLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER, dhanbadLoc)

        val prefs = FakeUserPreferencesStore()
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs,
            ioDispatcher = testDispatcher
        )
        activateFlows(vm)

        // When no city has been saved yet and location permission is granted, auto-selects Dhanbad
        vm.autoSelectDistrictFromLocation(force = false)
        assertEquals("Dhanbad", vm.filterState.value.district)
        assertEquals("Dhanbad", prefs.selectedDistrict.value)

        // Manual choice to Bokaro is persisted and not overwritten by automatic non-forced detection
        vm.selectDistrict("Bokaro")
        assertEquals("Bokaro", vm.filterState.value.district)
        vm.autoSelectDistrictFromLocation(force = false)
        assertEquals("Bokaro", vm.filterState.value.district)
    }

    @Test
    fun addPropertyScreen_showsDepositOnlyForBhkRoomTypes() = runTest(testDispatcher) {
        val hostSession = AuthUserSession("host-uid", "host@roomee.com", isEmailVerified = true)
        val hostProfile = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(initialUsers = listOf(hostProfile)),
            FakeAuthSessionProvider(hostSession),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme {
                AddPropertyScreen(viewModel = vm, onBack = {})
            }
        }

        // Default roomType is Single Bed -> deposit input hidden
        composeTestRule.onNodeWithTag("add_property_district_field").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithTag("property_deposit_input").fetchSemanticsNodes().size)

        // Switch roomType to 1BHK -> deposit input appears
        composeTestRule.onNodeWithText("Single Bed").performScrollTo().performClick()
        composeTestRule.onNodeWithText("1BHK").performClick()
        composeTestRule.onNodeWithTag("property_deposit_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun propertyDetailsScreen_streamlinedWithMapIconAndRequestCta() = runTest(testDispatcher) {
        val singleBed = PropertyListing(
            id = "p_single",
            title = "Quiet Ranchi Room",
            locality = "Lalpur, Ranchi",
            rentPerMonth = 3800,
            deposit = 4000, // Even if legacy data had non-zero deposit, Single Bed hides it
            roomType = "Single Bed",
            roomsAvailable = 2,
            genderAllowed = "Boys",
            isVerified = true,
            ownerName = "Ravi",
            ownerEmail = "ravi@roomee.com",
            lat = 23.3441,
            lng = 85.3096
        )
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(initialListings = listOf(singleBed)),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme {
                PropertyDetailsScreen(
                    propertyId = "p_single",
                    viewModel = vm,
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("details_view_in_map_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("details_map_preview").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("details_request_call_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Request")

        // Extra verbose text and non-BHK deposit must not be rendered
        composeTestRule.onAllNodesWithText("Security Deposit").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Refundable Security Deposit").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Booking & Platform Fee").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Rent & Deposit Breakdown").assertCountEquals(0)
        composeTestRule.onAllNodesWithText(app.getString(R.string.host_privacy_note)).assertCountEquals(0)
    }

    @Test
    fun bookingsScreen_hostCallButtonUsesApplicantText() = runTest(testDispatcher) {
        val hostSession = AuthUserSession("host-uid", "host@roomee.com", isEmailVerified = true)
        val hostProfile = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val listing = PropertyListing(
            id = "p1",
            title = "Single Room in Dhanbad",
            locality = "Saraidhela, Dhanbad",
            rentPerMonth = 4000,
            deposit = 3000,
            roomType = "Single Bed",
            ownerEmail = "host@roomee.com"
        )
        val req = VisitRequest(
            id = "req_1",
            propertyId = "p1",
            propertyTitle = "Single Room in Dhanbad",
            date = "May 10, 2026",
            requesterEmail = "student@roomee.com",
            requesterName = "Aman",
            requesterPhone = "9876543210",
            ownerEmail = "host@roomee.com",
            bookingType = "Book Room",
            monthlyRent = 4000,
            securityDeposit = 0,
            status = "Pending",
            bookingCode = "RM-12345"
        )
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(
                initialListings = listOf(listing),
                initialRequests = listOf(req),
                initialUsers = listOf(hostProfile)
            ),
            FakeAuthSessionProvider(hostSession),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme {
                BookingsScreen(viewModel = vm)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithTag("booking_call_applicant_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("bookings_list").performTouchInput { swipeUp() }
        composeTestRule.onNodeWithTag("booking_call_applicant_button")
            .assertIsDisplayed()
            .assertTextContains("Applicant")
        composeTestRule.onAllNodesWithText("Deposit", substring = true).assertCountEquals(0)
    }

    @Test
    fun provideAppLocale_switchesToHindiWhilePreservingRoomeeAppName() {
        composeTestRule.setContent {
            ProvideAppLocale(preferredLanguage = AppLanguages.HINDI) {
                androidx.compose.foundation.layout.Column {
                    Text(stringResource(R.string.app_name))
                    Text(stringResource(R.string.nav_explore))
                    Text(stringResource(R.string.select_jharkhand_district))
                    Text(stringResource(R.string.request_call_cta))
                    Text(stringResource(R.string.call_applicant_cta))
                }
            }
        }

        composeTestRule.onNodeWithText("Roomee").assertIsDisplayed()
        composeTestRule.onNodeWithText("खोजें").assertIsDisplayed()
        composeTestRule.onNodeWithText("झारखंड का जिला चुनें").assertIsDisplayed()
        composeTestRule.onNodeWithText("अनुरोध").assertIsDisplayed()
        composeTestRule.onNodeWithText("आवेदक").assertIsDisplayed()
    }

    @Test
    fun profileScreen_changesLanguageToHindiWhileKeepingAppName() = runTest(testDispatcher) {
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore()
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme {
                ProfileScreen(
                    viewModel = vm,
                    onLogout = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("profile_language_row").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("language_option_Hindi").performClick()

        assertEquals(AppLanguages.HINDI, vm.preferredLanguage.value)
    }

    @Test
    fun mapTileMath_roundTripsCoordinatesAccurately() {
        val sampleLat = 23.9935
        val sampleLng = 85.3585
        val (tileX, tileY) = MapTileMath.latLngToWorldTile(sampleLat, sampleLng, zoom = 15)
        val (decodedLat, decodedLng) = MapTileMath.worldTileToLatLng(tileX, tileY, zoom = 15)

        assertEquals(sampleLat, decodedLat, 0.0001)
        assertEquals(sampleLng, decodedLng, 0.0001)
    }

    @Test
    fun addPropertyScreen_mapPinPickerTagsExactLocationAndSavesCoordinates() = runTest(testDispatcher) {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val ranchiPinLoc = android.location.Location(android.location.LocationManager.NETWORK_PROVIDER).apply {
            latitude = 23.3612
            longitude = 85.3245
            time = System.currentTimeMillis()
        }
        org.robolectric.Shadows.shadowOf(lm).setLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER, ranchiPinLoc)

        val hostSession = AuthUserSession("host-uid", "host@roomee.com", isEmailVerified = true)
        val hostProfile = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val repo = FakeRoomeeDataSource(initialUsers = listOf(hostProfile))
        val vm = RoomeeViewModel(
            app,
            repo,
            FakeAuthSessionProvider(hostSession),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = FakeUserPreferencesStore(),
            ioDispatcher = testDispatcher
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme {
                AddPropertyScreen(viewModel = vm, onBack = {})
            }
        }

        // Open interactive map pin picker dialog
        composeTestRule.onNodeWithTag("add_property_tag_map_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("location_map_picker_dialog").assertIsDisplayed()

        // Snap pin to current device location inside map picker and confirm
        composeTestRule.onNodeWithTag("map_picker_my_location_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("23.3612", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("confirm_pin_location_button").performClick()

        // Enter required listing fields and publish
        composeTestRule.onNodeWithText("Property Title *").performScrollTo().performTextInput("Lalpur Map Pinned Stay")
        composeTestRule.onNodeWithText(app.getString(R.string.locality_area_label)).performScrollTo().performTextInput("Lalpur")
        composeTestRule.onNodeWithText(app.getString(R.string.rent_per_month_label)).performScrollTo().performTextInput("5200")
        composeTestRule.onNodeWithText(app.getString(R.string.publish_listing_cta)).performScrollTo().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            repo.insertedListings.isNotEmpty()
        }
        val saved = repo.insertedListings.first()
        assertEquals(23.3612, saved.lat, 0.0001)
        assertEquals(85.3245, saved.lng, 0.0001)
        assertTrue(saved.locality.contains("Ranchi"))
    }

    @Test
    fun onboarding_storyFlowDisplaysQuotesBenefitsWithoutSelectionsAndCompletes() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesStore(initialOnboardingCompleted = false)
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs,
            ioDispatcher = testDispatcher
        )
        activateFlows(vm)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.hasCompletedOnboarding.collect {} }

        var finishedCalled = false
        composeTestRule.setContent {
            MyApplicationTheme {
                InteractiveOnboardingScreen(
                    viewModel = vm,
                    onFinishOnboarding = { finishedCalled = true }
                )
            }
        }

        // Slide 1: Quote, title, benefits, and no selection chips
        composeTestRule.onNodeWithTag("onboarding_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide1_quote)).assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide1_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide1_help1_title)).performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("onboarding_city_Ranchi").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("onboarding_use_location_button").assertCountEquals(0)
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()

        // Slide 2: Quote, title, benefits, and no room/budget selection chips
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText(app.getString(R.string.onboarding_slide2_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide2_quote)).assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide2_help1_title)).performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("onboarding_room_1BHK").assertCountEquals(0)
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()

        // Slide 3: Quote, benefits, no role selection, and Start Exploring completes onboarding
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText(app.getString(R.string.onboarding_slide3_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide3_quote)).assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide3_help2_title)).performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("onboarding_role_lister").assertCountEquals(0)
        composeTestRule.onNodeWithTag("onboarding_start_button").performClick()

        assertTrue(vm.hasCompletedOnboarding.value)
        assertTrue(prefs.hasCompletedOnboarding.value)
        assertTrue(finishedCalled)
    }

    @Test
    fun onboarding_skipMarksOnboardingComplete() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesStore(initialOnboardingCompleted = false)
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs,
            ioDispatcher = testDispatcher
        )
        activateFlows(vm)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.hasCompletedOnboarding.collect {} }

        var finishedCalled = false
        composeTestRule.setContent {
            MyApplicationTheme {
                InteractiveOnboardingScreen(
                    viewModel = vm,
                    onFinishOnboarding = { finishedCalled = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("onboarding_skip_button").performClick()
        assertTrue(finishedCalled)
        assertTrue(prefs.hasCompletedOnboarding.value)
    }

    @Test
    fun onboarding_darkThemeDisplaysVectorIllustrationsQuotesAndStepNavigation() = runTest(testDispatcher) {
        val prefs = FakeUserPreferencesStore(initialOnboardingCompleted = false)
        val vm = RoomeeViewModel(
            app,
            FakeRoomeeDataSource(),
            FakeAuthSessionProvider(),
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs,
            ioDispatcher = testDispatcher
        )
        activateFlows(vm)

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                InteractiveOnboardingScreen(
                    viewModel = vm,
                    onFinishOnboarding = {}
                )
            }
        }

        // Slide 1 illustration, quote, and step counter
        composeTestRule.onNodeWithContentDescription(app.getString(R.string.onboarding_slide1_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_step_counter, 1, 3))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()

        // Slide 2 illustration, badge, and step counter
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText(app.getString(R.string.onboarding_slide2_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription(app.getString(R.string.onboarding_slide2_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide2_badge))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()

        // Slide 3 illustration and Back button returns to Slide 2
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText(app.getString(R.string.onboarding_slide3_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription(app.getString(R.string.onboarding_slide3_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(app.getString(R.string.onboarding_slide3_badge))
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("onboarding_back_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText(app.getString(R.string.onboarding_slide2_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
}
