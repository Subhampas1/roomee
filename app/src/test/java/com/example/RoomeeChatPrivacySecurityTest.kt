@file:OptIn(ExperimentalCoroutinesApi::class)
package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.ChatMessage
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class RoomeeChatPrivacySecurityTest {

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
    fun nonParticipantCannotReadOrInjectIntoAnotherUsersChatThread() = runTest(testDispatcher) {
        val prop = PropertyListing(id = "p_chat", title = "VBU PG", locality = "Matwari", ownerEmail = "host@roomee.com")
        val existingMsg = ChatMessage(
            id = "m1",
            propertyId = "p_chat",
            finderEmail = "finder@roomee.com",
            senderEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com",
            text = "Private finder question",
            timestamp = 1000L
        )
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = "finder@roomee.com", name = "Finder", role = "Room Finder"),
                UserProfile(email = "host@roomee.com", name = "Host", role = "Room Lister"),
                UserProfile(email = "attacker@roomee.com", name = "Attacker", role = "Room Lister")
            ),
            initialListings = listOf(prop),
            initialMessages = listOf(existingMsg)
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_att", "attacker@roomee.com", true))
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)
        advanceUntilIdle()

        // Attacker cannot read finder<->host conversation
        assertTrue(vm.getChatMessages("p_chat", "finder@roomee.com").first().isEmpty())

        // Attacker cannot inject messages into finder<->host conversation
        var sent = true
        vm.sendMessage("p_chat", "finder@roomee.com", "Send deposit to me!") { sent = it }
        advanceUntilIdle()
        assertFalse(sent)
        assertEquals(1, repo.messagesState.value.size)

        // Signed-out user cannot read or send messages
        vm.logout()
        advanceUntilIdle()
        assertTrue(vm.getChatMessages("p_chat", "finder@roomee.com").first().isEmpty())
        var unauthSent = true
        vm.sendMessage("p_chat", "finder@roomee.com", "Unauth") { unauthSent = it }
        assertFalse(unauthSent)

        // Normalized uppercase finder email resolves cleanly for genuine host
        auth.setSession(AuthUserSession("u_host", "HOST@roomee.com", true))
        advanceUntilIdle()
        val hostThread = vm.getChatMessages("p_chat", "FINDER@roomee.com").first()
        assertEquals(1, hostThread.size)

        var hostSent = false
        vm.sendMessage("p_chat", "FINDER@roomee.com", "Welcome!") { hostSent = it }
        advanceUntilIdle()
        assertTrue(hostSent)
        assertEquals(2, repo.messagesState.value.size)
        assertEquals("finder@roomee.com", repo.messagesState.value.last().finderEmail)
        assertEquals("host@roomee.com", repo.messagesState.value.last().ownerEmail)
    }
}
