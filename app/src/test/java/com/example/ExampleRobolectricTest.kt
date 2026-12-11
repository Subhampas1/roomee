package com.example

import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Roomee", appName)
  }

  @Test
  fun `main activity launches and allows preview rendering`() {
    val flags = composeTestRule.activity.window.attributes.flags
    assertTrue((flags and WindowManager.LayoutParams.FLAG_SECURE) == 0)
    composeTestRule.onNodeWithText("Roomee").assertIsDisplayed()
  }

  @Test
  fun `main activity launches and transitions past splash to home`() {
    composeTestRule.mainClock.advanceTimeBy(1600L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Roomee").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_notifications_button").assertIsDisplayed()
  }
}
