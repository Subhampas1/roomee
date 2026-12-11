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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeAuthenticationSecurityTest {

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.notifications.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.visitRequests.collect {} }
    }

    @Test
    fun unverifiedEmailAndLegacyAdminEmail_areRejectedOnLoginAndRegistration() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(UserProfile(email = "subham@roomee.com", name = "Subham", role = "Admin"))
        )
        val auth = FakeAuthSessionProvider().apply { verifiedOnAuth = false }
        val vm = RoomeeViewModel(app, repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        // Unverified login for standard user AND legacy hardcoded admin email must both fail closed
        var done1 = false
        vm.loginWithEmail("finder@roomee.com", "Secret123!", app) { done1 = true }
        advanceUntilIdle()
        assertTrue(done1)
        assertNull(vm.currentUserEmail.value)
        assertNull(vm.userRole.value)

        var done2 = false
        vm.loginWithEmail("subham@roomee.com", "Secret123!", app) { done2 = true }
        advanceUntilIdle()
        assertTrue(done2)
        assertNull(vm.currentUserEmail.value)
        assertNull(vm.userRole.value)

        // Registration must sign out immediately until email verification link is clicked
        var regDone = false
        vm.registerWithEmail("NEWUSER@roomee.com", "Secret123!", app) { regDone = true }
        advanceUntilIdle()
        assertTrue(regDone)
        assertNull(vm.currentUserEmail.value)
        assertNull(auth.currentVerifiedUser())
    }

    @Test
    fun unverifiedGoogleSignInSession_isRejectedAndSignedOut() = runTest(testDispatcher) {
        val repo = FakeRoomeeDataSource()
        val unverifiedGoogleProvider = object : com.example.data.AuthSessionProvider by FakeAuthSessionProvider() {
            override fun signInWithGoogleToken(
                idToken: String,
                onSuccess: (AuthUserSession) -> Unit,
                onFailure: (Exception) -> Unit
            ) {
                onSuccess(AuthUserSession("g_unver", "spoof@roomee.com", isEmailVerified = false, displayName = "Spoof"))
            }
        }
        val vm = RoomeeViewModel(app, repo, unverifiedGoogleProvider, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))
        activateFlows(vm)

        var done = false
        vm.loginWithGoogleToken("fake_token") { done = true }
        advanceUntilIdle()
        assertTrue(done)
        assertNull(vm.currentUserEmail.value)
        assertNull(vm.currentUserDisplayName.value)
    }

    @Test
    fun logoutAndAccountSwitch_purgeSessionTokensNotificationsAndPrivilegedState() = runTest(testDispatcher) {
        val adminEmail = "admin@roomee.com"
        val userEmail = "finder@roomee.com"
        val repo = FakeRoomeeDataSource(
            initialUsers = listOf(
                UserProfile(email = adminEmail, name = "Admin", role = "Admin", fcmToken = "tok_admin_secret"),
                UserProfile(email = userEmail, name = "Finder", role = "Room Finder", fcmToken = "tok_finder")
            ),
            initialListings = listOf(PropertyListing(id = "p1", title = "Stay", locality = "Matwari", ownerEmail = "host@roomee.com"))
        )
        val auth = FakeAuthSessionProvider(AuthUserSession("u_adm", adminEmail, true))
        val prefs = FakeUserPreferencesStore().apply {
            setFcmToken("tok_admin_secret")
            saveNotificationsJson("[{\"id\":\"n1\",\"title\":\"Secret Admin\",\"message\":\"Private\"}]")
            markNotificationRead("n1")
        }
        val vm = RoomeeViewModel(
            app, repo, auth, FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true),
            preferencesStore = prefs
        )
        activateFlows(vm)
        advanceUntilIdle()

        assertEquals("Admin", vm.userRole.value)
        assertEquals("tok_admin_secret", prefs.fcmToken.value)

        // Logout clears session, role, FCM token locally & remotely, and stored notifications
        vm.logout()
        advanceUntilIdle()
        assertNull(vm.currentUserEmail.value)
        assertNull(vm.userRole.value)
        assertEquals("", prefs.fcmToken.value)
        assertEquals("", prefs.storedNotificationsJson.value)
        assertTrue(prefs.readNotificationIds.value.isEmpty())
        assertEquals("", repo.usersState.value.first { it.email == adminEmail }.fcmToken)

        // Switching to a standard user does not retain previous Admin privileges
        auth.setSession(AuthUserSession("u_find", userEmail, true))
        advanceUntilIdle()
        assertEquals(userEmail, vm.currentUserEmail.value)
        assertEquals("Room Finder", vm.userRole.value)
        assertTrue(vm.allUsers.value.isEmpty())
        assertFalse(repo.usersState.value.first { it.email == userEmail }.role == "Admin")
    }
}
