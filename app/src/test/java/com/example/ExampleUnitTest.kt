package com.example

import com.example.data.ChatMessage
import com.example.data.FilterState
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.mockListings
import com.example.utils.LocationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun locationUtils_sameCoordinatesReturnZeroDistance() {
        val dist = LocationUtils.calculateDistance(23.9935, 85.3585, 23.9935, 85.3585)
        assertEquals(0.0, dist, 0.0001)
    }

    @Test
    fun locationUtils_hazaribaghLandmarksDistanceIsSymmetricAndRealistic() {
        val vbuLat = 24.0110
        val vbuLng = 85.3620
        val stColumbasLat = 23.9985
        val stColumbasLng = 85.3582

        val d1 = LocationUtils.calculateDistance(vbuLat, vbuLng, stColumbasLat, stColumbasLng)
        val d2 = LocationUtils.calculateDistance(stColumbasLat, stColumbasLng, vbuLat, vbuLng)

        assertEquals(d1, d2, 0.00001)
        assertTrue("Expected distance ~1.4 km, got $d1", d1 in 1.0..2.0)
    }

    @Test
    fun filterState_defaultsAllowAllSeedListings() {
        val defaults = FilterState()
        assertEquals(0f, defaults.minPrice)
        assertEquals(25000f, defaults.maxPrice)
        assertEquals("All", defaults.gender)
        assertEquals("All", defaults.locality)
        assertEquals("All", defaults.accommodationType)

        assertTrue(
            "All seed listings should fall within default price range",
            mockListings.all { it.rentPerMonth in defaults.minPrice.toInt()..defaults.maxPrice.toInt() }
        )
    }

    @Test
    fun models_haveSafeNonNullDefaults() {
        val listing = PropertyListing()
        val request = VisitRequest()
        val profile = UserProfile()
        val message = ChatMessage()

        assertEquals(1, listing.roomsAvailable)
        assertEquals(false, listing.isVerified)
        assertEquals("Schedule Visit", request.bookingType)
        assertEquals("Pending", request.status)
        assertEquals(1, request.roomsRequested)
        assertEquals("", profile.email)
        assertEquals(0L, message.timestamp)
    }
}
