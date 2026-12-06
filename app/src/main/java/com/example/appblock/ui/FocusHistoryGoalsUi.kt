package com.example.appblock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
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

@Composable
fun SessionCompleteSummaryScreen(
    uiState: BlockUiState,
    onStartAnother: () -> Unit,
    onUpdateNotesAndTags: (entryId: String, note: String, tags: Set<String>) -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = uiState.latestSummary
    val focusMs = summary?.focusMillis ?: uiState.session.accumulatedFocusMillis
    val pausedMs = summary?.pausedMillis ?: uiState.session.accumulatedPausedMillis
    val breakMs = summary?.breakMillis ?: uiState.session.accumulatedBreakMillis
    val entryId = summary?.id ?: uiState.session.sessionId

    var noteText by remember(entryId) { mutableStateOf(summary?.note ?: uiState.session.note) }
    var selectedTags by remember(entryId) { mutableStateOf(summary?.tags ?: uiState.session.tags) }
    var noteSavedFeedback by remember(entryId) { mutableStateOf(false) }
    val summaryTitle = when (summary?.outcome) {
        SessionOutcome.CANCELLED -> "Session ended early"
        SessionOutcome.INTERRUPTED -> "Session interrupted"
        SessionOutcome.COMPLETED -> "Focus session complete"
        null -> "Focus session ended"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = summaryTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Your session has ended. Review your focus time below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Session Breakdown Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = summary?.sessionName ?: uiState.session.sessionName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatMetricChip("Focus", formatDurationShort(focusMs), Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(8.dp))
                        StatMetricChip("Paused", formatDurationShort(pausedMs), Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(8.dp))
                        StatMetricChip("Break", formatDurationShort(breakMs), Modifier.weight(1f))
                    }
                    val goal = uiState.dailyGoalProgress
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                            text = "Today's goal: ${goal.completedMinutes} / ${goal.targetMinutes} min",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        progress = { goal.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Reflection Notes & Tags Editor Card
            if (entryId.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Reflect on this session",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TagSelectorRow(
                            selectedTags = selectedTags,
                            onToggleTag = { tag ->
                                selectedTags = if (selectedTags.contains(tag)) selectedTags - tag else selectedTags + tag
                                noteSavedFeedback = false
                            }
                        )
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = {
                                noteText = it
                                noteSavedFeedback = false
                            },
                            label = { Text("Add a note (optional)") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (noteSavedFeedback) {
                                Text(
                                    text = "Saved to history",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }
                            TextButton(
                                onClick = {
                                    onUpdateNotesAndTags(entryId, noteText, selectedTags)
                                    noteSavedFeedback = true
                                }
                            ) {
                                Text("Save note and tags")
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onStartAnother,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("block_another_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "Start another session",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onViewHistory,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("View history")
        }
    }
}

@Composable
fun StatMetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface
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
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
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
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BlockViewModel.AVAILABLE_TAGS.forEach { tag ->
            val selected = selectedTags.contains(tag)
            FilterChip(
                selected = selected,
                onClick = { onToggleTag(tag) },
                label = { Text(tag) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryAndGoalsScreen(
    uiState: BlockUiState,
    onSaveDailyGoalMinutes: (Int) -> Unit,
    onUpdateNotesAndTags: (String, String, Set<String>) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp
) {
    var showGoalDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<SessionHistoryEntry?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = 16.dp + bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Your focus history",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "A little progress adds up. See how you spent your focus time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            DailyGoalCard(
                progress = uiState.dailyGoalProgress,
                onEditGoal = { showGoalDialog = true }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Session History (${uiState.sessionHistory.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (uiState.sessionHistory.isNotEmpty()) {
                    TextButton(onClick = { showClearDialog = true }) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (uiState.sessionHistory.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_history_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No focus sessions yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Start a focus session to see your focus, pause, and break time here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(uiState.sessionHistory, key = { it.id }) { entry ->
                HistoryEntryCard(
                    entry = entry,
                    onEditNoteAndTags = { editingEntry = entry }
                )
            }
        }
    }

    if (showGoalDialog) {
        var goalInput by remember { mutableStateOf(uiState.dailyGoalProgress.targetMinutes.toString()) }
        val validGoal = goalInput.toIntOrNull()?.takeIf { it in 5..720 }
        val presets = listOf(30, 60, 90, 120, 180)
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Set Daily Focus Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = goalInput == preset.toString(),
                                onClick = { goalInput = preset.toString() },
                                label = { Text("${preset}m") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { raw -> goalInput = raw.filter { it.isDigit() } },
                        label = { Text("Daily target (minutes, 5–720)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = goalInput.isNotEmpty() && validGoal == null,
                        supportingText = {
                            if (goalInput.isNotEmpty() && validGoal == null) Text("Enter a value from 5 to 720 minutes")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(enabled = validGoal != null, onClick = {
                    validGoal?.let(onSaveDailyGoalMinutes)
                    showGoalDialog = false
                }) {
                    Text("Save Goal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    editingEntry?.let { entry ->
        var noteDraft by remember(entry.id) { mutableStateOf(entry.note) }
        var tagsDraft by remember(entry.id) { mutableStateOf(entry.tags) }
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("Edit Notes & Tags") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateNotesAndTags(entry.id, noteDraft, tagsDraft)
                    editingEntry = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Session History?") },
            text = { Text("This deletes all saved focus session records from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    showClearDialog = false
                }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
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
private fun DailyGoalCard(
    progress: DailyGoalProgress,
    onEditGoal: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_goal_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily Focus Goal",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(onClick = onEditGoal) { Text("Edit Goal") }
            }
            Text(
                text = "${progress.completedMinutes} / ${progress.targetMinutes} min",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "focused today",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
            if (progress.isGoalMet) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Daily goal achieved today!",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryEntryCard(
    entry: SessionHistoryEntry,
    onEditNoteAndTags: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    val extendedColors = LocalZuneshaColors.current
    val (outcomeLabel, badgeBg, badgeFg) = when (entry.outcome) {
        SessionOutcome.COMPLETED -> Triple("Completed", extendedColors.successContainer, extendedColors.onSuccessContainer)
        SessionOutcome.CANCELLED -> Triple("Ended Early", extendedColors.warningContainer, extendedColors.onWarningContainer)
        SessionOutcome.INTERRUPTED -> Triple("Interrupted", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.sessionName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${dateFormat.format(Date(entry.startedAtMillis))} • ${if (entry.mode == SessionMode.STOPWATCH) "Stopwatch" else "Countdown"}${if (entry.strictMode) " • Strict" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(shape = CircleShape, color = badgeBg) {
                    Text(
                        text = outcomeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatMetricChip("Focus", formatDurationShort(entry.focusMillis), Modifier.weight(1f))
                StatMetricChip("Paused", formatDurationShort(entry.pausedMillis), Modifier.weight(1f))
                StatMetricChip("Break", formatDurationShort(entry.breakMillis), Modifier.weight(1f))
            }

            if (entry.tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    entry.tags.forEach { tag ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(tag, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }

            if (entry.note.isNotBlank()) {
                Text(
                    text = entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.blockedPackages.size} ${if (entry.blockedPackages.size == 1) "app" else "apps"} · ${entry.completedCycles}/${entry.totalCycles} rounds",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onEditNoteAndTags) {
                    Text("Edit note & tags")
                }
            }
        }
    }
}
