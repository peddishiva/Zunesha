package com.example.appblock.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

data class BlockedAppDetails(
    val packageName: String = "",
    val appName: String = "",
    val icon: Drawable? = null
)

class BlockScreenActivity : ComponentActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
    }

    private lateinit var sessionManager: FocusSessionManager
    private var appDetailsState by mutableStateOf(BlockedAppDetails())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        sessionManager = FocusSessionManager(applicationContext)
        updateBlockedPackageFromIntent(intent)

        setContent {
            MyApplicationTheme {
                val details = appDetailsState
                BlockScreenContent(
                    blockedAppName = details.appName.ifEmpty { details.packageName.ifEmpty { "Blocked App" } },
                    blockedPackage = details.packageName,
                    blockedAppIcon = details.icon,
                    sessionManager = sessionManager,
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

    internal fun dispatchNewIntentForTest(intent: Intent) {
        onNewIntent(intent)
    }

    private fun updateBlockedPackageFromIntent(targetIntent: Intent?) {
        val pkg = targetIntent?.getStringExtra(EXTRA_BLOCKED_PACKAGE)?.trim().orEmpty()
        // Clear previous icon/name immediately so stale details never persist across lookups
        appDetailsState = BlockedAppDetails(
            packageName = pkg,
            appName = pkg,
            icon = null
        )

        if (pkg.isNotEmpty()) {
            try {
                val pm = packageManager
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val resolvedName = pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
                val resolvedIcon = try {
                    pm.getApplicationIcon(appInfo)
                } catch (e: Exception) {
                    null
                }
                appDetailsState = BlockedAppDetails(
                    packageName = pkg,
                    appName = resolvedName,
                    icon = resolvedIcon
                )
            } catch (e: Exception) {
                appDetailsState = BlockedAppDetails(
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
    onGoHome: () -> Unit
) {
    // Intercept back button to navigate Home instead of letting the user fall back to the blocked app
    BackHandler {
        onGoHome()
    }

    var session by remember { mutableStateOf(sessionManager.getCurrentSession()) }
    var remainingSeconds by remember { mutableLongStateOf(session.remainingSeconds) }
    var showCancelDialog by remember { mutableStateOf(false) }

    // Live 1-second countdown + clock reconciliation loop
    LaunchedEffect(Unit) {
        while (true) {
            val updated = sessionManager.reconcileSessionState()
            session = updated
            remainingSeconds = updated.remainingSeconds
            if (updated.status != SessionStatus.ACTIVE || updated.isExpired) {
                break
            }
            delay(1000L)
        }
    }

    // Immediate alarm-driven completion listener
    LaunchedEffect(Unit) {
        BlockExpirationReceiver.expirationEvents.collect {
            val updated = sessionManager.reconcileSessionState()
            session = updated
            remainingSeconds = updated.remainingSeconds
        }
    }

    val isCompleted = session.status == SessionStatus.COMPLETED || session.isExpired
    val isEnded = session.status != SessionStatus.ACTIVE || session.isExpired
    val minutes = remainingSeconds / 60
    val seconds = remainingSeconds % 60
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
                // Focus Shield / Completion Icon
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            if (isEnded) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.errorContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isEnded) Icons.Default.CheckCircle else Icons.Default.Block,
                        contentDescription = if (isEnded) "Session Complete" else "Blocked",
                        tint = if (isEnded) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = when {
                        isCompleted -> "Session Complete"
                        isEnded -> "Session Ended"
                        else -> "App Blocked"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = if (isEnded) {
                        "Your focus session has ended. This application is now unblocked."
                    } else {
                        "This application is paused for your focus session"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // App Identity Card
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

                // Countdown Card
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
                                    isEnded -> "SESSION ENDED"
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
                            text = if (isEnded) "00:00" else formattedTime,
                            style = MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Strict Mode status badge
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
            }

            // Pinned Action Buttons Footer (always visible even in compact split-screen height)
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

                // Early exit option ONLY if Strict Mode is OFF and session is active
                if (!session.strictMode && session.status == SessionStatus.ACTIVE && !session.isExpired) {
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

    // Confirmation dialog for non-strict early termination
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
