package com.example.appblock.ui

import java.util.Locale
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.ui.theme.LocalZuneshaColors

/**
 * Minimalist Active Focus Session Screen.
 * Centered precision timepiece dial directly on the open canvas, quiet typographic telemetry,
 * collapsible guarded apps row, and clean tactile timer controls.
 */
@Composable
fun ActiveSessionScreen(
    uiState: BlockUiState,
    onCancelSession: () -> Unit,
    onTogglePause: () -> Unit = {},
    onTakeBreak: () -> Unit = {},
    onSkipBreak: () -> Unit = {},
    onFinishStopwatch: () -> Unit = {},
    onRestoreOverlayPermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showCancelDialog by remember { mutableStateOf(false) }

    val session = uiState.session
    val ext = LocalZuneshaColors.current
    val isStopwatchFocus = session.mode == SessionMode.STOPWATCH && session.phase == SessionPhase.FOCUS
    val displaySeconds = if (isStopwatchFocus) {
        uiState.elapsedFocusSeconds
    } else {
        uiState.remainingSeconds
    }
    val minutes = displaySeconds / 60
    val seconds = displaySeconds % 60
    val formattedTime = String.format(Locale.US, "%02d:%02d", minutes, seconds)

    val ringProgress = when {
        session.isOnBreak && session.breakDurationSeconds > 0L ->
            (1f - uiState.remainingSeconds.toFloat() / session.breakDurationSeconds.coerceAtLeast(1L)).coerceIn(0f, 1f)
        session.mode == SessionMode.COUNTDOWN && session.totalDurationSeconds > 0L ->
            (1f - uiState.remainingSeconds.toFloat() / session.totalDurationSeconds.coerceAtLeast(1L)).coerceIn(0f, 1f)
        isStopwatchFocus ->
            ((uiState.elapsedFocusSeconds % 60L) / 60f).coerceIn(0.05f, 1f)
        else -> 1f
    }

    val ringColor = when {
        session.isOnBreak -> ext.successAccent
        session.isPaused -> ext.warningAccent
        else -> MaterialTheme.colorScheme.primary
    }

    val phasePillBg = when {
        session.isOnBreak -> ext.successContainer
        session.isPaused -> ext.warningContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val phasePillFg = when {
        session.isOnBreak -> ext.onSuccessContainer
        session.isPaused -> ext.onWarningContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val phaseIcon = when {
        session.isOnBreak -> Icons.Default.FreeBreakfast
        session.isPaused -> Icons.Default.PauseCircle
        else -> Icons.Default.Shield
    }
    val phaseTitle = when {
        session.isPaused -> "Paused"
        session.isOnBreak -> "Break Time"
        else -> "Focusing"
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxSize()
                .padding(horizontal = ZuneshaTokens.ScreenHorizontalPadding, vertical = ZuneshaTokens.SpaceSM)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                // Quiet Editorial Session Header + Phase Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)
                ) {
                    AppleStatusPill(
                        text = phaseTitle,
                        containerColor = phasePillBg,
                        contentColor = phasePillFg,
                        icon = phaseIcon
                    )
                    if (session.strictMode) {
                        AppleStatusPill(
                            text = "Strict",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            icon = Icons.Default.Lock
                        )
                    }
                }

                if (session.sessionName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = session.sessionName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Multi-cycle progress bar
                if (session.totalCycles > 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AppleStepProgressBar(
                        completedSteps = session.currentCycle,
                        totalSteps = session.totalCycles,
                        activeColor = ringColor,
                        modifier = Modifier.width(140.dp)
                    )
                    Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXXS))
                    Text(
                        text = "Round ${session.currentCycle} of ${session.totalCycles}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Open-Canvas Precision Timepiece Dial
                ApplePrecisionDial(
                    primaryText = formattedTime,
                    secondaryText = when {
                        session.isPaused -> "PAUSED · APPS OPEN"
                        session.isOnBreak -> "BREAK REMAINING"
                        isStopwatchFocus -> "ELAPSED FOCUS"
                        else -> "REMAINING"
                    },
                    progress = ringProgress,
                    ringColor = ringColor,
                    isIndeterminateSweep = isStopwatchFocus,
                    modifier = Modifier.fillMaxWidth(),
                    maxDiameter = 264.dp,
                    minDiameter = 204.dp,
                    strokeWidth = 6.dp,
                    primaryTextStyle = MaterialTheme.typography.displayLarge.copy(fontSize = 52.sp, lineHeight = 58.sp),
                    showTicks = true,
                    showGlassBezel = false,
                    timeTestTag = "countdown_timer_text"
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Borderless Open-Canvas Typographic Telemetry Strip
                AppleHairlineDivider()
                Spacer(modifier = Modifier.height(6.dp))
                AppleMetricStrip(
                    items = listOf(
                        "Focus" to formatDurationShort(uiState.elapsedFocusSeconds * 1000L),
                        "Paused" to formatDurationShort(uiState.elapsedPausedSeconds * 1000L),
                        "Break" to formatDurationShort(uiState.elapsedBreakSeconds * 1000L)
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                AppleHairlineDivider()

                if (session.isPaused || session.isOnBreak) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (session.isPaused) {
                            "Selected apps are temporarily unlocked while paused."
                        } else {
                            "Enjoy your break — selected apps will lock again when focus resumes."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = ZuneshaTokens.SpaceMD)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Collapsible Guarded Apps Row
                FocusSessionAppsCard(
                    blockedPackages = session.blockedPackages,
                    installedApps = uiState.installedApps,
                    isLoadingApps = uiState.isLoadingApps,
                    blockingActive = session.isBlockingActiveAt()
                )

                Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceSM))
            }

            Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceSM))

            // Clean Tactile Timer Control Deck
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = ZuneshaTokens.SpaceXS),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val buttonShape = RoundedCornerShape(ZuneshaTokens.RadiusButton)
                if (!session.strictMode) {
                    if (isStopwatchFocus) {
                        val finishInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = onFinishStopwatch,
                            interactionSource = finishInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                .glassPressScale(finishInteraction)
                                .testTag("finish_stopwatch_button"),
                            shape = buttonShape,
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXS))
                            Text("Finish & Save Stopwatch", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (session.isOnBreak) {
                        val skipInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = onSkipBreak,
                            interactionSource = skipInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                .glassPressScale(skipInteraction)
                                .testTag("skip_break_button"),
                            shape = buttonShape,
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                        ) {
                            Text("End Break Early", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        val pauseInteraction = remember { MutableInteractionSource() }
                        val breakInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onTogglePause,
                                interactionSource = pauseInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                    .glassPressScale(pauseInteraction)
                                    .testTag("pause_resume_button"),
                                shape = buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (session.isPaused) ext.successAccent else MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                            ) {
                                Icon(
                                    imageVector = if (session.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (session.isPaused) "Resume" else "Pause",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = onTakeBreak,
                                interactionSource = breakInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                    .glassPressScale(breakInteraction)
                                    .testTag("take_break_button"),
                                shape = buttonShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FreeBreakfast,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Break",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = { showCancelDialog = true },
                        modifier = Modifier
                            .heightIn(min = ZuneshaTokens.MinTouchTarget)
                            .testTag("cancel_session_button"),
                        contentPadding = PaddingValues(horizontal = ZuneshaTokens.SpaceLG, vertical = 10.dp)
                    ) {
                        Text(
                            text = "End Session Early",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Strict Mode locked until scheduled rounds finish",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    if (showCancelDialog) {
        val elapsedFormatted = formatDurationShort(uiState.elapsedFocusSeconds * 1000L)
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = { Text("End Focus Session?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Your focused time so far ($elapsedFormatted) will be saved to history and all blocked apps will unlock immediately."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancelSession()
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

/**
 * Legacy fallback completion screen.
 */
@Composable
fun SessionCompleteScreen(
    uiState: BlockUiState,
    onStartAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(ext.successContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = ext.successAccent,
                modifier = Modifier.size(42.dp)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Focus Session Complete!",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "All distraction applications have been unblocked. Great work staying focused.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onStartAnother,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                .testTag("block_another_button"),
            shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
        ) {
            Text(
                text = "Plan Another Focus Session",
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        }
    }
}
