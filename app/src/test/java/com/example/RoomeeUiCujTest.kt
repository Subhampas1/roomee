@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.example

import android.app.Application
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserSession
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.RoomeeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeUiCujTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createApp(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun homeScreen_displaysHigherRentStayAndResetsEmptyFilterState() {
        val listing = PropertyListing(
            id = "p_flat",
            title = "Executive Student Flat",
            locality = "Matwari",
            rentPerMonth = 8000,
            deposit = 8000,
            roomType = "Private Flat",
            roomsAvailable = 2,
            genderAllowed = "Boys",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(initialListings = listOf(listing))
        val vm = RoomeeViewModel(createApp(), repo, FakeAuthSessionProvider(), FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeScreen(
                    viewModel = vm,
                    onPropertyClick = {},
                    onAddPropertyClick = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Executive Student Flat").assertIsDisplayed()

        // Filter to Girls -> empty state shown
        composeTestRule.onNodeWithText("Girls").performClick()
        composeTestRule.onNodeWithText("No matching stays found").assertIsDisplayed()

        // Reset All Filters brings listing back
        composeTestRule.onNodeWithText("Reset All Filters").performClick()
        composeTestRule.onNodeWithText("Executive Student Flat").assertIsDisplayed()
    }

    @Test
    fun propertyDetails_multiStepBookRoomFlow_createsBookingAndShowsBookingRef() {
        val finder = UserProfile(
            email = "finder@roomee.com",
            name = "Rohan Das",
            phone = "",
            role = "Room Finder"
        )
        val property = PropertyListing(
            id = "p_stay",
            title = "Annada Residency",
            locality = "Korrah Chowk",
            rentPerMonth = 4500,
            deposit = 3000,
            roomType = "Single Room",
            roomsAvailable = 2,
            genderAllowed = "Boys",
            ownerName = "Rajesh",
            ownerEmail = "host@roomee.com",
            isVerified = true
        )
        val repo = FakeRoomeeDataSource(initialListings = listOf(property), initialUsers = listOf(finder))
        val auth = FakeAuthSessionProvider(AuthUserSession("u1", "finder@roomee.com", true))
        val vm = RoomeeViewModel(createApp(), repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                PropertyDetailsScreen(
                    propertyId = "p_stay",
                    viewModel = vm,
                    onBack = {}
                )
            }
        }

        // Single CTA beforehand (no separate Visit button on bottom bar)
        composeTestRule.onAllNodesWithText("Visit").assertCountEquals(0)

        // Open BookingBottomSheet by tapping Book Room -> then show Book Room vs Schedule Visit options
        composeTestRule.onNodeWithTag("request_to_book_button").performClick()
        composeTestRule.onNodeWithText("Reserve Your Stay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booking_option_book_room").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booking_option_schedule_visit").assertIsDisplayed()

        // Review button is disabled until valid phone number is entered
        composeTestRule.onNodeWithTag("review_booking_button").performScrollTo().assertIsNotEnabled()
        composeTestRule.onNodeWithText("Your Contact Number *").performScrollTo().performTextReplacement("9876543210")
        composeTestRule.onNodeWithTag("review_booking_button").performScrollTo().assertIsEnabled().performClick()

        // Step 2: Review & Confirm -> submit reservation
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Review & Confirm").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Review & Confirm").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_booking_button").performScrollTo().performClick()

        // Step 3: Confirmation receipt with #RM- booking reference
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Reservation Request Sent!").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Reservation Request Sent!").assertIsDisplayed()

        assertEquals(1, repo.requestsState.value.size)
        val created = repo.requestsState.value.first()
        assertEquals("Book Room", created.bookingType)
        assertEquals("9876543210", created.requesterPhone)
        assertTrue(created.bookingCode.startsWith("RM-"))
    }

    @Test
    fun bookingsScreen_showsSignInGateWhenLoggedOut_andAllowsFinderToCancelPendingBooking() {
        val finder = UserProfile(email = "finder@roomee.com", name = "Finder", phone = "9876543210", role = "Room Finder")
        val pendingBooking = VisitRequest(
            id = "req_1",
            propertyId = "p1",
            propertyTitle = "Matwari Boys PG",
            locality = "Matwari",
            bookingType = "Book Room",
            date = "Dec 22, 2026",
            bookingCode = "RM-ABCDE",
            status = "Pending",
            requesterEmail = "finder@roomee.com",
            ownerEmail = "host@roomee.com",
            createdAt = 100L
        )
        val repo = FakeRoomeeDataSource(initialUsers = listOf(finder), initialRequests = listOf(pendingBooking))
        val auth = FakeAuthSessionProvider(null)
        val vm = RoomeeViewModel(createApp(), repo, auth, FakeImageUploader(), initialLoadingDelayMs = 0L, networkMonitor = FakeNetworkMonitor(true))

        composeTestRule.setContent {
            MyApplicationTheme {
                BookingsScreen(viewModel = vm)
            }
        }

        // Logged out sees Sign In gate
        composeTestRule.onNodeWithText("Your Booking Passes").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bookings_signin_button").assertIsDisplayed()

        // Sign in -> card & Cancel button appear
        auth.setSession(AuthUserSession("u1", "finder@roomee.com", true))
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Matwari Boys PG").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("#RM-ABCDE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()

        // Confirm cancellation dialog
        composeTestRule.onNodeWithText("Cancel Booking Request?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Yes, Cancel").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            repo.requestsState.value.first().status == "Cancelled"
        }
        assertEquals("Cancelled", repo.requestsState.value.first().status)
    }
}
