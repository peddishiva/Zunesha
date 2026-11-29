package com.example.appblock.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.BlockReason
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

data class BlockedAppDetails(
    val packageName: String = "",
    val appName: String = "",
    val icon: Drawable? = null,
    val blockReason: BlockReason = BlockReason.FOCUS_SESSION,
    val usedMinutesToday: Int = 0,
    val limitMinutesToday: Int = 0,
    val emergencyUsesRemaining: Int = 0,
    val emergencyUnlockMinutes: Int = 5
)

class BlockScreenActivity : ComponentActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_BLOCK_REASON = "extra_block_reason"
        const val EXTRA_LIMIT_USED_MINUTES = "extra_limit_used_minutes"
        const val EXTRA_LIMIT_MINUTES = "extra_limit_minutes"
        const val EXTRA_EMERGENCY_REMAINING = "extra_emergency_remaining"
        const val EXTRA_EMERGENCY_MINUTES = "extra_emergency_minutes"
    }

    private lateinit var sessionManager: FocusSessionManager
    private lateinit var appLimitsManager: AppLimitsManager
    private var appDetailsState by mutableStateOf(BlockedAppDetails())
    private var launchGeneration by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        sessionManager = FocusSessionManager(applicationContext)
        appLimitsManager = AppLimitsManager(applicationContext)
        updateBlockedPackageFromIntent(intent)

        setContent {
            MyApplicationTheme {
                val details = appDetailsState
                BlockScreenContent(
                    blockedAppName = details.appName.ifEmpty { details.packageName.ifEmpty { "Blocked App" } },
                    blockedPackage = details.packageName,
                    blockedAppIcon = details.icon,
                    sessionManager = sessionManager,
                    onGoHome = { goToHomeScreen() },
                    blockReason = details.blockReason,
                    usedMinutesToday = details.usedMinutesToday,
                    limitMinutesToday = details.limitMinutesToday,
                    emergencyUsesRemaining = details.emergencyUsesRemaining,
                    emergencyUnlockMinutes = details.emergencyUnlockMinutes,
                    launchGeneration = launchGeneration,
                    onGrantEmergencyAccess = { pkg ->
                        val res = appLimitsManager.grantEmergencyAccess(pkg)
                        if (res is SessionActionResult.Success) {
                            finish()
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        launchGeneration++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateBlockedPackageFromIntent(intent)
    }

    internal fun dispatchNewIntentForTest(intent: Intent) {
        onNewIntent(intent)
    }

    private fun updateBlockedPackageFromIntent(targetIntent: Intent?) {
        launchGeneration++
        val pkg = targetIntent?.getStringExtra(EXTRA_BLOCKED_PACKAGE)?.trim().orEmpty()
        val reasonRaw = targetIntent?.getStringExtra(EXTRA_BLOCK_REASON)
        val reason = try {
            if (!reasonRaw.isNullOrBlank()) BlockReason.valueOf(reasonRaw) else BlockReason.FOCUS_SESSION
        } catch (_: Exception) {
            BlockReason.FOCUS_SESSION
        }
        val usedMin = targetIntent?.getIntExtra(EXTRA_LIMIT_USED_MINUTES, 0) ?: 0
        val limitMin = targetIntent?.getIntExtra(EXTRA_LIMIT_MINUTES, 0) ?: 0
        val remEmergency = targetIntent?.getIntExtra(EXTRA_EMERGENCY_REMAINING, 0) ?: 0
        val emergMins = targetIntent?.getIntExtra(EXTRA_EMERGENCY_MINUTES, 5) ?: 5

        // Clear previous icon/name immediately so stale details never persist across lookups
        appDetailsState = BlockedAppDetails(
            packageName = pkg,
            appName = pkg,
            icon = null,
            blockReason = reason,
            usedMinutesToday = usedMin,
            limitMinutesToday = limitMin,
            emergencyUsesRemaining = remEmergency,
            emergencyUnlockMinutes = emergMins
        )

        if (pkg.isNotEmpty()) {
            try {
                val pm = packageManager
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val resolvedName = pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
                val resolvedIcon = try {
                    pm.getApplicationIcon(appInfo)
                } catch (_: Exception) {
                    null
                }
                appDetailsState = appDetailsState.copy(
                    packageName = pkg,
                    appName = resolvedName,
                    icon = resolvedIcon
                )
            } catch (_: Exception) {
                appDetailsState = appDetailsState.copy(
                    packageName = pkg,
                    appName = pkg,
                    icon = null
                )
            }
        }
    }

    private fun goToHomeScreen() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            startActivity(homeIntent)
        } catch (e: Exception) {
            android.util.Log.w("BlockScreenActivity", "Unable to start home activity: ${e.message}", e)
            moveTaskToBack(true)
        }
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockScreenContent(
    blockedAppName: String,
    blockedPackage: String,
    blockedAppIcon: Drawable?,
    sessionManager: FocusSessionManager,
    onGoHome: () -> Unit,
    blockReason: BlockReason = BlockReason.FOCUS_SESSION,
    usedMinutesToday: Int = 0,
    limitMinutesToday: Int = 0,
    emergencyUsesRemaining: Int = 0,
    emergencyUnlockMinutes: Int = 5,
    launchGeneration: Int = 0,
    onGrantEmergencyAccess: ((String) -> Unit)? = null
) {
    BackHandler {
        onGoHome()
    }

    var session by remember(launchGeneration) { mutableStateOf(sessionManager.reconcileSessionState()) }
    var remainingSeconds by remember(launchGeneration) { mutableLongStateOf(session.remainingSeconds) }
    var elapsedFocusSeconds by remember(launchGeneration) { mutableLongStateOf(session.elapsedFocusMillis / 1000L) }
    var showCancelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(launchGeneration, blockReason) {
        while (true) {
            val updated = sessionManager.reconcileSessionState()
            session = updated
            remainingSeconds = updated.remainingSeconds
            elapsedFocusSeconds = updated.elapsedFocusMillis / 1000L
            if (blockReason == BlockReason.FOCUS_SESSION && (updated.status != SessionStatus.ACTIVE || updated.isExpired)) {
                break
            }
            delay(1000L)
        }
    }

    LaunchedEffect(launchGeneration) {
        BlockExpirationReceiver.expirationEvents.collect {
            val updated = sessionManager.reconcileSessionState()
            session = updated
            remainingSeconds = updated.remainingSeconds
            elapsedFocusSeconds = updated.elapsedFocusMillis / 1000L
        }
    }

    val isDailyLimitMode = blockReason == BlockReason.DAILY_LIMIT && !session.isPackageBlocked(blockedPackage)
    val isCompleted = !isDailyLimitMode && (session.status == SessionStatus.COMPLETED || session.isExpired)
    val isAvailableBecausePausedOrBreak = !isDailyLimitMode && session.status == SessionStatus.ACTIVE && (session.isPaused || session.phase == SessionPhase.BREAK)
    val isEnded = !isDailyLimitMode && (session.status != SessionStatus.ACTIVE || session.isExpired || isAvailableBecausePausedOrBreak)

    val displaySeconds = if (
        session.mode == SessionMode.STOPWATCH &&
        session.phase == SessionPhase.FOCUS &&
        session.status == SessionStatus.ACTIVE &&
        !session.isExpired
    ) {
        elapsedFocusSeconds
    } else {
        remainingSeconds
    }
    val minutes = displaySeconds / 60
    val seconds = displaySeconds % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isDailyLimitMode -> Color(0xFFFFF3E0)
                                isEnded -> Color(0xFFE8F5E9)
                                else -> MaterialTheme.colorScheme.errorContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isDailyLimitMode -> Icons.Default.HourglassBottom
                            isEnded -> Icons.Default.CheckCircle
                            else -> Icons.Default.Block
                        },
                        contentDescription = when {
                            isDailyLimitMode -> "Daily Limit Reached"
                            isEnded -> "Session Complete"
                            else -> "Blocked"
                        },
                        tint = when {
                            isDailyLimitMode -> Color(0xFFE65100)
                            isEnded -> Color(0xFF2E7D32)
                            else -> MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(48.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = when {
                        isDailyLimitMode -> "Daily Limit Reached"
                        isCompleted -> "Session Complete"
                        isAvailableBecausePausedOrBreak -> if (session.isPaused) "Session Paused" else "Break Time"
                        isEnded -> "Session Ended"
                        else -> "App Blocked"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = when {
                        isDailyLimitMode -> "You used ~$usedMinutesToday min of your $limitMinutesToday min daily limit today."
                        isAvailableBecausePausedOrBreak -> "Your session is paused or on break. Selected apps are temporarily available."
                        isEnded -> "Your focus session has ended. This application is now unblocked."
                        else -> "This application is blocked during your focus session"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (blockedAppIcon != null) {
                            Image(
                                bitmap = blockedAppIcon.toBitmap(120, 120).asImageBitmap(),
                                contentDescription = blockedAppName,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = blockedAppName.take(1).uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column {
                            Text(
                                text = blockedAppName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (blockedPackage.isNotEmpty()) {
                                Text(
                                    text = blockedPackage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (!isDailyLimitMode) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isCompleted -> "SESSION COMPLETE"
                                        isAvailableBecausePausedOrBreak -> if (session.isPaused) "SESSION PAUSED" else "ON BREAK"
                                        isEnded -> "SESSION ENDED"
                                        session.mode == SessionMode.STOPWATCH -> "FOCUS TIME ELAPSED"
                                        else -> "FOCUS TIME REMAINING"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 1.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (isCompleted || (isEnded && !isAvailableBecausePausedOrBreak)) "00:00" else formattedTime,
                                style = MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            if (session.strictMode && !isEnded) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Strict Mode: Locked until timer ends",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            } else if (isEnded) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF2E7D32).copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF2E7D32),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Unlocked — Ready to use",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF2E7D32)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Resets at midnight (local time)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (emergencyUsesRemaining > 0) {
                                    "$emergencyUsesRemaining temporary pass(es) remaining today ($emergencyUnlockMinutes min each)."
                                } else {
                                    "No temporary emergency passes remaining today."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Pinned Action Buttons Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.Home, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Go to Home Screen",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }

                if (isDailyLimitMode && emergencyUsesRemaining > 0 && onGrantEmergencyAccess != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onGrantEmergencyAccess(blockedPackage) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "Use Emergency Access (+${emergencyUnlockMinutes}m • $emergencyUsesRemaining left)",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (!isDailyLimitMode && !session.strictMode && session.status == SessionStatus.ACTIVE && !isEnded) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showCancelDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "End Session Early",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("End Focus Session?") },
            text = { Text("Are you sure you want to end this session early? Your distraction apps will become accessible again.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        val res = sessionManager.cancelSession()
                        if (res is SessionActionResult.Success) {
                            onGoHome()
                        }
                    }
                ) {
                    Text("End Session", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Keep Focusing")
                }
            }
        )
    }
}
