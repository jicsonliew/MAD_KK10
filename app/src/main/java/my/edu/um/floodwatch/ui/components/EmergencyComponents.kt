package my.edu.um.floodwatch.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import my.edu.um.floodwatch.domain.model.BenchmarkTelemetry
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.PassabilityBreakdown
import my.edu.um.floodwatch.domain.model.PredictiveRiskAdvisory
import my.edu.um.floodwatch.ui.theme.CautionAmberBg
import my.edu.um.floodwatch.ui.theme.CautionAmberBorder
import my.edu.um.floodwatch.ui.theme.CautionAmberText
import my.edu.um.floodwatch.ui.theme.SafeGreenBg
import my.edu.um.floodwatch.ui.theme.SafeGreenBorder
import my.edu.um.floodwatch.ui.theme.SafeGreenText
import my.edu.um.floodwatch.ui.theme.UmGoldAccent
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UnsafeRedBg
import my.edu.um.floodwatch.ui.theme.UnsafeRedBorder
import my.edu.um.floodwatch.ui.theme.UnsafeRedText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SeverityVisualStyle(
    val bgColor: Color,
    val borderColor: Color,
    val textColor: Color,
    val icon: ImageVector
)

fun HazardSeverity.visualStyle(): SeverityVisualStyle = when (this) {
    HazardSeverity.SAFE -> SeverityVisualStyle(
        bgColor = SafeGreenBg,
        borderColor = SafeGreenBorder,
        textColor = SafeGreenText,
        icon = Icons.Filled.CheckCircle
    )
    HazardSeverity.CAUTION -> SeverityVisualStyle(
        bgColor = CautionAmberBg,
        borderColor = CautionAmberBorder,
        textColor = CautionAmberText,
        icon = Icons.Filled.Warning
    )
    HazardSeverity.UNSAFE -> SeverityVisualStyle(
        bgColor = UnsafeRedBg,
        borderColor = UnsafeRedBorder,
        textColor = UnsafeRedText,
        icon = Icons.Filled.Block
    )
}

fun CommuteMode.icon(): ImageVector = when (this) {
    CommuteMode.PEDESTRIAN -> Icons.AutoMirrored.Filled.DirectionsWalk
    CommuteMode.CAR_SEDAN -> Icons.Filled.DirectionsCar
    CommuteMode.MOTORCYCLE -> Icons.Filled.TwoWheeler
    CommuteMode.SHUTTLE_BUS -> Icons.Filled.DirectionsBus
}

/**
 * Colorblind-accessible Hazard Badge: uses distinct icon + high-contrast border + explicit text label.
 */
@Composable
fun HazardBadge(
    severity: HazardSeverity,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val style = severity.visualStyle()
    val text = if (compact) severity.shortLabel else severity.displayLabel
    Surface(
        color = style.bgColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.5.dp, style.borderColor),
        modifier = modifier.semantics {
            contentDescription = "Hazard status: ${severity.displayLabel}"
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 4.dp else 5.dp
            )
        ) {
            Icon(
                imageVector = style.icon,
                contentDescription = null,
                tint = style.borderColor,
                modifier = Modifier.size(if (compact) 14.dp else 16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = style.textColor,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clear Sedan / Motorcycle / Pedestrian passability indicator row based on water depth.
 */
@Composable
fun PassabilityIndicatorRow(
    passability: PassabilityBreakdown,
    activeCommuteMode: CommuteMode,
    waterDepthCm: Int,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "PASSABILITY BY VEHICLE / FOOT ($waterDepthCm cm depth)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Active: ${activeCommuteMode.shortLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            PassabilityTile(
                label = "Sedan",
                icon = Icons.Filled.DirectionsCar,
                severity = passability.sedan,
                isUserActive = activeCommuteMode == CommuteMode.CAR_SEDAN,
                modifier = Modifier.weight(1f)
            )
            PassabilityTile(
                label = "Motorcycle",
                icon = Icons.Filled.TwoWheeler,
                severity = passability.motorcycle,
                isUserActive = activeCommuteMode == CommuteMode.MOTORCYCLE,
                modifier = Modifier.weight(1f)
            )
            PassabilityTile(
                label = "Pedestrian",
                icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                severity = passability.pedestrian,
                isUserActive = activeCommuteMode == CommuteMode.PEDESTRIAN,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PassabilityTile(
    label: String,
    icon: ImageVector,
    severity: HazardSeverity,
    isUserActive: Boolean,
    modifier: Modifier = Modifier
) {
    val style = severity.visualStyle()
    Surface(
        color = style.bgColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (isUserActive) 2.5.dp else 1.dp, style.borderColor),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = style.textColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = style.textColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = null,
                    tint = style.borderColor,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = severity.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = style.textColor,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

/**
 * NFR 2: Offline Mode Banner (appears automatically on connectivity drop or demo toggle).
 */
@Composable
fun OfflineModeBanner(
    isSimulatedOffline: Boolean,
    lastSyncEpochMs: Long,
    onDisableSimulation: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastSyncEpochMs))
    Surface(
        color = UmNavyDark,
        contentColor = Color.White,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = "Offline Mode Active",
                    tint = UmGoldAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (isSimulatedOffline) {
                            "OFFLINE MODE (Demo Toggle Active)"
                        } else {
                            "OFFLINE MODE • No Network Signal"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = UmGoldAccent,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Showing Room DB cached UM map, reports & emergency dialers (synced $timeText).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE2E8F0)
                    )
                }
            }
            if (isSimulatedOffline && onDisableSimulation != null) {
                Surface(
                    color = UmGoldAccent,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clickable { onDisableSimulation() }
                ) {
                    Text(
                        text = "Go Online",
                        style = MaterialTheme.typography.labelSmall,
                        color = UmNavyDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * FR4.3: 30-Min Predictive Risk Banner combining rainfall intensity with historical UM hotspots.
 */
@Composable
fun PredictiveRiskBanner(
    advisory: PredictiveRiskAdvisory,
    onClickDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!advisory.is30MinBannerActive) return
    val isCritical = advisory.rainfallMmPerHour >= 30.0
    val bg = if (isCritical) UnsafeRedBg else CautionAmberBg
    val border = if (isCritical) UnsafeRedBorder else CautionAmberBorder
    val fg = if (isCritical) UnsafeRedText else CautionAmberText

    Card(
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.5.dp, border),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClickDetails() }
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = "Predictive Flood Risk",
                tint = border,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = advisory.headline,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = border,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${advisory.rainfallMmPerHour.toInt()} mm/hr",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = advisory.detailMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = fg
                )
            }
        }
    }
}

/**
 * NFR 1: Subtle Load-Time Benchmark Badge (< 3000ms verification for Week 12 presentation).
 */
@Composable
fun BenchmarkStatusPill(
    benchmark: BenchmarkTelemetry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalMs = benchmark.mapRenderReadyMs + benchmark.feedQueryMs
    val passed = totalMs < 3000L
    Surface(
        color = if (passed) SafeGreenBg else CautionAmberBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (passed) SafeGreenBorder else CautionAmberBorder),
        modifier = modifier.clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Speed,
                contentDescription = "Load time benchmark",
                tint = if (passed) SafeGreenBorder else CautionAmberBorder,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${totalMs}ms (<3s)",
                style = MaterialTheme.typography.labelSmall,
                color = if (passed) SafeGreenText else CautionAmberText
            )
        }
    }
}

@Composable
fun AiVerificationBadge(
    verified: Boolean,
    confidencePercent: Int,
    severityLabel: String,
    modifier: Modifier = Modifier
) {
    val bg = if (verified) Color(0xFFEFF6FF) else CautionAmberBg
    val border = if (verified) Color(0xFF2563EB) else CautionAmberBorder
    val fg = if (verified) Color(0xFF1E3A8A) else CautionAmberText

    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = if (verified) Icons.Filled.Verified else Icons.Filled.Warning,
                contentDescription = null,
                tint = border,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (verified) {
                    "AI Verified $confidencePercent% • $severityLabel"
                } else {
                    "AI Review ($confidencePercent%) • $severityLabel"
                },
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

/**
 * Renders user-uploaded Camera/Gallery photos with Coil AsyncImage, or a realistic campus flood
 * scene graphic for pre-seeded reports ("preset://...").
 */
@Composable
fun ReportPhotoPreview(
    photoUri: String?,
    hazardType: HazardType,
    waterDepthCm: Int,
    zoneName: String,
    modifier: Modifier = Modifier
) {
    if (photoUri.isNullOrBlank()) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
    ) {
        if (!photoUri.startsWith("preset://")) {
            AsyncImage(
                model = photoUri,
                contentDescription = "Incident photo at $zoneName",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Illustrated live campus flood camera frame for pre-seeded reports
            val waterFraction = (waterDepthCm / 60f).coerceIn(0.18f, 0.72f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Overcast storm sky + road backdrop
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF334155), Color(0xFF475569), Color(0xFF1E293B))
                    )
                )
                // Road kerb & lane dashes
                val roadTop = size.height * 0.42f
                drawRect(
                    color = Color(0xFF374151),
                    topLeft = Offset(0f, roadTop),
                    size = Size(size.width, size.height - roadTop)
                )
                // Turbid floodwater layer scaled by depth
                val waterTop = size.height * (1f - waterFraction)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xCC92400E),
                            Color(0xE678350F),
                            Color(0xF2451A03)
                        ),
                        startY = waterTop,
                        endY = size.height
                    ),
                    topLeft = Offset(0f, waterTop),
                    size = Size(size.width, size.height - waterTop)
                )
                // Water ripple lines
                for (i in 0..4) {
                    val y = waterTop + 12f + i * 18f
                    if (y < size.height - 6f) {
                        drawLine(
                            color = Color(0x55FDE68A),
                            start = Offset(24f + i * 30f, y),
                            end = Offset(size.width - 36f - i * 18f, y),
                            strokeWidth = 3f
                        )
                    }
                }
                // Diagonal rain streaks
                for (i in 0..14) {
                    val startX = (size.width / 14f) * i
                    drawLine(
                        color = Color(0x44E2E8F0),
                        start = Offset(startX, 8f),
                        end = Offset(startX - 18f, size.height * 0.65f),
                        strokeWidth = 2f
                    )
                }
                // Optional fallen tree silhouette
                if (hazardType == HazardType.FALLEN_TREE) {
                    val path = Path().apply {
                        moveTo(size.width * 0.15f, waterTop + 10f)
                        lineTo(size.width * 0.78f, waterTop - 16f)
                        lineTo(size.width * 0.82f, waterTop + 4f)
                        close()
                    }
                    drawPath(path, color = Color(0xFF14532D))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .background(Color(0xCC0F172A), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (hazardType == HazardType.FALLEN_TREE) Icons.Filled.Forest else Icons.Filled.Water,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "UM Cam Snapshot • ${hazardType.label} (~$waterDepthCm cm)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}

fun formatRelativeMinutes(epochMs: Long): String {
    val diffMin = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 1L -> "Just now"
        diffMin < 60L -> "${diffMin}m ago"
        else -> "${diffMin / 60L}h ${diffMin % 60L}m ago"
    }
}
