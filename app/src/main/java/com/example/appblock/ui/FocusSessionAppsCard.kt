package com.example.appblock.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.appblock.model.InstalledApp

/** A compact, human-readable summary of the apps affected by the session. */
@Composable
internal fun FocusSessionAppsCard(
    blockedPackages: Set<String>,
    installedApps: List<InstalledApp>,
    isLoadingApps: Boolean,
    blockingActive: Boolean,
) {
    val appsByPackage = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val apps = remember(blockedPackages, appsByPackage) {
        blockedPackages.map { appsByPackage[it] }
            .sortedBy { it?.appName?.lowercase().orEmpty() }
    }
    var expanded by remember(blockedPackages) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "${if (blockingActive) "Blocked apps" else "Apps available for now"} (${blockedPackages.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (isLoadingApps && apps.all { it == null }) {
                Text("Loading app names…", style = MaterialTheme.typography.bodySmall)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (if (expanded) apps else apps.take(4)).forEach { app ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (app?.icon != null) {
                                val bitmap = remember(app.icon) { app.icon.toBitmap(48, 48).asImageBitmap() }
                                Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(24.dp))
                            } else {
                                Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(24.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = app?.appName ?: if (isLoadingApps) "Loading app…" else "App unavailable",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (apps.size > 4) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "Show fewer apps" else "Show ${apps.size - 4} more")
                        }
                    }
                }
            }
        }
    }
}
