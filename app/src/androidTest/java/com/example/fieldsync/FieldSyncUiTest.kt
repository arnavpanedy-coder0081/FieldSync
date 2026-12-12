package com.example.fieldsync

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldSyncUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainNavigationAndSurveyValidationWorkflow() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Assigned Field Surveys").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("Surveys").performClick()
        composeTestRule.onNodeWithText("Field Surveys").assertIsDisplayed()

        composeTestRule.onNodeWithText("Crop health check").performClick()
        composeTestRule.onNodeWithText("1. Plot Identification").assertIsDisplayed()
        composeTestRule.onNodeWithText("Next Section").performClick()
        composeTestRule.onAllNodesWithText("Required: Plot Name or Code").onFirst().assertIsDisplayed()

        composeTestRule.onNodeWithText("Save Draft").performClick()
        composeTestRule.onNodeWithText("Drafts").performClick()
        composeTestRule.onNodeWithText("Crop health check").assertIsDisplayed()
    }
}
