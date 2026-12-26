package my.edu.um.floodwatch.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import my.edu.um.floodwatch.domain.model.DetourRecommendation
import my.edu.um.floodwatch.domain.model.EmergencyContact
import my.edu.um.floodwatch.ui.components.HazardBadge
import my.edu.um.floodwatch.ui.components.icon
import my.edu.um.floodwatch.ui.components.visualStyle
import my.edu.um.floodwatch.ui.theme.SafeGreenBg
import my.edu.um.floodwatch.ui.theme.SafeGreenBorder
import my.edu.um.floodwatch.ui.theme.SafeGreenText
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary
import my.edu.um.floodwatch.ui.theme.UnsafeRedBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyEmergencyScreen(
    uiState: FloodWatchUiState,
    detourRecommendation: DetourRecommendation?,
    onSelectDetourTarget: (String) -> Unit
) {
    val context = LocalContext.current
    var dropdownExpanded by remember { mutableStateOf(false) }
    val selectedTarget = uiState.zones.find { it.id == uiState.selectedDetourTargetId }
        ?: uiState.zones.firstOrNull()

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        // === FR5.3: One-Tap Emergency Panel ===
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF5F5)),
            border = BorderStroke(1.5.dp, UnsafeRedBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Emergency,
                        contentDescription = null,
                        tint = UnsafeRedBorder,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "One-Tap UM Emergency Panel",
                            style = MaterialTheme.typography.titleLarge,
                            color = UmNavyDark
                        )
                        Text(
                            text = "Works offline via cellular dialer • Share GPS flood status instantly",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                uiState.emergencyContacts.forEach { contact ->
                    EmergencyContactRow(
                        contact = contact,
                        onDial = { dialEmergencyNumber(context, contact.phoneNumber) }
                    )
                }

                // Quick-Share Location & Flood Status Summary (FR5.3)
                OutlinedButton(
                    onClick = {
                        val focusZone = selectedTarget ?: uiState.selectedZone
                        val summary = buildString {
                            appendLine("[UM FloodWatch Emergency Location Summary]")
                            appendLine("User: ${uiState.profile.displayName} (${uiState.profile.commuteMode.label})")
                            if (focusZone != null) {
                                appendLine(
                                    "Current/Nearest UM Zone: ${focusZone.name} (${String.format("%.4f, %.4f", focusZone.latitude, focusZone.longitude)})"
                                )
                                appendLine("Water Depth: ${focusZone.waterDepthCm} cm • Status: ${focusZone.effectiveSeverity(uiState.profile.commuteMode).displayLabel}")
                            }
                            appendLine("UM Security Hotline: 03-7967 7070 | JPPHB: 03-7967 3200")
                        }
                        shareEmergencySummary(context, summary)
                    },
                    border = BorderStroke(1.5.dp, UmNavyPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = UmNavyPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Quick-Share My UM Location & Flood Summary",
                        style = MaterialTheme.typography.labelLarge,
                        color = UmNavyPrimary
                    )
                }
            }
        }

        // === FR5.2: Safe Detour Recommender ===
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.AltRoute,
                        contentDescription = null,
                        tint = UmNavyPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Safe UM Detour Recommender",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = uiState.profile.commuteMode.icon(),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Calibrated for ${uiState.profile.commuteMode.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedTarget?.name ?: "Select Destination / Campus Exit",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Intended UM Gate, Faculty, or College") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        uiState.zones.forEach { zone ->
                            val sev = zone.effectiveSeverity(uiState.profile.commuteMode)
                            DropdownMenuItem(
                                text = {
                                    Text("${zone.name} • ${sev.shortLabel} (${zone.waterDepthCm} cm)")
                                },
                                onClick = {
                                    onSelectDetourTarget(zone.id)
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                if (detourRecommendation != null) {
                    DetourResultPanel(detour = detourRecommendation)
                }
            }
        }
    }
}

@Composable
private fun EmergencyContactRow(
    contact: EmergencyContact,
    onDial: () -> Unit
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (contact.isPrimaryCampusLine) 1.5.dp else 1.dp,
            color = if (contact.isPrimaryCampusLine) UmNavyPrimary else Color(0xFFCBD5E1)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = contact.roleDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${contact.phoneNumber} • ${contact.operatingHours}",
                    style = MaterialTheme.typography.labelMedium,
                    color = UmNavyPrimary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = onDial,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (contact.isPrimaryCampusLine) UnsafeRedBorder else UmNavyPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = "Call ${contact.name}",
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text("Call")
            }
        }
    }
}

@Composable
private fun DetourResultPanel(detour: DetourRecommendation) {
    val sevStyle = detour.targetSeverityForUser.visualStyle()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = sevStyle.bgColor,
            border = BorderStroke(1.5.dp, sevStyle.borderColor),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (detour.isDirectRouteSafe) {
                            "Direct Access Clear"
                        } else {
                            "Detour Recommended (+${detour.estimatedDetourMinutes} min)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = sevStyle.textColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${detour.targetZone.name} is at ${detour.targetZone.waterDepthCm} cm",
                        style = MaterialTheme.typography.bodyMedium,
                        color = sevStyle.textColor
                    )
                }
                HazardBadge(severity = detour.targetSeverityForUser, compact = true)
            }
        }

        if (detour.recommendedAlternativeGate != null && !detour.isDirectRouteSafe) {
            Surface(
                color = SafeGreenBg,
                border = BorderStroke(1.5.dp, SafeGreenBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = SafeGreenBorder,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "RECOMMENDED SAFE UM GATE",
                            style = MaterialTheme.typography.labelSmall,
                            color = SafeGreenText
                        )
                        Text(
                            text = "${detour.recommendedAlternativeGate.name} (${detour.recommendedAlternativeGate.waterDepthCm} cm • SAFE)",
                            style = MaterialTheme.typography.titleSmall,
                            color = SafeGreenText,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // Sheltered Pedestrian Walkway Callout
        Surface(
            color = Color(0xFFE0F2FE),
            border = BorderStroke(1.dp, Color(0xFF0284C7)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.padding(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                    contentDescription = null,
                    tint = Color(0xFF0369A1),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Sheltered Pedestrian Corridor",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF0C4A6E)
                    )
                    Text(
                        text = detour.shelteredPedestrianPath,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF0C4A6E)
                    )
                }
            }
        }

        Text(
            text = "Step-by-Step Guidance Avoiding Unsafe Zones:",
            style = MaterialTheme.typography.titleSmall
        )
        detour.stepByStepInstructions.forEachIndexed { index, step ->
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = UmNavyPrimary,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = step,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun dialEmergencyNumber(context: Context, phoneNumber: String) {
    val sanitized = phoneNumber.replace(" ", "")
    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(dialIntent) }
}

private fun shareEmergencySummary(context: Context, message: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "UM FloodWatch Location & Safety Status")
        putExtra(Intent.EXTRA_TEXT, message)
    }
    val chooser = Intent.createChooser(sendIntent, "Share UM FloodWatch Summary").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}
