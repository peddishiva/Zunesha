package com.example.appblock.ui

import java.util.Locale
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.BlockReason
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.ui.theme.LocalZuneshaColors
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
                    blockedAppName = details.appName.ifBlank { details.packageName.ifBlank { "Selected App" } },
                    blockedPackage = details.packageName,
                    blockedAppIcon = details.icon,
                    sessionManager = sessionManager,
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
                    },
                    onGoHome = { goToHomeScreen() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateBlockedPackageFromIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        launchGeneration++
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

/**
 * Serene, minimalist Apple Screen Time Shield-inspired Blocking Screen.
 * Open-canvas composition with generous negative space, crisp tabular numerals,
 * and zero heavy translucent card frames.
 */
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

    val ext = LocalZuneshaColors.current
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
    val formattedTime = String.format(Locale.US, "%02d:%02d", minutes, seconds)

    val badgeColor = when {
        isDailyLimitMode -> ext.warningAccent
        isEnded -> ext.successAccent
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeIcon = when {
        isDailyLimitMode -> Icons.Default.HourglassBottom
        isEnded -> Icons.Default.CheckCircle
        else -> Icons.Default.Block
    }

    val blockedIconBitmap = remember(blockedPackage, blockedAppIcon) {
        blockedAppIcon?.toBitmap(160, 160)?.asImageBitmap()
    }

    FocusAmbientBackdropLayer(accentTint = badgeColor) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxSize()
                        .padding(horizontal = ZuneshaTokens.SpaceXL, vertical = ZuneshaTokens.SpaceMD)
                ) {
                    // Quiet Borderless Brand Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_zunesha_glass_z_1796890721667),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .testTag("zunesha_block_logo")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Zunesha",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Centerpiece Open-Canvas Shield Composition
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Clean Blocked App Icon + Corner Status Badge
                        Box(
                            modifier = Modifier.size(88.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (blockedIconBitmap != null) {
                                Image(
                                    bitmap = blockedIconBitmap,
                                    contentDescription = blockedAppName,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(19.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(19.dp))
                                        .background(ext.groupedInsetSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = blockedAppName.take(1).uppercase(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor)
                                    .border(2.5.dp, MaterialTheme.colorScheme.background, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = badgeIcon,
                                    contentDescription = when {
                                        isDailyLimitMode -> "Daily Limit Reached"
                                        isEnded -> "Session Complete"
                                        else -> "Blocked"
                                    },
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = blockedAppName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = when {
                                isDailyLimitMode -> "Daily Limit Reached"
                                isCompleted -> "Session Complete"
                                isAvailableBecausePausedOrBreak -> if (session.isPaused) "Session Paused" else "Break Time"
                                isEnded -> "Session Ended"
                                else -> "App Blocked"
                            },
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 30.sp,
                                lineHeight = 35.sp,
                                letterSpacing = (-0.6).sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = when {
                                isDailyLimitMode -> "You've reached your $limitMinutesToday min daily limit ($usedMinutesToday min used today)."
                                isAvailableBecausePausedOrBreak -> "Your session is paused or on break. This app is temporarily available."
                                isEnded -> "Your focus session has ended. This application is now unblocked."
                                else -> "This app is shielded while your focus session runs."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Spacer(modifier = Modifier.height(32.dp))
                        AppleHairlineDivider(modifier = Modifier.widthIn(max = 260.dp))
                        Spacer(modifier = Modifier.height(28.dp))

                        // Open-Canvas Architectural Readout (Daily Limit OR Focus Timer Numerals)
                        if (isDailyLimitMode) {
                            val fraction = if (limitMinutesToday > 0) {
                                (usedMinutesToday.toFloat() / limitMinutesToday.toFloat()).coerceIn(0f, 1f)
                            } else 1f

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "DAILY LIMIT",
                                    style = MaterialTheme.typography.labelSmall,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.warningAccent
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "$usedMinutesToday / $limitMinutesToday min",
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontSize = 34.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .widthIn(max = 240.dp)
                                        .fillMaxWidth(0.75f)
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = ext.warningAccent,
                                    trackColor = ext.dialTrack,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }
                        } else {
                            val timeLabel = when {
                                isCompleted -> "SESSION COMPLETE"
                                isAvailableBecausePausedOrBreak -> if (session.isPaused) "SESSION PAUSED" else "BREAK IN PROGRESS"
                                isEnded -> "SESSION ENDED"
                                session.mode == SessionMode.STOPWATCH -> "FOCUS TIME ELAPSED"
                                else -> "FOCUS TIME REMAINING"
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeColor
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isCompleted) {
                                        "00:00"
                                    } else if (isEnded && !isAvailableBecausePausedOrBreak) {
                                        "00:00"
                                    } else {
                                        formattedTime
                                    },
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = 56.sp,
                                        lineHeight = 62.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )

                                if (!isEnded && session.mode == SessionMode.COUNTDOWN && session.totalDurationSeconds > 0L) {
                                    val sessionProgress = (
                                        1f - remainingSeconds.toFloat() / session.totalDurationSeconds.coerceAtLeast(1L)
                                    ).coerceIn(0f, 1f)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = { sessionProgress },
                                        modifier = Modifier
                                            .widthIn(max = 220.dp)
                                            .fillMaxWidth(0.70f)
                                            .height(4.5.dp)
                                            .clip(CircleShape),
                                        color = badgeColor,
                                        trackColor = ext.dialTrack,
                                        gapSize = 0.dp,
                                        drawStopIndicator = {}
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isEnded) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = ext.successAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Unlocked — Ready to use",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = ext.successAccent
                                        )
                                    } else if (session.strictMode) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Strict Mode: Locked until timer ends",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Standard Focus Mode",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Clean Pinned Bottom Action Dock
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val homeInteraction = remember { MutableInteractionSource() }
                        val buttonShape = RoundedCornerShape(ZuneshaTokens.RadiusButton)
                        Button(
                            onClick = onGoHome,
                            interactionSource = homeInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                .glassPressScale(homeInteraction),
                            shape = buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                        ) {
                            Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Go to Home Screen",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (isDailyLimitMode && emergencyUsesRemaining > 0 && onGrantEmergencyAccess != null && blockedPackage.isNotBlank()) {
                            val emergencyInteraction = remember { MutableInteractionSource() }
                            FilledTonalButton(
                                onClick = { onGrantEmergencyAccess(blockedPackage) },
                                interactionSource = emergencyInteraction,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .glassPressScale(emergencyInteraction),
                                shape = buttonShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Text(
                                    text = "Use Emergency Access (+${emergencyUnlockMinutes}m • $emergencyUsesRemaining left)",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!isDailyLimitMode && !isEnded && !session.strictMode) {
                            TextButton(
                                onClick = { showCancelDialog = true },
                                modifier = Modifier.heightIn(min = ZuneshaTokens.MinTouchTarget),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "End Focus Session",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = { Text("End Focus Session?", fontWeight = FontWeight.SemiBold) },
            text = { Text("Are you sure you want to end this focus session early and unblock all selected apps?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        sessionManager.cancelSession()
                        onGoHome()
                    }
                ) {
                    Text("End Session", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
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
