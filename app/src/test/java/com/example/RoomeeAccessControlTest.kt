package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.ChatMessage
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeAccessControlTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.allUsers.collect {} }
    }

    @Test
    fun visitRequestsAndUsersFlows_strictlyScopedByRole() = runTest(testDispatcher) {
        val finder = UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder")
        val host = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val admin = UserProfile(email = "subham@roomee.com", name = "Subham", role = "Admin")
        val other = UserProfile(email = "other@roomee.com", name = "Other", role = "Room Finder")

        val reqFinder = VisitRequest(id = "r1", propertyId = "p1", requesterEmail = "finder@roomee.com", ownerEmail = "host@roomee.com", createdAt = 3)
        val reqOtherToHost = VisitRequest(id = "r2", propertyId = "p1", requesterEmail = "other@roomee.com", ownerEmail = "host@roomee.com", createdAt = 2)
        val reqOtherToOther = VisitRequest(id = "r3", propertyId = "p2", requesterEmail = "other@roomee.com", ownerEmail = "someoneelse@roomee.com", createdAt = 1)

        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(finder, host, admin, other),
            initialRequests = listOf(reqFinder, reqOtherToHost, reqOtherToOther)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_f", "finder@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        // Room Finder: sees ONLY own requests, zero allUsers
        assertEquals(listOf("r1"), vm.visitRequests.value.map { it.id })
        assertTrue(vm.allUsers.value.isEmpty())

        // Room Lister: sees incoming for owned property + own sent, NEVER third-party r3
        auth.setSession(AuthUserSession("u_h", "host@roomee.com", true))
        assertEquals(setOf("r1", "r2"), vm.visitRequests.value.map { it.id }.toSet())
        assertTrue(vm.allUsers.value.isEmpty())

        // Admin: sees ALL requests and ALL users
        auth.setSession(AuthUserSession("u_a", "subham@roomee.com", true))
        assertEquals(setOf("r1", "r2", "r3"), vm.visitRequests.value.map { it.id }.toSet())
        assertEquals(4, vm.allUsers.value.size)
    }

    @Test
    fun roleEscalationAndCrossUserProfileEdits_areBlockedForNonAdmin() = runTest(testDispatcher) {
        val attacker = UserProfile(email = "attacker@roomee.com", name = "Attacker", role = "Room Finder")
        val victim = UserProfile(email = "victim@roomee.com", name = "Victim", role = "Room Finder")
        val repo = FakeRoomeeDataSource(initialUsers = listOf(attacker, victim))
        val auth = FakeAuthSessionProvider(AuthUserSession("u_att", "attacker@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        // Attempt privilege escalation via saveProfile -> sanitized back to Room Finder
        var savedOwn = false
        vm.saveProfile(attacker.copy(role = "Admin")) { savedOwn = it }
        assertTrue(savedOwn)
        assertEquals("Room Finder", repo.usersState.value.find { it.email == "attacker@roomee.com" }?.role)

        // Attempt Admin promotion via updateRole -> ignored
        vm.updateRole("Admin")
        assertEquals("Room Finder", vm.userRole.value)

        // Attempt editing another user's profile -> rejected
        var savedVictim = true
        vm.saveProfile(victim.copy(name = "Hacked")) { savedVictim = it }
        assertFalse(savedVictim)
        assertEquals("Victim", repo.usersState.value.find { it.email == "victim@roomee.com" }?.name)

        // Non-admin admin operations -> blocked
        vm.togglePropertyVerification("p1", true)
        vm.updateUserRole("victim@roomee.com", "Admin")
        vm.deleteUser("victim@roomee.com")
        vm.deleteVisitRequest("r1")
        vm.seedDefaultListings()
        assertTrue(repo.deletedUserEmails.isEmpty())
        assertTrue(repo.deletedRequestIds.isEmpty())
        assertTrue(repo.listingsState.value.isEmpty())
    }

    @Test
    fun listingAndBookingMutations_enforceOwnershipAndAdminRules() = runTest(testDispatcher) {
        val host = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val intruder = UserProfile(email = "intruder@roomee.com", name = "Intruder", role = "Room Lister")
        val finder = UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder")
        val admin = UserProfile(email = "subham@roomee.com", name = "Subham", role = "Admin")

        val listing = PropertyListing(
            id = "p_host",
            title = "Host Property",
            locality = "Matwari",
            rentPerMonth = 5000,
            ownerEmail = "host@roomee.com",
            isVerified = false
        )
        val booking = VisitRequest(
            id = "b1",
            propertyId = "p_host",
            propertyTitle = "Host Property",
            bookingType = "Book Room",
            date = "Dec 21, 2026",
            status = "Pending",
            requesterEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com"
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(host, intruder, finder, admin),
            initialListings = listOf(listing),
            initialRequests = listOf(booking)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_int", "intruder@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        // Intruder cannot delete, edit, or change booking status
        vm.deleteListing("p_host")
        vm.updateListing(listing.copy(title = "Hijacked", isVerified = true))
        vm.updateVisitStatus("b1", "Accepted")
        assertEquals(1, repo.listingsState.value.size)
        assertEquals("Host Property", repo.listingsState.value.first().title)
        assertEquals("Pending", repo.requestsState.value.first().status)

        // Owner CAN edit own listing, but isVerified remains controlled by Admin
        auth.setSession(AuthUserSession("u_host", "host@roomee.com", true))
        vm.updateListing(listing.copy(title = "Updated Host Property", isVerified = true))
        assertEquals("Updated Host Property", repo.listingsState.value.first().title)
        assertFalse(repo.listingsState.value.first().isVerified)

        // Finder cannot accept own booking, CAN cancel own booking
        auth.setSession(AuthUserSession("u_find", "finder@roomee.com", true))
        vm.updateVisitStatus("b1", "Accepted")
        assertEquals("Pending", repo.requestsState.value.first().status)
        vm.updateVisitStatus("b1", "Cancelled")
        assertEquals("Cancelled", repo.requestsState.value.first().status)

        // Admin CAN verify property and delete user/request/listing
        auth.setSession(AuthUserSession("u_adm", "subham@roomee.com", true))
        vm.togglePropertyVerification("p_host", true)
        assertTrue(repo.listingsState.value.first().isVerified)
        vm.deleteVisitRequest("b1")
        assertTrue(repo.requestsState.value.isEmpty())
    }

    @Test
    fun chatAccess_onlyFinderOwnerOrAdminCanReadOrSendMessages() = runTest(testDispatcher) {
        val finder = UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder")
        val host = UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister")
        val snooper = UserProfile(email = "snooper@roomee.com", name = "Snooper", role = "Room Finder")
        val prop = PropertyListing(id = "p_chat", title = "Chat PG", locality = "VBU Road", ownerEmail = "host@roomee.com")
        val msg = ChatMessage(
            id = "m1",
            propertyId = "p_chat",
            finderEmail = "finder@roomee.com",
            senderEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com",
            text = "Is room available?",
            timestamp = 100L
        )

        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(finder, host, snooper),
            initialListings = listOf(prop),
            initialMessages = listOf(msg)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_snoop", "snooper@roomee.com", true))
        val vm = RoomeeViewModel(
            app,
            repo,
            auth,
            FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true)
        )
        activateFlows(vm)

        // Snooper cannot read or send in finder <-> host thread
        assertTrue(vm.getChatMessages("p_chat", "finder@roomee.com").first().isEmpty())
        vm.sendMessage("p_chat", "finder@roomee.com", "Unauthorized message")
        assertEquals(1, repo.messagesState.value.size)

        // Host can read and reply
        auth.setSession(AuthUserSession("u_host", "host@roomee.com", true))
        assertEquals(1, vm.getChatMessages("p_chat", "finder@roomee.com").first().size)
        vm.sendMessage("p_chat", "finder@roomee.com", "Yes, 2 rooms left!")
        assertEquals(2, repo.messagesState.value.size)
        assertEquals("host@roomee.com", repo.messagesState.value.last().senderEmail)
    }
}
