package my.edu.um.floodwatch.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.edu.um.floodwatch.domain.model.CampusZone
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.MapLayerFilter
import my.edu.um.floodwatch.domain.model.ZoneCategory
import my.edu.um.floodwatch.ui.components.HazardBadge
import my.edu.um.floodwatch.ui.components.PassabilityIndicatorRow
import my.edu.um.floodwatch.ui.components.PredictiveRiskBanner
import my.edu.um.floodwatch.ui.components.formatRelativeMinutes
import my.edu.um.floodwatch.ui.components.visualStyle
import my.edu.um.floodwatch.ui.theme.CautionAmberPin
import my.edu.um.floodwatch.ui.theme.SafeGreenPin
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary
import my.edu.um.floodwatch.ui.theme.UnsafeRedPin
import kotlin.math.hypot

@Composable
fun MapScreen(
    uiState: FloodWatchUiState,
    onSelectLayer: (MapLayerFilter) -> Unit,
    onSelectZone: (String) -> Unit,
    onToggleSubscribe: (String) -> Unit,
    onOpenReportForZone: (String) -> Unit,
    onOpenDetourForZone: (String) -> Unit,
    onOpenAiAdvisor: () -> Unit
) {
    val commuteMode = uiState.profile.commuteMode
    val gates = remember(uiState.zones) {
        uiState.zones.filter { it.category == ZoneCategory.GATE }
    }
    val visibleZones = remember(uiState.zones, uiState.selectedMapLayer) {
        uiState.zones.filter { zone ->
            when (uiState.selectedMapLayer) {
                MapLayerFilter.ALL -> true
                MapLayerFilter.PEDESTRIAN_WALKWAYS ->
                    zone.shelteredWalkwayAvailable || zone.category == ZoneCategory.WALKWAY || zone.category == ZoneCategory.RESIDENTIAL_COLLEGE || zone.category == ZoneCategory.FACULTY
                MapLayerFilter.VEHICLES ->
                    zone.supportsVehicleAccess
                MapLayerFilter.HISTORICAL_HOTSPOTS ->
                    zone.isHistoricalHotspot || zone.isLowLyingParking
            }
        }
    }

    val selectedZone = visibleZones.find { it.id == uiState.selectedZoneId }
        ?: uiState.selectedZone
        ?: visibleZones.firstOrNull()

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // FR4.3: 30-Min Predictive Risk Banner
        PredictiveRiskBanner(
            advisory = uiState.predictiveAdvisory,
            onClickDetails = onOpenAiAdvisor
        )

        // UM 4-Gate Quick Status Strip (FR2.1)
        Text(
            text = "UM CAMPUS GATE STATUS (${commuteMode.shortLabel.uppercase()} THRESHOLD)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            gates.forEach { gate ->
                val sev = gate.effectiveSeverity(commuteMode)
                val style = sev.visualStyle()
                val isSelected = selectedZone?.id == gate.id
                Surface(
                    color = style.bgColor,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (isSelected) 2.5.dp else 1.dp, style.borderColor),
                    modifier = Modifier
                        .width(138.dp)
                        .clickable { onSelectZone(gate.id) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = style.icon,
                                contentDescription = null,
                                tint = style.borderColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = gate.shortCode,
                                style = MaterialTheme.typography.labelMedium,
                                color = style.textColor,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${sev.shortLabel} • ${gate.waterDepthCm} cm",
                            style = MaterialTheme.typography.labelSmall,
                            color = style.textColor
                        )
                    }
                }
            }
        }

        // FR2.2: Layer Filter Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            MapLayerFilter.entries.forEach { layer ->
                val selected = layer == uiState.selectedMapLayer
                FilterChip(
                    selected = selected,
                    onClick = { onSelectLayer(layer) },
                    label = {
                        Text(
                            text = layer.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = UmNavyPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // FR2.1 & FR2.3: Interactive UM Campus Flood Map Canvas
        InteractiveUmCampusMap(
            zones = visibleZones,
            selectedZoneId = selectedZone?.id,
            commuteMode = commuteMode,
            activeLayer = uiState.selectedMapLayer,
            onSelectZone = onSelectZone
        )

        // Legend Row (Colorblind accessible icons + shapes + text)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                LegendDot(color = SafeGreenPin, symbol = "✓", text = "Safe")
                LegendDot(color = CautionAmberPin, symbol = "!", text = "Caution / Ankle")
                LegendDot(color = UnsafeRedPin, symbol = "✕", text = "Unsafe / Flooded")
                LegendDot(color = Color(0xFF0284C7), symbol = "P", text = "Low Parking")
            }
        }

        // FR2.3: Tap-to-View Selected Zone Hazard & Passability Card
        if (selectedZone != null) {
            SelectedZoneStatusCard(
                zone = selectedZone,
                commuteMode = commuteMode,
                isSubscribed = uiState.profile.subscribedZoneIds.contains(selectedZone.id),
                onToggleSubscribe = { onToggleSubscribe(selectedZone.id) },
                onReportHere = { onOpenReportForZone(selectedZone.id) },
                onFindSafeDetour = { onOpenDetourForZone(selectedZone.id) }
            )
        }
    }
}

@Composable
private fun InteractiveUmCampusMap(
    zones: List<CampusZone>,
    selectedZoneId: String?,
    commuteMode: CommuteMode,
    activeLayer: MapLayerFilter,
    onSelectZone: (String) -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val pulseTransition = rememberInfiniteTransition(label = "unsafePulse")
    val pulseRadiusMultiplier by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseFactor"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(330.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFE6F0EA))
            .border(1.5.dp, Color(0xFF94A3B8), RoundedCornerShape(16.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zones) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 2.4f)
                        scale = newScale
                        if (newScale == 1f) {
                            panOffset = Offset.Zero
                        } else {
                            val maxPanX = (size.width * (newScale - 1f)) / 2f
                            val maxPanY = (size.height * (newScale - 1f)) / 2f
                            panOffset = Offset(
                                x = (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                y = (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                            )
                        }
                    }
                }
                .pointerInput(zones, scale, panOffset) {
                    detectTapGestures { tap ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val nearest = zones.minByOrNull { zone ->
                            val rawX = zone.mapX * size.width
                            val rawY = zone.mapY * size.height
                            val screenX = (rawX - cx) * scale + cx + panOffset.x
                            val screenY = (rawY - cy) * scale + cy + panOffset.y
                            hypot(tap.x - screenX, tap.y - screenY)
                        }
                        if (nearest != null) {
                            val rawX = nearest.mapX * size.width
                            val rawY = nearest.mapY * size.height
                            val screenX = (rawX - cx) * scale + cx + panOffset.x
                            val screenY = (rawY - cy) * scale + cy + panOffset.y
                            if (hypot(tap.x - screenX, tap.y - screenY) <= 58.dp.toPx()) {
                                onSelectZone(nearest.id)
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            fun mapPt(nx: Float, ny: Float): Offset = Offset(
                x = (nx * w - cx) * scale + cx + panOffset.x,
                y = (ny * h - cy) * scale + cy + panOffset.y
            )

            // 1. Subtle coordinate grid
            val gridStep = 48.dp.toPx()
            var gx = 0f
            while (gx < w) {
                drawLine(Color(0x180F172A), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = 0f
            while (gy < h) {
                drawLine(Color(0x180F172A), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += gridStep
            }

            // 2. Campus Boundary Polygon (Universiti Malaya Pantai Valley)
            val campusPoly = Path().apply {
                val p1 = mapPt(0.10f, 0.20f)
                moveTo(p1.x, p1.y)
                listOf(
                    0.24f to 0.08f,
                    0.56f to 0.07f,
                    0.84f to 0.22f,
                    0.91f to 0.62f,
                    0.76f to 0.93f,
                    0.32f to 0.88f,
                    0.10f to 0.58f
                ).forEach { (px, py) ->
                    val pt = mapPt(px, py)
                    lineTo(pt.x, pt.y)
                }
                close()
            }
            drawPath(campusPoly, color = Color(0xFFD6E8DB))
            drawPath(
                campusPoly,
                color = Color(0xFF64748B),
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                )
            )

            // 3. Tasik Varsiti (Varsity Lake) Water Basin
            val lakeTopLeft = mapPt(0.58f, 0.50f)
            val lakeBottomRight = mapPt(0.73f, 0.62f)
            drawRoundRect(
                color = Color(0xFF38BDF8),
                topLeft = lakeTopLeft,
                size = Size(
                    width = (lakeBottomRight.x - lakeTopLeft.x).coerceAtLeast(18f),
                    height = (lakeBottomRight.y - lakeTopLeft.y).coerceAtLeast(14f)
                ),
                cornerRadius = CornerRadius(24f, 24f)
            )

            // 4. Lingkungan Budi Ring Road + 4 Gate Arterials
            val ringNodes = listOf(
                0.54f to 0.12f, // Damansara Gate
                0.69f to 0.24f, // KK8/KK10
                0.62f to 0.46f, // DTC
                0.66f to 0.56f, // Tasik Varsiti
                0.76f to 0.58f, // Engineering
                0.66f to 0.80f, // KK9
                0.49f to 0.75f, // KK13
                0.33f to 0.68f, // KK11
                0.24f to 0.48f, // KK5/6
                0.30f to 0.28f, // KK3/4/7
                0.44f to 0.22f, // FSKTM
                0.54f to 0.12f
            )
            val roadPath = Path().apply {
                val first = mapPt(ringNodes.first().first, ringNodes.first().second)
                moveTo(first.x, first.y)
                ringNodes.drop(1).forEach { (rx, ry) ->
                    val pt = mapPt(rx, ry)
                    lineTo(pt.x, pt.y)
                }
            }
            drawPath(
                roadPath,
                color = Color(0xFFFFFFFF),
                style = Stroke(width = 11f * scale.coerceAtMost(1.5f), cap = StrokeCap.Round)
            )
            drawPath(
                roadPath,
                color = Color(0xFF64748B),
                style = Stroke(width = 6f * scale.coerceAtMost(1.5f), cap = StrokeCap.Round)
            )

            // Gate Spurs (PJ Gate West, KL Gate East, Gate 16 South)
            val spurs = listOf(
                (0.24f to 0.48f) to (0.14f to 0.56f), // PJ Gate
                (0.76f to 0.58f) to (0.86f to 0.63f), // KL Gate
                (0.66f to 0.80f) to (0.72f to 0.89f)  // Gate 16
            )
            spurs.forEach { (a, b) ->
                drawLine(
                    color = Color(0xFF475569),
                    start = mapPt(a.first, a.second),
                    end = mapPt(b.first, b.second),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )
            }

            // 5. Sheltered Pedestrian Walkway Spine (highlighted when Pedestrian layer selected)
            if (activeLayer == MapLayerFilter.ALL || activeLayer == MapLayerFilter.PEDESTRIAN_WALKWAYS) {
                val walkwayNodes = listOf(
                    0.25f to 0.15f, // KK12
                    0.44f to 0.22f, // FSKTM
                    0.55f to 0.29f, // KK1/KK2
                    0.57f to 0.36f, // UM Central Walkway
                    0.43f to 0.43f, // Science/PASUM
                    0.62f to 0.46f, // DTC Colonnade
                    0.76f to 0.58f  // Engineering Skybridge
                )
                val walkPath = Path().apply {
                    val start = mapPt(walkwayNodes.first().first, walkwayNodes.first().second)
                    moveTo(start.x, start.y)
                    walkwayNodes.drop(1).forEach { (wx, wy) ->
                        val p = mapPt(wx, wy)
                        lineTo(p.x, p.y)
                    }
                }
                drawPath(
                    walkPath,
                    color = Color(0xFF0284C7),
                    style = Stroke(
                        width = if (activeLayer == MapLayerFilter.PEDESTRIAN_WALKWAYS) 6f else 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )
            }

            // 6. Draw Campus Zone Markers & Colorblind Symbols
            val labelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 25f
                typeface = android.graphics.Typeface.create(
                    android.graphics.Typeface.DEFAULT,
                    android.graphics.Typeface.BOLD
                )
                color = android.graphics.Color.WHITE
            }
            val symbolPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 24f
                typeface = android.graphics.Typeface.create(
                    android.graphics.Typeface.DEFAULT,
                    android.graphics.Typeface.BOLD
                )
                color = android.graphics.Color.WHITE
            }

            zones.forEach { zone ->
                val center = mapPt(zone.mapX, zone.mapY)
                val severity = zone.effectiveSeverity(commuteMode)
                val pinColor = when (severity) {
                    HazardSeverity.SAFE -> SafeGreenPin
                    HazardSeverity.CAUTION -> CautionAmberPin
                    HazardSeverity.UNSAFE -> UnsafeRedPin
                }
                val isSelected = zone.id == selectedZoneId
                val baseRadius = if (zone.category == ZoneCategory.GATE) 21f else 18f

                // Pulsing halo for UNSAFE zones
                if (severity == HazardSeverity.UNSAFE) {
                    drawCircle(
                        color = UnsafeRedPin.copy(alpha = 0.28f),
                        radius = baseRadius * pulseRadiusMultiplier,
                        center = center
                    )
                }

                // Selection highlight ring
                if (isSelected) {
                    drawCircle(
                        color = UmNavyDark,
                        radius = baseRadius + 9f,
                        center = center
                    )
                }

                // Outer white contrast ring + semantic hazard pin fill
                drawCircle(
                    color = Color.White,
                    radius = baseRadius + 4f,
                    center = center
                )
                drawCircle(
                    color = pinColor,
                    radius = baseRadius,
                    center = center
                )

                // Colorblind-safe symbol inside pin (!, ✕, ✓, T for tree, P for low-lying parking)
                val innerSymbol = when {
                    zone.activeHazardType == HazardType.FALLEN_TREE -> "T"
                    zone.isLowLyingParking && activeLayer == MapLayerFilter.HISTORICAL_HOTSPOTS -> "P"
                    severity == HazardSeverity.UNSAFE -> "✕"
                    severity == HazardSeverity.CAUTION -> "!"
                    else -> "✓"
                }
                drawContext.canvas.nativeCanvas.drawText(
                    innerSymbol,
                    center.x,
                    center.y + 8f,
                    symbolPaint
                )

                // Compact high-contrast code pill for gates, hotspots, or selected pin
                if (isSelected || zone.category == ZoneCategory.GATE || severity == HazardSeverity.UNSAFE || scale > 1.25f) {
                    val textWidth = labelPaint.measureText(zone.shortCode)
                    val pillLeft = center.x - textWidth / 2f - 10f
                    val pillTop = center.y + baseRadius + 6f
                    drawRoundRect(
                        color = if (isSelected) UmNavyDark else Color(0xD90F172A),
                        topLeft = Offset(pillLeft, pillTop),
                        size = Size(textWidth + 20f, 32f),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        zone.shortCode,
                        pillLeft + 10f,
                        pillTop + 23f,
                        labelPaint
                    )
                }
            }
        }

        // Top-left Campus Compass & Active Mode Pill
        Surface(
            color = Color(0xE60F172A),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "UM Pantai Valley • ${zones.size} Zones Visible",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Zoom & Reset Map Controls
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            MapZoomButton(icon = Icons.Filled.Add, desc = "Zoom in") {
                scale = (scale + 0.35f).coerceAtMost(2.4f)
            }
            MapZoomButton(icon = Icons.Filled.Remove, desc = "Zoom out") {
                val next = (scale - 0.35f).coerceAtLeast(1f)
                scale = next
                if (next == 1f) panOffset = Offset.Zero
            }
            MapZoomButton(icon = Icons.Filled.CenterFocusStrong, desc = "Reset campus view") {
                scale = 1f
                panOffset = Offset.Zero
            }
        }
    }
}

@Composable
private fun MapZoomButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color.White,
        shape = CircleShape,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.size(34.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = UmNavyDark,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, symbol: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(18.dp)
                .background(color, CircleShape)
        ) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SelectedZoneStatusCard(
    zone: CampusZone,
    commuteMode: CommuteMode,
    isSubscribed: Boolean,
    onToggleSubscribe: () -> Unit,
    onReportHere: () -> Unit,
    onFindSafeDetour: () -> Unit
) {
    val effectiveSeverity = zone.effectiveSeverity(commuteMode)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.5.dp, effectiveSeverity.visualStyle().borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${zone.category.label.uppercase()} • ${String.format("%.4f°N, %.4f°E", zone.latitude, zone.longitude)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = zone.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = zone.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggleSubscribe) {
                    Icon(
                        imageVector = if (isSubscribed) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsNone,
                        contentDescription = "Subscribe to zone alerts",
                        tint = if (isSubscribed) UmNavyPrimary else MaterialTheme.colorScheme.outline
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HazardBadge(severity = effectiveSeverity)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = if (zone.activeHazardType == HazardType.FALLEN_TREE) {
                                Icons.Filled.Forest
                            } else {
                                Icons.Filled.WaterDrop
                        },
                            contentDescription = null,
                            tint = UmNavyPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${zone.waterDepthCm} cm • ${zone.activeHazardType.label}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (zone.isLowLyingParking) {
                Surface(
                    color = Color(0xFFE0F2FE),
                    border = BorderStroke(1.dp, Color(0xFF0284C7)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalParking,
                            contentDescription = null,
                            tint = Color(0xFF0369A1),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Survey-Validated Low-Lying Parking Hotspot • Relocate vehicles during heavy rain.",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF0C4A6E)
                        )
                    }
                }
            }

            Text(
                text = zone.advisoryNote,
                style = MaterialTheme.typography.bodyLarge
            )

            // Sedan / Motorcycle / Pedestrian Passability Indicator
            PassabilityIndicatorRow(
                passability = zone.passability,
                activeCommuteMode = commuteMode,
                waterDepthCm = zone.waterDepthCm
            )

            if (zone.shelteredWalkwayAvailable) {
                Text(
                    text = "Sheltered Walkway: ${zone.shelteredRouteHint}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF0369A1),
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onReportHere,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddAlert,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Report Hazard")
                }
                Button(
                    onClick = onFindSafeDetour,
                    colors = ButtonDefaults.buttonColors(containerColor = UmNavyPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.AltRoute,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Safe Detour")
                }
            }

            Text(
                text = "Updated ${formatRelativeMinutes(zone.lastUpdatedEpochMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
