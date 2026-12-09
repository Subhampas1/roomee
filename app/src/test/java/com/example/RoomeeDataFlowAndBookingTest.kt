package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.mockListings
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeDataFlowAndBookingTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.pendingBookingsCount.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allUsers.collect {} }
    }

    @Test
    fun uiState_defaultFilterIncludesAllMockListingsIncludingAbove7000() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(initialListings = mockListings)
        val auth = FakeAuthSessionProvider()
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        val visible = vm.uiState.value
        assertEquals(mockListings.size, visible.size)
        assertTrue(visible.any { it.rentPerMonth >= 8000 })
    }

    @Test
    fun uiState_appliesGenderLocalityPriceAccommodationLandmarkAndSortFilters() = runTest(testDispatcher) {
        val listings = listOf(
            PropertyListing(
                id = "p1",
                title = "Matwari Boys PG",
                locality = "Matwari",
                rentPerMonth = 4500,
                roomType = "PG",
                genderAllowed = "Boys",
                lat = 23.9980,
                lng = 85.3580
            ),
            PropertyListing(
                id = "p2",
                title = "VBU Private Room",
                locality = "VBU Road",
                rentPerMonth = 6500,
                roomType = "Single Room",
                genderAllowed = "Boys",
                lat = 24.0110,
                lng = 85.3620
            ),
            PropertyListing(
                id = "p3",
                title = "Korrah Girls Hostel",
                locality = "Korrah Chowk",
                rentPerMonth = 3800,
                roomType = "Shared Room",
                genderAllowed = "Girls",
                lat = 23.9920,
                lng = 85.3700
            )
        )
        val repo = FakeRoomeeDataSource(initialListings = listings)
        val vm = RoomeeViewModel(app, repo, FakeAuthSessionProvider(), FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        vm.updateFilter { it.copy(gender = "Boys", sortOrder = "Price: High to Low") }
        assertEquals(listOf("p2", "p1"), vm.uiState.value.map { it.id })

        vm.updateFilter { it.copy(accommodationType = "Hostels & PGs") }
        assertEquals(listOf("p1"), vm.uiState.value.map { it.id })

        vm.clearFilters()
        assertEquals(3, vm.uiState.value.size)

        vm.updateFilter { it.copy(landmark = "VBU", maxDistanceKm = 1.0f) }
        assertEquals(listOf("p2"), vm.uiState.value.map { it.id })
    }

    @Test
    fun submitVisitRequest_bookRoomGeneratesCodeSnapshotsPricingAndPreventsDuplicates() = runTest(testDispatcher) {
        val finder = UserProfile(
            email = "student@roomee.com",
            name = "Aarav Kumar",
            phone = "9876543210",
            role = "Room Finder"
        )
        val prop = PropertyListing(
            id = "prop_1",
            title = "Scholar Residency",
            locality = "Matwari",
            rentPerMonth = 4200,
            deposit = 3000,
            roomsAvailable = 3,
            ownerEmail = "host@roomee.com",
            imageUrl = "https://example.com/room.jpg"
        )
        val repo = FakeRoomeeDataSource(initialListings = listOf(prop), initialUsers = listOf(finder))
        val auth = FakeAuthSessionProvider(AuthUserSession("uid_1", "STUDENT@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        var firstSuccess = false
        var createdRequest: VisitRequest? = null
        vm.submitVisitRequest(
            propertyId = "prop_1",
            propertyTitle = "Scholar Residency",
            date = "Dec 15, 2026",
            bookingType = "Book Room",
            roomsRequested = 2,
            stayDurationMonths = 11,
            notes = "Need top floor room"
        ) { ok, req ->
            firstSuccess = ok
            createdRequest = req
        }

        assertTrue(firstSuccess)
        assertNotNull(createdRequest)
        assertEquals("student@roomee.com", createdRequest?.requesterEmail)
        assertEquals("host@roomee.com", createdRequest?.ownerEmail)
        assertEquals(2, createdRequest?.roomsRequested)
        assertEquals(11, createdRequest?.stayDurationMonths)
        assertEquals(4200, createdRequest?.monthlyRent)
        assertEquals(3000, createdRequest?.securityDeposit)
        assertEquals("Matwari", createdRequest?.locality)
        assertTrue(createdRequest?.bookingCode?.startsWith("RM-") == true)
        assertEquals(1, vm.pendingBookingsCount.value)

        // Duplicate active Book Room request on same date should be blocked
        var duplicateSuccess = true
        var duplicateReq: VisitRequest? = createdRequest
        vm.submitVisitRequest(
            propertyId = "prop_1",
            propertyTitle = "Scholar Residency",
            date = "Dec 15, 2026",
            bookingType = "Book Room",
            roomsRequested = 1
        ) { ok, req ->
            duplicateSuccess = ok
            duplicateReq = req
        }

        assertFalse(duplicateSuccess)
        assertNull(duplicateReq)
        assertEquals(1, repo.requestsState.value.size)
    }

    @Test
    fun submitVisitRequest_rejectsInstantBookingWhenFullOrOverCapacity_butAllowsVisitSchedule() = runTest(testDispatcher) {
        val finder = UserProfile(email = "finder@roomee.com", name = "Finder", phone = "9999999999", role = "Room Finder")
        val fullProp = PropertyListing(id = "full_prop", title = "Full Hostel", locality = "Korrah", roomsAvailable = 0, ownerEmail = "host@roomee.com")
        val limitedProp = PropertyListing(id = "ltd_prop", title = "Limited PG", locality = "Matwari", roomsAvailable = 1, ownerEmail = "host@roomee.com")
        val repo = FakeRoomeeDataSource(initialListings = listOf(fullProp, limitedProp), initialUsers = listOf(finder))
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        var fullBookOk = true
        vm.submitVisitRequest(
            propertyId = "full_prop",
            propertyTitle = "Full Hostel",
            date = "Dec 20, 2026",
            bookingType = "Book Room",
            roomsRequested = 1
        ) { ok, _ -> fullBookOk = ok }
        assertFalse(fullBookOk)

        var overCapOk = true
        vm.submitVisitRequest(
            propertyId = "ltd_prop",
            propertyTitle = "Limited PG",
            date = "Dec 20, 2026",
            bookingType = "Book Room",
            roomsRequested = 2
        ) { ok, _ -> overCapOk = ok }
        assertFalse(overCapOk)

        // Schedule Visit is still allowed even when roomsAvailable == 0
        var visitOk = false
        vm.submitVisitRequest(
            propertyId = "full_prop",
            propertyTitle = "Full Hostel",
            date = "Dec 20, 2026",
            timeSlot = "12:00 PM",
            bookingType = "Schedule Visit"
        ) { ok, _ -> visitOk = ok }
        assertTrue(visitOk)
    }

    @Test
    fun hostAcceptanceDecrementsRoomsAvailable_andLogoutClearsSessionAndPendingCount() = runTest(testDispatcher) {
        val host = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val prop = PropertyListing(id = "p1", title = "Sunrise PG", locality = "Matwari", roomsAvailable = 3, ownerEmail = "host@roomee.com")
        val req = VisitRequest(
            id = "req_1",
            propertyId = "p1",
            propertyTitle = "Sunrise PG",
            bookingType = "Book Room",
            date = "Dec 18, 2026",
            roomsRequested = 2,
            status = "Pending",
            requesterEmail = "student@roomee.com",
            ownerEmail = "host@roomee.com",
            createdAt = 1000L
        )
        val repo = FakeRoomeeDataSource(
            initialListings = listOf(prop),
            initialRequests = listOf(req),
            initialUsers = listOf(host)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("host_uid", "host@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        assertEquals(1, vm.pendingBookingsCount.value)
        vm.updateVisitStatus("req_1", "Accepted", "Welcome!")

        assertEquals("Accepted", repo.requestsState.value.first().status)
        assertEquals("Welcome!", repo.requestsState.value.first().hostResponseNote)
        assertEquals(1, repo.listingsState.value.first().roomsAvailable)
        assertEquals(0, vm.pendingBookingsCount.value)

        // Accepting an already Accepted booking must NOT decrement again
        vm.updateVisitStatus("req_1", "Accepted", "Updated note")
        assertEquals(1, repo.listingsState.value.first().roomsAvailable)

        vm.logout()
        assertNull(vm.currentUserEmail.value)
        assertEquals(0, vm.pendingBookingsCount.value)
        assertTrue(vm.visitRequests.value.isEmpty())
    }

    @Test
    fun addListing_validatesInputsAndReportsSuccessOrFailureCorrectly() = runTest(testDispatcher) {
        val host = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val repo = FakeRoomeeDataSource(initialUsers = listOf(host))
        val auth = FakeAuthSessionProvider(AuthUserSession("host_uid", "HOST@roomee.com", true))
        val vm = RoomeeViewModel(
            app,
            repo,
            auth,
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true)
        )
        activateFlows(vm)
        val ctx: Context = app

        // Invalid rent <= 0 should invoke onComplete(false) and skip insert
        var invalidResult = true
        vm.addListing(
            PropertyListing(title = "Bad Rent", locality = "Matwari", rentPerMonth = 0),
            emptyList<Uri>(),
            ctx
        ) { ok -> invalidResult = ok }
        assertFalse(invalidResult)
        assertTrue(repo.insertedListings.isEmpty())

        // Repository error should invoke onComplete(false) so AddPropertyScreen does NOT navigate away
        repo.failNextInsertListing = IllegalStateException("Firestore unavailable")
        var failResult = true
        vm.addListing(
            PropertyListing(title = "Valid PG", locality = "Matwari", rentPerMonth = 4500, isVerified = true),
            emptyList<Uri>(),
            ctx
        ) { ok -> failResult = ok }
        assertFalse(failResult)

        // Valid listing should normalize ownerEmail and force isVerified = false for non-Admin
        var okResult = false
        vm.addListing(
            PropertyListing(title = "  Valid PG  ", locality = " Matwari ", rentPerMonth = 4500, isVerified = true),
            emptyList<Uri>(),
            ctx
        ) { ok -> okResult = ok }
        assertTrue(okResult)
        assertEquals(1, repo.listingsState.value.size)
        val saved = repo.listingsState.value.first()
        assertEquals("Valid PG", saved.title)
        assertEquals("host@roomee.com", saved.ownerEmail)
        assertFalse("Non-admin cannot self-verify listing", saved.isVerified)
    }
}
