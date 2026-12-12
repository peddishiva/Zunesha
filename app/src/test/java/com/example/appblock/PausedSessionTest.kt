package com.example.appblock

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.example.appblock.data.BlockPreferences
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionStatus
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PausedSessionTest {
    @Test fun pausedSessionPersistsAndIgnoresAnOldAlarm() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = BlockPreferences(context)
        prefs.clearLock()
        val end = System.currentTimeMillis() - 1000
        prefs.saveSession(FocusSession(sessionId = "paused-test", status = SessionStatus.ACTIVE,
            blockedPackages = setOf("example.app"), endTimeMillis = end,
            totalDurationSeconds = 60, pausedRemainingMillis = 30_000))
        val restored = BlockPreferences(context).loadSession()
        assertTrue(restored.isPaused)
        assertFalse(restored.isPackageBlocked("example.app"))
        assertEquals(30_000L, restored.remainingMillis)
        assertEquals(SessionStatus.ACTIVE, prefs.reconcileIfExpired().status)
        assertNull(prefs.completeSessionIfMatching("paused-test", end))
        prefs.clearLock()
    }
}
