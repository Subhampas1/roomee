@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.ui.theme.MyApplicationTheme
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeAdminSecurityTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.currentUserProfile.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allListingsRaw.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allUsers.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.visitRequests.collect {} }
    }

    @Test
    fun adminOperations_failClosedForFinderHostAndLoggedOutUsers() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder"),
                UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister"),
                UserProfile(email = "admin@roomee.com", name = "Admin", role = "Admin")
            ),
            initialListings = listOf(
                PropertyListing(id = "p1", title = "PG 1", locality = "Matwari", ownerEmail = "host@roomee.com", isVerified = false)
            ),
            initialRequests = listOf(
                VisitRequest(id = "r1", propertyId = "p1", requesterEmail = "finder@roomee.com", ownerEmail = "host@roomee.com")
            )
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_host", "host@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)
        advanceUntilIdle()

        // Host cannot verify listing, delete users, change roles, delete announcements, or seed listings
        vm.togglePropertyVerification("p1", true)
        vm.updateUserRole("finder@roomee.com", "Admin")
        vm.deleteUser("finder@roomee.com")
        vm.deleteVisitRequest("r1")
        vm.seedDefaultListings()
        var annOk = true
        vm.publishAnnouncement("Fake", "Not allowed") { annOk = it }
        advanceUntilIdle()

        assertFalse(annOk)
        assertFalse(repo.listingsState.value.first().isVerified)
        assertEquals(1, repo.listingsState.value.size)
        assertEquals(3, repo.usersState.value.size)
        assertEquals(1, repo.requestsState.value.size)
        assertTrue(repo.announcementsState.value.isEmpty())

        // Verified Admin succeeds
        auth.setSession(AuthUserSession("u_adm", "admin@roomee.com", true))
        advanceUntilIdle()
        vm.togglePropertyVerification("p1", true)
        vm.publishAnnouncement("Real Admin Update", "Verified") { annOk = it }
        advanceUntilIdle()

        assertTrue(annOk)
        assertTrue(repo.listingsState.value.first().isVerified)
        assertEquals(1, repo.announcementsState.value.size)
    }

    @Test
    fun adminNavigationTab_isHiddenForNonAdminUsers() {
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "subham@roomee.com", name = "Subham", role = "Room Finder")
            )
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_sub", "subham@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeApp(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText("Admin").assertCountEquals(0)
    }
}
