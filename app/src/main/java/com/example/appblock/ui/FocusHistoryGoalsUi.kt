package com.example.appblock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblock.domain.DailyGoalProgress
import com.example.appblock.model.SessionHistoryEntry
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionOutcome
import com.example.ui.theme.LocalZuneshaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatDurationShort(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hrs > 0 -> "${hrs}h ${mins}m ${secs}s"
        mins > 0 -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

/**
 * Clean, open-canvas Session Completion Summary Screen.
 * Focus time & daily goal ring sit directly on the canvas with hairline dividers and an inset reflection form.
 */
@Composable
fun SessionCompleteSummaryScreen(
    uiState: BlockUiState,
    onStartAnother: () -> Unit,
    onUpdateNotesAndTags: (entryId: String, note: String, tags: Set<String>) -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current
    val summary = uiState.latestSummary
    val focusMs = summary?.focusMillis ?: uiState.session.accumulatedFocusMillis
    val pausedMs = summary?.pausedMillis ?: uiState.session.accumulatedPausedMillis
    val breakMs = summary?.breakMillis ?: uiState.session.accumulatedBreakMillis
    val entryId = summary?.id ?: uiState.session.sessionId
    val goal = uiState.dailyGoalProgress

    var noteText by remember(entryId) { mutableStateOf(summary?.note ?: uiState.session.note) }
    var selectedTags by remember(entryId) { mutableStateOf(summary?.tags ?: uiState.session.tags) }
    var noteSavedFeedback by remember(entryId) { mutableStateOf(false) }

    val summaryTitle = when (summary?.outcome) {
        SessionOutcome.CANCELLED -> "Session ended early"
        SessionOutcome.INTERRUPTED -> "Session interrupted"
        SessionOutcome.COMPLETED -> "Focus session complete"
        null -> "Focus session ended"
    }
    val isFullCompletion = summary?.outcome == SessionOutcome.COMPLETED || summary?.outcome == null
    val accent = if (isFullCompletion) ext.successAccent else ext.warningAccent
    val goalPercent = (goal.progressFraction * 100).toInt().coerceIn(0, 100)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = ZuneshaTokens.ScreenHorizontalPadding, vertical = ZuneshaTokens.SpaceSM)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Editorial Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (isFullCompletion) ext.successContainer else ext.warningContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isFullCompletion) Icons.Default.CheckCircle else Icons.Default.Flag,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = (summary?.sessionName ?: uiState.session.sessionName).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = summaryTitle,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            lineHeight = 35.sp,
                            letterSpacing = (-0.6).sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Open-Canvas Focused Time + Daily Goal Ring
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FOCUSED TIME",
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 0.9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = formatDurationShort(focusMs),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontSize = 36.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Today: ${goal.completedMinutes} / ${goal.targetMinutes} min",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (goal.isGoalMet) ext.successAccent else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        AppleProgressRing(
                            progress = goal.progressFraction,
                            ringColor = if (goal.isGoalMet) ext.successAccent else MaterialTheme.colorScheme.primary,
                            size = 76.dp,
                            strokeWidth = 6.dp
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$goalPercent%",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "GOAL",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    AppleHairlineDivider()
                    Spacer(modifier = Modifier.height(6.dp))

                    AppleMetricStrip(
                        items = listOf(
                            "Focus" to formatDurationShort(focusMs),
                            "Paused" to formatDurationShort(pausedMs),
                            "Break" to formatDurationShort(breakMs)
                        )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    AppleHairlineDivider()
                }

                // Inset Reflection Group
                if (entryId.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppleSettingsSectionLabel(text = "Reflection")
                        AppleInsetListContainer {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                TagSelectorRow(
                                    selectedTags = selectedTags,
                                    onToggleTag = { tag ->
                                        selectedTags = if (selectedTags.contains(tag)) selectedTags - tag else selectedTags + tag
                                        noteSavedFeedback = false
                                    }
                                )
                            }
                            AppleHairlineDivider(startIndent = 16.dp)
                            TextField(
                                value = noteText,
                                onValueChange = {
                                    noteText = it
                                    noteSavedFeedback = false
                                },
                                placeholder = { Text("What did you accomplish? (optional)") },
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                )
                            )
                            AppleHairlineDivider(startIndent = 16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (noteSavedFeedback) "Saved to history" else "Add tags or notes anytime",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (noteSavedFeedback) ext.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                                TextButton(
                                    onClick = {
                                        onUpdateNotesAndTags(entryId, noteText, selectedTags)
                                        noteSavedFeedback = true
                                    }
                                ) {
                                    Text("Save", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val anotherInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = onStartAnother,
                interactionSource = anotherInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                    .glassPressScale(anotherInteraction)
                    .testTag("block_another_button"),
                shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
            ) {
                Text(
                    text = "Start another session",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = onViewHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ZuneshaTokens.MinTouchTarget)
            ) {
                Text("View full summary", fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun StatMetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    val ext = LocalZuneshaColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ext.groupedInsetSurface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagSelectorRow(
    selectedTags: Set<String>,
    onToggleTag: (String) -> Unit
) {
    val ext = LocalZuneshaColors.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BlockViewModel.AVAILABLE_TAGS.forEach { tag ->
            val selected = selectedTags.contains(tag)
            Surface(
                onClick = { onToggleTag(tag) },
                shape = RoundedCornerShape(50),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    ext.softFill
                }
            ) {
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/**
 * Minimalist Apple Health-inspired History & Daily Goals Screen.
 * Open-canvas daily goal ring centerpiece + hairline-divided activity log.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HistoryAndGoalsScreen(
    uiState: BlockUiState,
    onSaveDailyGoalMinutes: (Int) -> Unit,
    onUpdateNotesAndTags: (String, String, Set<String>) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp
) {
    val ext = LocalZuneshaColors.current
    var showGoalSheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<SessionHistoryEntry?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val totalLoggedMillis = remember(uiState.sessionHistory) {
        uiState.sessionHistory.sumOf { it.focusMillis }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = ZuneshaTokens.ScreenHorizontalPadding,
                end = ZuneshaTokens.ScreenHorizontalPadding,
                top = ZuneshaTokens.SpaceXXS,
                bottom = ZuneshaTokens.SpaceXL + bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. Large Editorial Header
            item(key = "history_header") {
                AppleEditorialHeader(
                    title = "Summary",
                    kicker = "Activity & Goals",
                    trailing = {
                        TextButton(
                            onClick = { showGoalSheet = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Edit Goal",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 2. Open-Canvas Activity Ring Hero
            item(key = "history_daily_goal") {
                AppleHealthGoalHero(
                    progress = uiState.dailyGoalProgress,
                    sessionCount = uiState.sessionHistory.size,
                    totalLoggedMillis = totalLoggedMillis,
                    onEditGoal = { showGoalSheet = true }
                )
                Spacer(modifier = Modifier.height(16.dp))
                AppleHairlineDivider()
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 3. Recent Sessions Section Label
            item(key = "history_list_header") {
                AppleSettingsSectionLabel(
                    text = "Recent Sessions (${uiState.sessionHistory.size})",
                    trailing = if (uiState.sessionHistory.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = { showClearDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        null
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 4. Empty State OR Open-Canvas Hairline-Divided Timeline Log
            if (uiState.sessionHistory.isEmpty()) {
                item(key = "history_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 36.dp)
                            .testTag("empty_history_card"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No focus sessions yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Complete your first focus session to build your daily ring and activity log.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.sessionHistory,
                    key = { _, entry -> entry.id }
                ) { index, entry ->
                    TimelineHistoryRow(
                        entry = entry,
                        isLast = index == uiState.sessionHistory.lastIndex,
                        onEditNoteAndTags = { editingEntry = entry }
                    )
                }
            }
        }
    }

    // ModalBottomSheet: Edit Daily Focus Goal
    if (showGoalSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var goalInput by remember { mutableStateOf(uiState.dailyGoalProgress.targetMinutes.toString()) }
        val validGoal = goalInput.toIntOrNull()?.takeIf { it in 5..720 }
        val presets = listOf(30, 60, 90, 120, 180)

        ModalBottomSheet(
            onDismissRequest = { showGoalSheet = false },
            sheetState = sheetState,
            containerColor = Color.Transparent,
            scrimColor = ext.sheetScrim,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = ZuneshaTokens.RadiusSheet, topEnd = ZuneshaTokens.RadiusSheet)
        ) {
            ZuneshaGlassSheetBody(tintColor = MaterialTheme.colorScheme.primary) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = ZuneshaTokens.SpaceXL)
                        .padding(top = 6.dp, bottom = ZuneshaTokens.SpaceXL),
                    verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceMD)
                ) {
                    Text(
                        text = "Daily Focus Goal",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { preset ->
                            val selected = goalInput == preset.toString()
                            Surface(
                                onClick = { goalInput = preset.toString() },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else ext.softFill
                            ) {
                                Text(
                                    text = "${preset}m",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { raw -> goalInput = raw.filter { it.isDigit() } },
                        label = { Text("Daily target (minutes, 5–720)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = goalInput.isNotEmpty() && validGoal == null,
                        supportingText = {
                            if (goalInput.isNotEmpty() && validGoal == null) {
                                Text("Enter a value from 5 to 720 minutes")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = validGoal != null,
                        onClick = {
                            validGoal?.let(onSaveDailyGoalMinutes)
                            showGoalSheet = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = ZuneshaTokens.PrimaryButtonHeight),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Text("Save Goal", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
            }
        }
    }

    // ModalBottomSheet: Edit Session Notes & Tags
    editingEntry?.let { entry ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var noteDraft by remember(entry.id) { mutableStateOf(entry.note) }
        var tagsDraft by remember(entry.id) { mutableStateOf(entry.tags) }

        ModalBottomSheet(
            onDismissRequest = { editingEntry = null },
            sheetState = sheetState,
            containerColor = Color.Transparent,
            scrimColor = ext.sheetScrim,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = ZuneshaTokens.RadiusSheet, topEnd = ZuneshaTokens.RadiusSheet)
        ) {
            ZuneshaGlassSheetBody(tintColor = MaterialTheme.colorScheme.primary) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = ZuneshaTokens.SpaceXL)
                        .padding(top = 6.dp, bottom = ZuneshaTokens.SpaceXL),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = entry.sessionName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TagSelectorRow(
                        selectedTags = tagsDraft,
                        onToggleTag = { tag ->
                            tagsDraft = if (tagsDraft.contains(tag)) tagsDraft - tag else tagsDraft + tag
                        }
                    )
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text("Session note") },
                        maxLines = 4,
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onUpdateNotesAndTags(entry.id, noteDraft, tagsDraft)
                            editingEntry = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = ZuneshaTokens.PrimaryButtonHeight),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Text("Save Changes", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Clear Session History?", fontWeight = FontWeight.SemiBold) },
            text = { Text("This deletes all saved focus session records from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    showClearDialog = false
                }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AppleHealthGoalHero(
    progress: DailyGoalProgress,
    sessionCount: Int,
    totalLoggedMillis: Long,
    onEditGoal: () -> Unit
) {
    val ext = LocalZuneshaColors.current
    val ringColor = if (progress.isGoalMet) ext.successAccent else MaterialTheme.colorScheme.primary
    val percent = (progress.progressFraction * 100).toInt().coerceIn(0, 100)
    val remainingMin = (progress.targetMinutes - progress.completedMinutes).coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onEditGoal() }
            .padding(vertical = 8.dp)
            .testTag("daily_goal_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleProgressRing(
                progress = progress.progressFraction,
                ringColor = ringColor,
                size = 94.dp,
                strokeWidth = 7.dp
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "TODAY",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(20.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "DAILY FOCUS GOAL",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ringColor
                )
                Text(
                    text = "${progress.completedMinutes} / ${progress.targetMinutes} min",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (progress.isGoalMet) {
                        "Goal reached today"
                    } else {
                        "$remainingMin min left to goal"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (sessionCount > 0) {
            Spacer(modifier = Modifier.height(16.dp))
            AppleMetricStrip(
                items = listOf(
                    "Sessions" to sessionCount.toString(),
                    "Total Logged" to formatDurationShort(totalLoggedMillis)
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineHistoryRow(
    entry: SessionHistoryEntry,
    isLast: Boolean,
    onEditNoteAndTags: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }
    val ext = LocalZuneshaColors.current
    val (outcomeLabel, accentColor) = when (entry.outcome) {
        SessionOutcome.COMPLETED -> "Completed" to ext.successAccent
        SessionOutcome.CANCELLED -> "Ended Early" to ext.warningAccent
        SessionOutcome.INTERRUPTED -> "Interrupted" to MaterialTheme.colorScheme.error
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEditNoteAndTags() }
                .padding(vertical = 15.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Slim Apple Health timeline outcome accent bar
            Box(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .width(3.dp)
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.sessionName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${dateFormat.format(Date(entry.startedAtMillis))} · ${if (entry.mode == SessionMode.STOPWATCH) "Stopwatch" else "Countdown"}${if (entry.strictMode) " · Strict" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatDurationShort(entry.focusMillis),
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = outcomeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = accentColor
                        )
                    }
                }

                val extras = buildList {
                    if (entry.pausedMillis > 0L) add("Paused ${formatDurationShort(entry.pausedMillis)}")
                    if (entry.breakMillis > 0L) add("Break ${formatDurationShort(entry.breakMillis)}")
                    add("${entry.blockedPackages.size} ${if (entry.blockedPackages.size == 1) "app" else "apps"}")
                }.joinToString(" · ")

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = extras,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit note and tags",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }

                if (entry.tags.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        entry.tags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ext.groupedInsetSurface
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (entry.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!isLast) {
            AppleHairlineDivider(startIndent = 15.dp)
        }
    }
}
