package com.example.appblock

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.appblock.data.BlockPreferences
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionStatus
import com.example.appblock.ui.BlockScreenActivity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h915dp", sdk = [34])
class BlockScreenActivityTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context
    private lateinit var preferences: BlockPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = BlockPreferences(context)
        preferences.clearLock()

        val shadowPm = shadowOf(context.packageManager)
        listOf(
            "com.instagram.android" to "Instagram",
            "com.zeta.reader" to "Alpha Reader"
        ).forEach { (pkg, label) ->
            val appInfo = ApplicationInfo().apply {
                packageName = pkg
                name = label
                nonLocalizedLabel = label
                icon = android.R.drawable.sym_def_app_icon
            }
            val pkgInfo = PackageInfo().apply {
                packageName = pkg
                applicationInfo = appInfo
            }
            shadowPm.installPackage(pkgInfo)
        }
    }

    @Test
    fun onNewIntent_updatesDisplayedAppAndClearsPreviousDetailsOnMissingPackage() {
        val now = System.currentTimeMillis()
        preferences.saveSession(
            FocusSession(
                sessionId = "activity-reuse-test",
                status = SessionStatus.ACTIVE,
                blockedPackages = setOf("com.instagram.android", "com.zeta.reader"),
                primaryPackage = "com.instagram.android",
                primaryAppLabel = "Instagram",
                startTimeMillis = now,
                endTimeMillis = now + 120_000L,
                totalDurationSeconds = 120L,
                strictMode = true
            )
        )

        val intent1 = Intent(context, BlockScreenActivity::class.java).apply {
            putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, "com.instagram.android")
        }

        ActivityScenario.launch<BlockScreenActivity>(intent1).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Instagram").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("com.instagram.android").performScrollTo().assertIsDisplayed()

            // Reuse Activity for second app
            val intent2 = Intent(context, BlockScreenActivity::class.java).apply {
                putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, "com.zeta.reader")
            }
            scenario.onActivity { activity ->
                activity.dispatchNewIntentForTest(intent2)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Alpha Reader").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("com.zeta.reader").performScrollTo().assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("Instagram").fetchSemanticsNodes().size)

            // Reuse Activity for missing/uninstalled package -> previous name/icon must be cleared
            val intentMissing = Intent(context, BlockScreenActivity::class.java).apply {
                putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, "com.missing.deleted.app")
            }
            scenario.onActivity { activity ->
                activity.dispatchNewIntentForTest(intentMissing)
            }
            composeRule.waitForIdle()
            assertEquals(0, composeRule.onAllNodesWithText("Alpha Reader").fetchSemanticsNodes().size)
            assertEquals(2, composeRule.onAllNodesWithText("com.missing.deleted.app").fetchSemanticsNodes().size)
        }
    }
}
