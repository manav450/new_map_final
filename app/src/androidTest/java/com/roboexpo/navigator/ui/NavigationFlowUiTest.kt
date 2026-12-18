package com.roboexpo.navigator.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roboexpo.navigator.MainActivity
import com.roboexpo.navigator.R
import com.roboexpo.navigator.data.settings.SharedPreferencesSettingsRepository
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationFlowUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun resetSettings() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        targetContext
            .getSharedPreferences(SharedPreferencesSettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) { clear() }
    }

    @Test
    fun launchScreenTransitionsToDishaSetuHome() {
        val context = composeRule.activity
        val appName = context.getString(R.string.app_name)
        val tagline = context.getString(R.string.brand_tagline)
        val chooseManually = context.getString(R.string.choose_manually)

        composeRule.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(chooseManually).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(appName).assertIsDisplayed()
        composeRule.onNodeWithText(tagline).assertIsDisplayed()
    }

    @Test
    fun manualStartChooseDestinationOpensRoutePreviewAndMapWithoutCamera() {
        val context = composeRule.activity
        val chooseManually = context.getString(R.string.choose_manually)
        val searchLocations = context.getString(R.string.search_locations)
        val chooseDestination = context.getString(R.string.choose_destination)
        val searchDestinations = context.getString(R.string.search_destinations)
        val routePreview = context.getString(R.string.route_preview)
        val startNavigation = context.getString(R.string.start_navigation)
        val recenter = context.getString(R.string.recenter_map)
        val allSteps = context.getString(R.string.show_route_steps)
        val hideSteps = context.getString(R.string.hide_route_steps)

        composeRule.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(chooseManually).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(chooseManually).performClick()
        composeRule.onNodeWithText(searchLocations).performTextInput("Main Entrance")
        composeRule.onNodeWithText("Main Entrance (arch)").performClick()

        composeRule.onNodeWithText(
            context.getString(R.string.current_location, "Main Entrance (arch)"),
        ).assertIsDisplayed()

        composeRule.onNodeWithText(chooseDestination).performClick()
        composeRule.onNodeWithText(searchDestinations).performTextInput("Stall-04")
        composeRule.onAllNodesWithText("Stall-04").get(1).performClick()

        composeRule.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(routePreview).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(routePreview).assertIsDisplayed()
        composeRule.onNodeWithText(startNavigation).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(recenter).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(recenter).assertIsDisplayed()
        composeRule.onNodeWithText(allSteps).performClick()
        composeRule.onNodeWithText(context.getString(R.string.step_number, 1)).assertIsDisplayed()
        composeRule.onNodeWithText(hideSteps).performClick()

        val showDebugNodes = context.getString(R.string.show_debug_nodes)
        assertTrue(composeRule.onAllNodesWithText(showDebugNodes).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun developerDiagnosticsAreInsideSettingsRatherThanVisitorHome() {
        val context = composeRule.activity
        val chooseManually = context.getString(R.string.choose_manually)
        val settingsTitle = context.getString(R.string.settings_title)
        val mapDataStatus = context.getString(R.string.home_graph_action)
        val graphReady = context.getString(R.string.graph_ready)

        composeRule.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(chooseManually).fetchSemanticsNodes().isNotEmpty()
        }

        assertTrue(composeRule.onAllNodesWithText(mapDataStatus).fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithContentDescription(settingsTitle).performClick()
        composeRule.onNodeWithText(settingsTitle).assertIsDisplayed()
        composeRule.onNodeWithText(mapDataStatus).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(graphReady).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(graphReady).assertIsDisplayed()
    }

    private companion object {
        const val LOAD_TIMEOUT_MS = 10_000L
    }
}
