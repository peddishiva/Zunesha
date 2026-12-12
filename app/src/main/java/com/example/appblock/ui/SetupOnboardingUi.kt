package com.example.appblock.ui

import android.content.Intent
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.appblock.service.AccessibilityServiceHelper
import com.example.ui.theme.LocalZuneshaColors

/**
 * Clean Apple Onboarding & Settings Inset-Group Setup Flow.
 * Direct Zunesha brand mark on open canvas, crisp step progress,
 * and two quiet tonal permission groups.
 */
@Composable
fun CompleteSetupScreen(
    uiState: BlockUiState,
    onCompleteSetup: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onConfigureBattery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = ZuneshaTokens.ScreenHorizontalPadding,
                vertical = ZuneshaTokens.SpaceMD
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. Centered Onboarding Hero + Segmented Step Bar
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_zunesha_glass_z_1796890721667),
                        contentDescription = "Zunesha logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("zunesha_setup_logo")
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = "Set up your focus space",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 28.sp,
                            lineHeight = 33.sp,
                            letterSpacing = (-0.6).sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Enable Accessibility Service so Zunesha can keep distracting apps out of sight while you focus.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    AppleStepProgressBar(
                        completedSteps = uiState.requiredProtectionsCompleted,
                        totalSteps = uiState.totalRequiredProtections,
                        activeColor = if (uiState.isSetupReady) ext.successAccent else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val protectionWord = if (uiState.totalRequiredProtections == 1) "protection" else "protections"
                    Text(
                        text = "${uiState.requiredProtectionsCompleted} of ${uiState.totalRequiredProtections} required $protectionWord enabled",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (uiState.isSetupReady) ext.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 2. Protection Revocation Alert (only when applicable)
            if (uiState.isProtectionRevokedWarning) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusGroup),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Action Required: Protection Revoked",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = uiState.errorMessage
                                        ?: "A required protection was revoked in system settings. Re-enable it to restore application blocking.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Inset Grouped List #1 — Required Permission
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppleSettingsSectionLabel(text = "Required Permission")
                    AppleInsetListContainer {
                        OnboardingPermissionRow(
                            icon = Icons.Default.AccessibilityNew,
                            iconTint = if (uiState.isAccessibilityEnabled) ext.successAccent else MaterialTheme.colorScheme.primary,
                            title = "Accessibility Service",
                            description = "Detects only the active foreground app package during focus sessions and daily limits. Cannot read screen text, passwords, or messages.",
                            statusText = if (uiState.isAccessibilityEnabled) "Enabled" else "Not enabled",
                            statusColor = if (uiState.isAccessibilityEnabled) ext.successAccent else MaterialTheme.colorScheme.error,
                            isEnabledState = uiState.isAccessibilityEnabled,
                            actionLabel = if (uiState.isAccessibilityEnabled) null else "Enable",
                            actionTag = "enable_accessibility_button",
                            isPrimaryAction = true,
                            onAction = onOpenAccessibility
                        )
                    }
                }
            }

            // 4. Inset Grouped List #2 — Optional Enhancements & Safety
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppleSettingsSectionLabel(text = "Optional Enhancements & Safety")
                    AppleInsetListContainer {
                        OnboardingPermissionRow(
                            icon = Icons.Default.Layers,
                            iconTint = if (uiState.isOverlayPermissionGranted) ext.successAccent else MaterialTheme.colorScheme.primary,
                            title = "Display over other apps (Optional)",
                            description = "Optional: covers blocked apps in split-screen or floating windows. Core focus blocking works without this permission.",
                            statusText = if (uiState.isOverlayPermissionGranted) "Enabled" else "Optional · not enabled",
                            statusColor = if (uiState.isOverlayPermissionGranted) ext.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            isEnabledState = uiState.isOverlayPermissionGranted,
                            actionLabel = if (uiState.isOverlayPermissionGranted) "Manage" else "Enable",
                            actionTag = "enable_overlay_button",
                            isPrimaryAction = false,
                            onAction = onOpenOverlay
                        )

                        AppleHairlineDivider(startIndent = 64.dp)

                        val batteryStatus = when {
                            uiState.isBatteryOptimizationIgnored -> "✓ Battery exemption active"
                            uiState.isBatterySettingsReviewed -> "Settings opened — exemption not active"
                            else -> "Optional · optimization active"
                        }
                        val batteryAction = when {
                            uiState.isBatteryOptimizationIgnored -> "Manage"
                            uiState.isBatterySettingsReviewed -> "Reconfigure"
                            else -> "Configure"
                        }
                        OnboardingPermissionRow(
                            icon = Icons.Default.Bolt,
                            iconTint = if (uiState.isBatteryOptimizationIgnored) ext.successAccent else ext.warningAccent,
                            title = "Background protection",
                            description = "Allow Zunesha to run without battery restrictions so timers and blocking stay reliable.",
                            statusText = batteryStatus,
                            statusColor = if (uiState.isBatteryOptimizationIgnored) ext.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            isEnabledState = uiState.isBatteryOptimizationIgnored,
                            actionLabel = batteryAction,
                            actionTag = "configure_battery_button",
                            isPrimaryAction = false,
                            onAction = onConfigureBattery
                        )

                        AppleHairlineDivider(startIndent = 64.dp)

                        OnboardingPermissionRow(
                            icon = Icons.Default.Security,
                            iconTint = ext.successAccent,
                            title = "Protected Apps & Strict Mode",
                            description = "UPI, banking, 2FA, SMS, and Android Settings are excluded and never intercepted. Some banking apps may still detect any active Accessibility Service — you can pause blocking or disable Accessibility anytime in Settings.",
                            statusText = "✓ Payment, banking & Settings protected",
                            statusColor = ext.successAccent,
                            isEnabledState = true,
                            actionLabel = null,
                            actionTag = null,
                            isPrimaryAction = false,
                            onAction = {}
                        )
                    }
                }
            }

            // 5. Borderless Privacy Footer
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Private & 100% On-Device",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Package checks run locally on your device. Zunesha never reads screen content, keystrokes, messages, or passwords, and never uploads usage data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 6. Primary Setup Completion Action
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val buttonShape = RoundedCornerShape(ZuneshaTokens.RadiusButton)
                    if (uiState.isSetupReady) {
                        val completeInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = onCompleteSetup,
                            interactionSource = completeInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                .glassPressScale(completeInteraction)
                                .testTag("complete_setup_button"),
                            shape = buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                        ) {
                            Text(
                                text = if (uiState.isProtectionRevokedWarning) "Continue" else "Complete Setup",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.5.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.PrimaryButtonHeight)
                                .testTag("complete_setup_button"),
                            shape = buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = ext.softFill,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Text(
                                text = "Complete Setup (${uiState.requiredProtectionsCompleted}/${uiState.totalRequiredProtections} Enabled)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPermissionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
    statusText: String,
    statusColor: Color,
    isEnabledState: Boolean,
    actionLabel: String?,
    actionTag: String?,
    isPrimaryAction: Boolean,
    onAction: () -> Unit
) {
    val ext = LocalZuneshaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = if (ext.isDark) 0.18f else 0.11f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isEnabledState && actionLabel == null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Enabled",
                        tint = ext.successAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                    modifier = Modifier.weight(1f)
                )
                if (actionLabel != null) {
                    Spacer(modifier = Modifier.width(10.dp))
                    val btnMod = Modifier
                        .heightIn(min = 40.dp)
                        .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier)
                    if (isPrimaryAction) {
                        Button(
                            onClick = onAction,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = btnMod
                        ) {
                            Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onAction,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.softFill,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = btnMod
                        ) {
                            Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Backward compatibility wrapper for AccessibilitySetupScreen.
 */
@Composable
fun AccessibilitySetupScreen(
    uiState: BlockUiState,
    onRefresh: () -> Unit,
    onContinue: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    CompleteSetupScreen(
        uiState = uiState,
        onCompleteSetup = onContinue,
        onOpenAccessibility = {
            try {
                context.startActivity(AccessibilityServiceHelper.getAccessibilitySettingsIntent())
            } catch (_: Exception) {
                // ignore
            }
        },
        onOpenOverlay = {
            try {
                val intent = Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            } catch (_: Exception) {
                // ignore
            }
        },
        onConfigureBattery = onOpenBatterySettings,
        modifier = modifier
    )
}
