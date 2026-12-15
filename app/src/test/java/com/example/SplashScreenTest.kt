package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
                    displayDurationMs = 900L,
                    isReadyToDismiss = true
                )
            }
        }

        // Visible immediately on the first frame without waiting for a fade-in delay
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("roomee_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_loading_line").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Roomee app logo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roomee").assertIsDisplayed()
        composeTestRule.onNodeWithText("Curated student stays & rooms").assertIsDisplayed()
        assertFalse(finished)

        // Advance past displayDurationMs (900ms) + progress finish (140ms)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(1300L)
        composeTestRule.waitForIdle()
        assertTrue(finished)
    }

    @Test
    fun `splash screen stays single and continuous until data loading is ready`() {
        composeTestRule.mainClock.autoAdvance = false
        var isReady by mutableStateOf(false)
        var finished = false

        composeTestRule.setContent {
            MyApplicationTheme {
                RoomeeSplashScreen(
                    onSplashFinished = { finished = true },
                    displayDurationMs = 500L,
                    isReadyToDismiss = isReady
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(1200L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("roomee_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_loading_line").assertIsDisplayed()
        assertFalse(finished)

        isReady = true
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        assertTrue(finished)
    }
}
