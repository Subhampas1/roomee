@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeBookingSecurityTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allListingsRaw.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.currentUserProfile.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.visitRequests.collect {} }
    }

    @Test
    fun selfBookingPastDateNonexistentPropertyAndDuplicate_areBlocked() = runTest(testDispatcher) {
        val listing = PropertyListing(
            id = "prop_1",
            title = "Sunrise PG",
            locality = "Matwari",
            rentPerMonth = 5000,
            deposit = 3000,
            roomsAvailable = 1,
            ownerEmail = "host@roomee.com",
            ownerPhone = "9876543210",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister"),
                UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder")
            ),
            initialListings = listOf(listing)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_host", "host@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)
        advanceUntilIdle()

        // 1. Self-booking by property owner is blocked
        var ok = true
        vm.submitVisitRequest("prop_1", "Sunrise PG", "Dec 28, 2028", bookingType = "Book Room") { res, _ -> ok = res }
        advanceUntilIdle()
        assertFalse(ok)
        assertTrue(repo.requestsState.value.isEmpty())

        // Switch to Finder
        auth.setSession(AuthUserSession("u_finder", "finder@roomee.com", true))
        advanceUntilIdle()

        // 2. Past booking date is rejected
        var pastOk = true
        vm.submitVisitRequest("prop_1", "Sunrise PG", "Jan 10, 2020", bookingType = "Book Room") { res, _ -> pastOk = res }
        advanceUntilIdle()
        assertFalse(pastOk)

        // 3. Non-existent propertyId is rejected
        var ghostOk = true
        vm.submitVisitRequest("prop_ghost", "Ghost PG", "Dec 28, 2028", bookingType = "Book Room") { res, _ -> ghostOk = res }
        advanceUntilIdle()
        assertFalse(ghostOk)

        // 4. Over-capacity Book Room (2 > 1 available) is rejected
        var overCapOk = true
        vm.submitVisitRequest("prop_1", "Sunrise PG", "Dec 28, 2028", bookingType = "Book Room", roomsRequested = 2) { res, _ ->
            overCapOk = res
        }
        advanceUntilIdle()
        assertFalse(overCapOk)

        // 5. Valid Book Room snaps authoritative rent/owner from listing
        var validOk = false
        vm.submitVisitRequest(
            propertyId = "prop_1",
            propertyTitle = "Sunrise PG",
            date = "Dec 28, 2028",
            ownerEmail = "spoofed@attacker.com",
            bookingType = "Book Room",
            roomsRequested = 1
        ) { res, req ->
            validOk = res
            assertEquals("host@roomee.com", req?.ownerEmail)
            assertEquals(5000, req?.monthlyRent)
        }
        advanceUntilIdle()
        assertTrue(validOk)
        assertEquals(1, repo.requestsState.value.size)

        // 6. Duplicate active booking on same property/type/date is blocked
        var dupOk = true
        vm.submitVisitRequest("prop_1", "Sunrise PG", "Dec 28, 2028", bookingType = "Book Room") { res, _ -> dupOk = res }
        advanceUntilIdle()
        assertFalse(dupOk)
        assertEquals(1, repo.requestsState.value.size)
    }

    @Test
    fun bookingStateMachine_preventsReopeningCancelledOrRejectedAndEnforcesInventory() = runTest(testDispatcher) {
        val listing = PropertyListing(
            id = "prop_1",
            title = "Sunrise PG",
            locality = "Matwari",
            rentPerMonth = 5000,
            roomsAvailable = 2,
            ownerEmail = "host@roomee.com"
        )
        val reqCancelled = VisitRequest(
            id = "r_cancel",
            propertyId = "prop_1",
            propertyTitle = "Sunrise PG",
            bookingType = "Book Room",
            date = "Dec 28, 2028",
            roomsRequested = 1,
            status = "Cancelled",
            requesterEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com"
        )
        val reqPending = VisitRequest(
            id = "r_pend",
            propertyId = "prop_1",
            propertyTitle = "Sunrise PG",
            bookingType = "Book Room",
            date = "Dec 29, 2028",
            roomsRequested = 1,
            status = "Pending",
            requesterEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com"
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister"),
                UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder")
            ),
            initialListings = listOf(listing),
            initialRequests = listOf(reqCancelled, reqPending)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_host", "host@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)
        advanceUntilIdle()

        // Host CANNOT reopen a Cancelled booking back to Accepted
        vm.updateVisitStatus("r_cancel", "Accepted", "Trying to reopen")
        advanceUntilIdle()
        assertEquals("Cancelled", repo.requestsState.value.first { it.id == "r_cancel" }.status)
        assertEquals(2, repo.listingsState.value.first().roomsAvailable)

        // Host accepts Pending booking -> decrements roomsAvailable once
        vm.updateVisitStatus("r_pend", "Accepted", "Confirmed")
        advanceUntilIdle()
        assertEquals("Accepted", repo.requestsState.value.first { it.id == "r_pend" }.status)
        assertEquals(1, repo.listingsState.value.first().roomsAvailable)

        // Host editing hostResponseNote on already-Accepted booking must NOT double-decrement rooms
        vm.updateVisitStatus("r_pend", "Accepted", "Room 102 ready")
        advanceUntilIdle()
        assertEquals(1, repo.listingsState.value.first().roomsAvailable)
    }
}
