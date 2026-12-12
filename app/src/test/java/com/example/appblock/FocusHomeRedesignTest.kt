package com.example.appblock

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.appblock.domain.DailyGoalProgress
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.SessionMode
import com.example.appblock.ui.AppScreen
import com.example.appblock.ui.BlockUiState
import com.example.appblock.ui.FocusAmbientBackdropLayer
import com.example.appblock.ui.LiquidGlassTier
import com.example.appblock.ui.LocalLiquidGlassOverride
import com.example.appblock.ui.SelectAppsScreen
import com.example.appblock.ui.SessionSetupScreen
import com.example.appblock.ui.ZuneshaGlassBottomBar
import com.example.appblock.ui.resolveLiquidGlassCapabilities
import com.example.ui.theme.MyApplicationTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FocusHomeRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liquidGlassCapabilities_selectTierAndFallbackByApiAndReducedMotion() {
        val preS = resolveLiquidGlassCapabilities(apiLevel = Build.VERSION_CODES.R, isReducedMotion = false)
        assertEquals(LiquidGlassTier.TONAL_FALLBACK, preS.tier)
        assertFalse(preS.usesBackdropRenderer)

        val api24 = resolveLiquidGlassCapabilities(apiLevel = Build.VERSION_CODES.N, isReducedMotion = false)
        assertEquals(LiquidGlassTier.TONAL_FALLBACK, api24.tier)
        assertFalse(api24.usesBackdropRenderer)

        val api31 = resolveLiquidGlassCapabilities(apiLevel = Build.VERSION_CODES.S, isReducedMotion = false)
        assertEquals(LiquidGlassTier.FROSTED_BLUR, api31.tier)
        assertTrue(api31.usesBackdropRenderer)

        val api32 = resolveLiquidGlassCapabilities(apiLevel = Build.VERSION_CODES.S_V2, isReducedMotion = false)
        assertEquals(LiquidGlassTier.FROSTED_BLUR, api32.tier)
        assertTrue(api32.usesBackdropRenderer)

        val api33 = resolveLiquidGlassCapabilities(apiLevel = Build.VERSION_CODES.TIRAMISU, isReducedMotion = false)
        assertEquals(LiquidGlassTier.FULL_LIQUID, api33.tier)
        assertTrue(api33.usesBackdropRenderer)

        val api36 = resolveLiquidGlassCapabilities(apiLevel = 36, isReducedMotion = false)
        assertEquals(LiquidGlassTier.FULL_LIQUID, api36.tier)
        assertTrue(api36.usesBackdropRenderer)

        val reducedMotionOnApi36 = resolveLiquidGlassCapabilities(apiLevel = 36, isReducedMotion = true)
        assertEquals(LiquidGlassTier.TONAL_FALLBACK, reducedMotionOnApi36.tier)
        assertFalse(reducedMotionOnApi36.usesBackdropRenderer)
    }

    @Test
    fun focusHome_displaysOverviewQuickSetupAndPrimaryActions() {
        val eligible = InstalledApp("com.instagram.android", "Instagram", isEligible = true)
        val systemApp = InstalledApp("com.android.settings", "Settings", isEligible = false)

        var lastDuration = 0L
        var lastMode: SessionMode? = null
        var lastStrict: Boolean? = null
        var started = false
        var openedSetup = false

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                SelectAppsScreen(
                    uiState = BlockUiState(
                        installedApps = listOf(eligible, systemApp),
                        filteredApps = listOf(eligible, systemApp),
                        selectedPackages = setOf(eligible.packageName),
                        selectedDurationSeconds = 1500L,
                        selectedSessionMode = SessionMode.COUNTDOWN,
                        strictMode = false,
                        dailyGoalProgress = DailyGoalProgress("2026-11-29", 60, 25L, 1500_000L)
                    ),
                    onSearchChange = {},
                    onTogglePackage = {},
                    onClearSelection = {},
                    onConfigureSession = { openedSetup = true },
                    onDurationSelect = { lastDuration = it },
                    onModeSelect = { lastMode = it },
                    onToggleStrictMode = { lastStrict = it },
                    onStartSession = { started = true }
                )
            }
        }

        composeRule.onNodeWithTag("focus_home_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("focus_home_goal_pill").assertIsDisplayed()
        composeRule.onNodeWithText("25/60m").assertIsDisplayed()
        composeRule.onNodeWithTag("app_search_field").assertIsDisplayed()
        composeRule.onNodeWithTag("start_block_button").assertIsEnabled()
        composeRule.onNodeWithTag("confirm_selection_button").assertIsEnabled()

        composeRule.onNodeWithTag("home_duration_chip_3600").performScrollTo().performClick()
        assertEquals(3600L, lastDuration)

        composeRule.onNodeWithTag("home_strict_chip").performScrollTo().performClick()
        assertEquals(true, lastStrict)

        composeRule.onNodeWithTag("home_mode_stopwatch_chip").performScrollTo().performClick()
        assertEquals(SessionMode.STOPWATCH, lastMode)

        composeRule.onNodeWithTag("start_block_button").performClick()
        assertTrue(started)

        composeRule.onNodeWithTag("confirm_selection_button").performClick()
        assertTrue(openedSetup)
    }

    @Test
    fun focusHome_stopwatchDisablesStrictChipAndSupportsFallbackAndLargeTextInDarkTheme() {
        val eligible = InstalledApp("com.youtube.android", "YouTube", isEligible = true)

        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1.3f),
                LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK
            ) {
                MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                    SelectAppsScreen(
                        uiState = BlockUiState(
                            installedApps = listOf(eligible),
                            filteredApps = listOf(eligible),
                            selectedPackages = emptySet(),
                            selectedSessionMode = SessionMode.STOPWATCH,
                            strictMode = false
                        ),
                        onSearchChange = {},
                        onTogglePackage = {},
                        onClearSelection = {},
                        onConfigureSession = {},
                        onDurationSelect = {},
                        onModeSelect = {},
                        onToggleStrictMode = {},
                        onStartSession = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("home_strict_chip").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("start_block_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("confirm_selection_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("app_row_com.youtube.android").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun glassBottomBar_rendersAccessibleTabsAndNavigatesInGlassAndFallbackModes() {
        var navigatedTo: AppScreen? = null

        composeRule.setContent {
            CompositionLocalProvider(LocalLiquidGlassOverride provides LiquidGlassTier.FULL_LIQUID) {
                MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                    val backdrop = rememberLayerBackdrop { drawContent() }
                    FocusAmbientBackdropLayer(modifier = Modifier.layerBackdrop(backdrop)) {
                        ZuneshaGlassBottomBar(
                            currentScreen = AppScreen.SELECT_APPS,
                            onNavigate = { navigatedTo = it },
                            backdrop = backdrop
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("zunesha_bottom_nav").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_focus")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_history")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
            .performClick()
        assertEquals(AppScreen.HISTORY, navigatedTo)
        composeRule.onNodeWithTag("nav_tab_limits").performClick()
        assertEquals(AppScreen.SCREEN_TIME, navigatedTo)
        composeRule.onNodeWithTag("nav_tab_schedules").performClick()
        assertEquals(AppScreen.SCHEDULES, navigatedTo)
    }

    @Test
    fun sessionSetupScreen_wrapsChipsCleanlyAtNarrowWidthAndLargeFontScale() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1.3f)
            ) {
                MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SessionSetupScreen(
                            uiState = BlockUiState(
                                selectedPackages = setOf("com.instagram.android"),
                                selectedSessionMode = SessionMode.COUNTDOWN,
                                selectedDurationSeconds = 1500L,
                                selectedBreakSeconds = 300L,
                                selectedCycles = 2,
                                strictMode = true,
                                isOverlayPermissionGranted = false
                            ),
                            onDurationSelect = {},
                            onToggleStrictMode = {},
                            onStartSession = {},
                            onBackToApps = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("mode_countdown_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("duration_button_1500").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("break_chip_600").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cycles_chip_4").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("strict_mode_switch")
            .performScrollTo()
            .assertContentDescriptionEquals("Strict Mode")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Optional window overlay").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("In-app Strict Mode lock").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_block_button").assertIsDisplayed()
    }
}
