package com.example.appblock.ui

import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.appblock.model.InstalledApp
import com.example.ui.theme.LocalZuneshaColors

internal data class BlockedAppDisplayItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable? = null
)

internal fun resolveBlockedAppItems(
    blockedPackages: Set<String>,
    installedApps: List<InstalledApp>,
    packageManager: PackageManager?
): List<BlockedAppDisplayItem> {
    val installedByPkg = installedApps.associateBy { it.packageName }
    return blockedPackages
        .map { pkg ->
            val installed = installedByPkg[pkg]
            if (installed != null) {
                BlockedAppDisplayItem(
                    packageName = pkg,
                    appName = installed.appName.ifBlank { pkg },
                    icon = installed.icon
                )
            } else {
                var resolvedName = pkg
                var resolvedIcon: Drawable? = null
                if (packageManager != null) {
                    try {
                        val appInfo = packageManager.getApplicationInfo(pkg, 0)
                        val label = packageManager.getApplicationLabel(appInfo).toString()
                        if (label.isNotBlank()) {
                            resolvedName = label
                        }
                        resolvedIcon = try {
                            packageManager.getApplicationIcon(appInfo)
                        } catch (_: Exception) {
                            null
                        }
                    } catch (_: Exception) {
                        // Package may have been uninstalled; fall back cleanly to package name
                    }
                }
                BlockedAppDisplayItem(
                    packageName = pkg,
                    appName = resolvedName,
                    icon = resolvedIcon
                )
            }
        }
        .sortedWith(compareBy<BlockedAppDisplayItem>({ it.appName.lowercase() }, { it.packageName }))
}

/**
 * Compact Apple-style collapsible guarded apps disclosure row with overlapping app icon avatars.
 * Keeps the active focus screen serene while allowing instant inspection of every blocked app.
 */
@Composable
fun FocusSessionAppsCard(
    blockedPackages: Set<String>,
    installedApps: List<InstalledApp>,
    isLoadingApps: Boolean,
    blockingActive: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalZuneshaColors.current
    val capabilities = rememberLiquidGlassCapabilities()
    var expanded by remember { mutableStateOf(false) }

    val items = remember(blockedPackages, installedApps) {
        resolveBlockedAppItems(
            blockedPackages = blockedPackages,
            installedApps = installedApps,
            packageManager = context.packageManager
        )
    }
    val duplicateNames = remember(items) {
        items.groupingBy { it.appName }.eachCount().filterValues { it > 1 }.keys
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (capabilities.isReducedMotion) tween(0) else tween(ZuneshaTokens.MotionFast),
        label = "guardedAppsChevron"
    )

    val statusColor = if (blockingActive) MaterialTheme.colorScheme.primary else ext.warningAccent
    val countLabel = "${items.size} ${if (items.size == 1) "app" else "apps"}"

    AppleInsetListContainer(
        modifier = modifier.testTag("active_session_blocked_apps_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ZuneshaTokens.RowMinHeight)
                .clickable(enabled = items.isNotEmpty()) { expanded = !expanded }
                .semantics {
                    if (items.isNotEmpty()) {
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    }
                }
                .padding(horizontal = ZuneshaTokens.SpaceMD, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Overlapping miniature app icons preview (up to 3)
                if (items.isNotEmpty()) {
                    val previewItems = items.take(3)
                    Box(
                        modifier = Modifier.width((28 + (previewItems.size - 1) * 16).dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        previewItems.forEachIndexed { idx, app ->
                            val bmp = remember(app.packageName, app.icon) {
                                app.icon?.toBitmap(72, 72)?.asImageBitmap()
                            }
                            val avatarBorderColor = if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
                            Box(
                                modifier = Modifier
                                    .offset(x = (idx * 16).dp)
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ext.softFill)
                                    .border(1.5.dp, avatarBorderColor, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Text(
                                        text = app.appName.take(1).uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (blockingActive) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (blockingActive) "Guarding $countLabel" else "$countLabel temporarily open",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            if (isLoadingApps) "Loading selected apps..." else "No apps selected"
                        } else {
                            items.take(3).joinToString(", ") { it.appName } +
                                if (items.size > 3) " +${items.size - 3} more" else ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (items.isNotEmpty()) {
                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXS))
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse blocked apps" else "Expand blocked apps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation)
                )
            }
        }

        AnimatedVisibility(visible = expanded && items.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppleHairlineDivider()
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        AppleHairlineDivider(startIndent = 62.dp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ZuneshaTokens.SpaceMD, vertical = 10.dp)
                            .testTag("active_blocked_app_${item.packageName}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZuneshaAppIcon(
                            packageName = item.packageName,
                            appName = item.appName,
                            icon = item.icon,
                            size = ZuneshaTokens.AppIconCompact,
                            cornerRadius = 9.dp
                        )

                        Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.appName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.appName in duplicateNames) {
                                Text(
                                    text = item.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Icon(
                            imageVector = if (blockingActive) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = if (blockingActive) "Blocked" else "Available",
                            tint = statusColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
