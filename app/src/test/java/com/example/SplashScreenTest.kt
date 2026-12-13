package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.ui.screens.RoomeeSplashScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SplashScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `splash screen renders logo and brand then invokes completion callback`() {
        composeTestRule.mainClock.autoAdvance = false
        var finished = false

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeSplashScreen(
                    onSplashFinished = { finished = true },
                    displayDurationMs = 1100L
                )
            }
        }

        // Visible immediately on the first frame without waiting for a fade-in delay
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("roomee_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Roomee app logo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roomee").assertIsDisplayed()
        composeTestRule.onNodeWithText("Curated student stays & rooms").assertIsDisplayed()
        assertFalse(finished)

        // Advance past displayDurationMs (1100ms) + fade-out (180ms)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(1400L)
        composeTestRule.waitForIdle()
        assertTrue(finished)
    }
}
