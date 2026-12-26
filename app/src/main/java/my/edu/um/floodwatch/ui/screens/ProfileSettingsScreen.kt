package my.edu.um.floodwatch.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.UserRole
import my.edu.um.floodwatch.ui.components.HazardBadge
import my.edu.um.floodwatch.ui.components.icon
import my.edu.um.floodwatch.ui.theme.SafeGreenBg
import my.edu.um.floodwatch.ui.theme.SafeGreenBorder
import my.edu.um.floodwatch.ui.theme.SafeGreenText
import my.edu.um.floodwatch.ui.theme.UmGoldAccent
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary
import my.edu.um.floodwatch.ui.theme.UnsafeRedBg
import my.edu.um.floodwatch.ui.theme.UnsafeRedBorder
import my.edu.um.floodwatch.ui.theme.UnsafeRedText
import java.util.Date
import java.util.Locale

@Composable
fun ProfileSettingsScreen(
    uiState: FloodWatchUiState,
    onSelectCommuteMode: (CommuteMode) -> Unit,
    onToggleZoneSubscription: (String) -> Unit,
    onSimulate5PmStorm: () -> Unit,
    onResetDemoData: () -> Unit,
    onToggleSimulatedOffline: (Boolean) -> Unit,
    onFlushOfflineQueue: () -> Unit,
    onChangePassword: (current: String, newPass: String, confirmPass: String, onSuccess: () -> Unit) -> Unit,
    onClearPasswordError: () -> Unit,
    onSignOut: () -> Unit
) {
    var showChangePasswordDialog by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onSimulate5PmStorm()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        // === Module 1 (FR1.1): Authenticated UM Identity & Session Security Card ===
        Card(
            colors = CardDefaults.cardColors(containerColor = UmNavyDark),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = Color(0x26F4B400),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, UmGoldAccent)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                tint = UmGoldAccent,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = UmGoldAccent,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = uiState.profile.role.badgeLabel.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = UmNavyDark,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                if (uiState.profile.matricOrStaffId.isNotBlank()) {
                                    Text(
                                        text = uiState.profile.matricOrStaffId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF93C5FD)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.profile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "${uiState.profile.email} • ${uiState.profile.facultyOrCollege}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, Color(0xFF94A3B8))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sign Out", color = Color.White)
                    }
                }

                // Authentication and local sync telemetry
                Surface(
                    color = Color(0x1FFFFFFF),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = UmGoldAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Backend Auth: Firebase Email/Password with verified UM email",
                                style = MaterialTheme.typography.labelSmall,
                                color = UmGoldAccent
                            )
                        }
                        val session = uiState.activeSession
                        if (session != null) {
                            Text(
                                text = when {
                                    session.isFirebaseUser -> "Firebase manages the authenticated session token."
                                    session.isDemoAccount -> "Local demo account • read-only session"
                                    else -> "Guest visitor • read-only session"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                        Text(
                            text = "Local demo profiles: ${uiState.registeredAccountsCount} • Outbox Queue: ${uiState.pendingSyncCount} pending",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.profile.role != UserRole.GUEST) {
                        OutlinedButton(
                            onClick = {
                                onClearPasswordError()
                                showChangePasswordDialog = true
                            },
                            border = BorderStroke(1.dp, UmGoldAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockReset,
                                contentDescription = null,
                                tint = UmGoldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Change Password", color = Color.White)
                        }
                    }
                    OutlinedButton(
                        onClick = onFlushOfflineQueue,
                        border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = null,
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Outbox (${uiState.pendingSyncCount})", color = Color.White)
                    }
                }
            }
        }

        // === Module 1 (FR1.2): Dynamic Commute Mode Selector ===
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(15.dp)
            ) {
                Text(
                    text = "Commute Mode & Dynamic Flood Thresholds",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Saved per UM user account and dynamically updates Safe / Caution / Unsafe severity app-wide.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CommuteMode.entries.forEach { mode ->
                    val selected = uiState.profile.commuteMode == mode
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) UmNavyPrimary else Color.Transparent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        onClick = { onSelectCommuteMode(mode) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(11.dp)
                        ) {
                            Icon(
                                imageVector = mode.icon(),
                                contentDescription = null,
                                tint = UmNavyPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = mode.thresholdNote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // === Presentation Demo & NFR Verification Controls (FR5.1, NFR 1, NFR 2) ===
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
            border = BorderStroke(1.5.dp, UmGoldAccent),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Thunderstorm,
                        contentDescription = null,
                        tint = UnsafeRedBorder,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Live Presentation & NFR Verification Suite",
                        style = MaterialTheme.typography.titleMedium,
                        color = UmNavyDark
                    )
                }

                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSimulate5PmStorm()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = UnsafeRedBorder,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simulate 5 PM Storm Alert (Push Notification)")
                }

                OutlinedButton(
                    onClick = onResetDemoData,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset Campus Map & Reports to Baseline")
                }

                HorizontalDivider()

                // NFR 2: Offline Mode Demo Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = UmNavyPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Simulate Offline Mode (NFR 2 Proof)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Queues reports/mutations in Room sync_outbox and flushes automatically when back online.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = uiState.isSimulatedOffline,
                        onCheckedChange = onToggleSimulatedOffline
                    )
                }

                HorizontalDivider()

                // NFR 1: Performance < 3000ms Benchmark Telemetry Drawer/Card
                val totalLoadMs = uiState.benchmark.mapDataQueryMs + uiState.benchmark.feedQueryMs
                Surface(
                    color = SafeGreenBg,
                    border = BorderStroke(1.dp, SafeGreenBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = null,
                                tint = SafeGreenBorder,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Room query time: ${totalLoadMs} ms",
                                style = MaterialTheme.typography.labelLarge,
                                color = SafeGreenText,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "• App data initialization: ${uiState.benchmark.startupInitializationMs} ms\n" +
                                "• Campus zone Room query (${uiState.benchmark.cachedZonesCount} UM zones): ${uiState.benchmark.mapDataQueryMs} ms\n" +
                                "• Community Feed Query (${uiState.benchmark.cachedReportsCount} reports): ${uiState.benchmark.feedQueryMs} ms\n" +
                                "• Data services: ${if (uiState.isFirebaseConfigured) "Firebase Auth + Firestore with Room outbox" else "Local demo and Room only"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SafeGreenText
                        )
                    }
                }
            }
        }

        // === Module 1 (FR1.3): Subscribed Campus Zones Manager ===
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(15.dp)
            ) {
                Text(
                    text = "Subscribed UM Campus Zones (${uiState.profile.subscribedZoneIds.size} Active)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Persisted to your UM account (${uiState.profile.email}) — triggers push notifications when Unsafe.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                uiState.zones.forEach { zone ->
                    val subscribed = uiState.profile.subscribedZoneIds.contains(zone.id)
                    val sev = zone.effectiveSeverity(uiState.profile.commuteMode)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = zone.name,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${zone.category.label} • ${zone.waterDepthCm} cm",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HazardBadge(severity = sev, compact = true)
                            }
                        }
                        Switch(
                            checked = subscribed,
                            onCheckedChange = { onToggleZoneSubscription(zone.id) }
                        )
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                }
            }
        }
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            errorMessage = uiState.passwordChangeError,
            onDismiss = { showChangePasswordDialog = false },
            onClearError = onClearPasswordError,
            onConfirm = { cur, next, confirm ->
                onChangePassword(cur, next, confirm) {
                    showChangePasswordDialog = false
                }
            }
        )
    }
}

@Composable
private fun ChangePasswordDialog(
    errorMessage: String?,
    onDismiss: () -> Unit,
    onClearError: () -> Unit,
    onConfirm: (current: String, newPass: String, confirmPass: String) -> Unit
) {
    var currentPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change UM Account Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Firebase verifies your current password again before changing the account password.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        onClearError()
                    },
                    label = { Text("Current Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        onClearError()
                    },
                    label = { Text("New Password (8+ chars, letter + digit)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        onClearError()
                    },
                    label = { Text("Confirm New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = UnsafeRedBg,
                        border = BorderStroke(1.dp, UnsafeRedBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = UnsafeRedText,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentPassword, newPassword, confirmPassword) },
                colors = ButtonDefaults.buttonColors(containerColor = UmNavyPrimary)
            ) {
                Text("Update Password")
            }
        }
    )
}
