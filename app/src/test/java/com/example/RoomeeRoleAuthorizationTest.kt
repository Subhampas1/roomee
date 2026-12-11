@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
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
class RoomeeRoleAuthorizationTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.currentUserProfile.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allListingsRaw.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allUsers.collect {} }
    }

    @Test
    fun hardcodedEmailWithFinderRole_cannotBypassAdminChecks() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "subham@roomee.com", name = "Subham", role = "Room Finder"),
                UserProfile(email = "victim@roomee.com", name = "Victim", role = "Room Finder")
            ),
            initialListings = listOf(
                PropertyListing(id = "p1", title = "PG", locality = "Matwari", ownerEmail = "host@roomee.com", isVerified = false)
            )
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_sub", "subham@roomee.com", isEmailVerified = true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)
        advanceUntilIdle()

        // subham@roomee.com is Room Finder in DB -> must NOT get Admin powers
        vm.updateRole("Admin")
        assertEquals("Room Finder", vm.userRole.value)

        vm.togglePropertyVerification("p1", true)
        assertFalse(repo.listingsState.value.first().isVerified)

        vm.updateUserRole("victim@roomee.com", "Admin")
        assertEquals("Room Finder", repo.usersState.value.first { it.email == "victim@roomee.com" }.role)

        var annPublished = true
        vm.publishAnnouncement("Fake", "Should fail") { annPublished = it }
        assertFalse(annPublished)
        assertTrue(repo.announcementsState.value.isEmpty())

        assertTrue(vm.allUsers.value.isEmpty())
    }

    @Test
    fun listerCannotModifyAnotherHostsPropertyOrSelfElevate() = runTest(testDispatcher) {
        val hostA = UserProfile(email = "hosta@roomee.com", name = "Host A", role = "Room Lister")
        val hostB = UserProfile(email = "hostb@roomee.com", name = "Host B", role = "Room Lister")
        val listingA = PropertyListing(
            id = "prop_a",
            title = "Host A PG",
            locality = "Korrah",
            rentPerMonth = 4500,
            ownerEmail = "hosta@roomee.com",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(hostA, hostB),
            initialListings = listOf(listingA)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_b", "hostb@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)
        advanceUntilIdle()

        // Host B cannot edit or delete Host A's listing
        vm.updateListing(listingA.copy(title = "Hijacked", ownerEmail = "hostb@roomee.com"))
        vm.deleteListing("prop_a")
        assertEquals("Host A PG", repo.listingsState.value.first().title)
        assertEquals("hosta@roomee.com", repo.listingsState.value.first().ownerEmail)
        assertTrue(repo.deletedListingIds.isEmpty())

        // Host B cannot elevate themselves to Admin via updateUserProfile or saveProfile
        vm.updateUserProfile(hostB.copy(role = "Admin"))
        val updatedRole = repo.usersState.value.first { it.email == "hostb@roomee.com" }.role
        assertFalse(updatedRole.equals("Admin", ignoreCase = true))
        assertEquals("Room Finder", updatedRole)

        // Guest (signed out) cannot create or verify listings
        vm.logout()
        advanceUntilIdle()
        var added = true
        vm.addListing(PropertyListing(title = "Guest PG", locality = "Matwari", rentPerMonth = 3000), emptyList(), app) {
            added = it
        }
        assertFalse(added)
        assertEquals(1, repo.listingsState.value.size)
    }
}
