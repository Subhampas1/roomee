package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.AuthBottomSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.RoomeeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleSignInFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createApp(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `auth bottom sheet renders Continue with Google and completes profile prefill`() {
        val repo = FakeRoomeeDataSource()
        val auth = FakeAuthSessionProvider(null)
        val vm = RoomeeViewModel(
            application = createApp(),
            repository = repo,
            authProvider = auth,
            imageUploader = FakeImageUploader(),
            initialLoadingDelayMs = 0L,
            networkMonitor = FakeNetworkMonitor(true)
        )

        var completed = false
        composeTestRule.setContent {
            MyApplicationTheme {
                AuthBottomSheet(
                    viewModel = vm,
                    onDismissRequest = {},
                    onAuthComplete = { completed = true }
                )
            }
        }

        // Step 1 shows Google Sign-In CTA and email separator
        composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("or continue with email").assertIsDisplayed()

        // Simulate Google ID token verification completing
        var callbackInvoked = false
        vm.loginWithGoogleToken("fake-google-id-token") {
            callbackInvoked = true
        }
        composeTestRule.waitForIdle()

        assertTrue(callbackInvoked)
        assertEquals("googleuser@roomee.com", vm.currentUserEmail.value)
        assertEquals("Google User", vm.currentUserDisplayName.value)

        // Step 2 prefills Google display name and lets user enter phone & save
        composeTestRule.onNodeWithText("Complete Your Profile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_name_input").assertTextContains("Google User")
        composeTestRule.onNodeWithTag("profile_phone_input").performScrollTo().performTextInput("9876543210")
        composeTestRule.onNodeWithTag("save_profile_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(completed)
        assertEquals("Google User", vm.currentUserProfile.value?.name)
        assertEquals("9876543210", vm.currentUserProfile.value?.phone)

        // Sign out resets user email, displayName, and role cleanly
        vm.logout()
        composeTestRule.waitForIdle()
        assertNull(vm.currentUserEmail.value)
        assertNull(vm.currentUserDisplayName.value)
        assertNull(vm.userRole.value)
    }
}
