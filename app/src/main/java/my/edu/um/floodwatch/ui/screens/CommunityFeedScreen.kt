package my.edu.um.floodwatch.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import my.edu.um.floodwatch.domain.model.AiVisionVerificationResult
import my.edu.um.floodwatch.domain.model.CampusZone
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.FeedSortOption
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.IncidentReport
import my.edu.um.floodwatch.domain.model.WaterDepthLevel
import my.edu.um.floodwatch.ui.components.AiVerificationBadge
import my.edu.um.floodwatch.ui.components.HazardBadge
import my.edu.um.floodwatch.ui.components.PassabilityIndicatorRow
import my.edu.um.floodwatch.ui.components.ReportPhotoPreview
import my.edu.um.floodwatch.ui.components.formatRelativeMinutes
import my.edu.um.floodwatch.ui.theme.SafeGreenBg
import my.edu.um.floodwatch.ui.theme.SafeGreenBorder
import my.edu.um.floodwatch.ui.theme.SafeGreenText
import my.edu.um.floodwatch.ui.theme.UmGoldAccent
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityFeedScreen(
    uiState: FloodWatchUiState,
    initialReportZoneId: String?,
    onConsumeInitialReportZone: () -> Unit,
    onSetSortOption: (FeedSortOption) -> Unit,
    onSetFilterZone: (String?) -> Unit,
    onUpvoteStillFlooded: (String) -> Unit,
    onMarkAsCleared: (String) -> Unit,
    onVerifyPhoto: (Uri?, String, HazardType, WaterDepthLevel) -> Unit,
    onClearPhotoVerification: () -> Unit,
    onSubmitReport: (String, HazardType, WaterDepthLevel, String, Uri?) -> Unit
) {
    val canContribute = uiState.profile.isLoggedIn && uiState.profile.isEmailVerified && !uiState.profile.isDemoAccount
    var showReportSheet by rememberSaveable { mutableStateOf(false) }
    var preselectedZoneId by rememberSaveable {
        mutableStateOf(uiState.selectedZoneId ?: "gate_kl")
    }

    LaunchedEffect(initialReportZoneId) {
        if (!initialReportZoneId.isNullOrBlank()) {
            preselectedZoneId = initialReportZoneId
            showReportSheet = true
            onConsumeInitialReportZone()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(
                                text = "Live UM Incident Feed",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${uiState.reports.count { !it.isCleared }} active hazards • Community & AI Vision verified",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // FR3.3 Sortable by Recency & Proximity / Subscribed Zone
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FeedSortOption.entries.forEach { option ->
                            val selected = uiState.feedSortOption == option
                            FilterChip(
                                selected = selected,
                                onClick = { onSetSortOption(option) },
                                label = { Text("Sort: ${option.label}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = UmNavyPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    // Zone Filter Strip
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = uiState.feedFilterZoneId == null,
                            onClick = { onSetFilterZone(null) },
                            label = { Text("All UM Zones") }
                        )
                        uiState.zones.take(8).forEach { zone ->
                            FilterChip(
                                selected = uiState.feedFilterZoneId == zone.id,
                                onClick = {
                                    onSetFilterZone(
                                        if (uiState.feedFilterZoneId == zone.id) null else zone.id
                                    )
                                },
                                label = { Text(zone.shortCode) }
                            )
                        }
                    }
                }
            }

            items(uiState.sortedReports, key = { it.id }) { report ->
                IncidentReportCard(
                    report = report,
                    activeCommuteMode = uiState.profile.commuteMode,
                    isSubscribedZone = uiState.profile.subscribedZoneIds.contains(report.zoneId),
                    canContribute = canContribute,
                    onUpvoteStillFlooded = { onUpvoteStillFlooded(report.id) },
                    onMarkAsCleared = { onMarkAsCleared(report.id) }
                )
            }
        }

        if (canContribute) {
            ExtendedFloatingActionButton(
                onClick = {
                    onClearPhotoVerification()
                    showReportSheet = true
                },
                containerColor = UmNavyPrimary,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.AddAPhoto, contentDescription = null) },
                text = { Text("Report Flood / Hazard") },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }

    if (showReportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReportSheet = false },
            sheetState = sheetState
        ) {
            ReportIncidentFormSheet(
                zones = uiState.zones,
                initialZoneId = preselectedZoneId,
                aiVerification = uiState.activePhotoVerification,
                isVerifyingPhoto = uiState.isVerifyingPhoto,
                onVerifyPhoto = onVerifyPhoto,
                onSubmit = { zoneId, hazard, depth, desc, uri ->
                    onSubmitReport(zoneId, hazard, depth, desc, uri)
                    showReportSheet = false
                },
                onCancel = { showReportSheet = false }
            )
        }
    }
}

@Composable
private fun IncidentReportCard(
    report: IncidentReport,
    activeCommuteMode: CommuteMode,
    isSubscribedZone: Boolean,
    canContribute: Boolean,
    onUpvoteStillFlooded: () -> Unit,
    onMarkAsCleared: () -> Unit
) {
    val effectiveSeverity = if (report.isCleared) HazardSeverity.SAFE else report.severity

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (report.isCleared) Color(0xFFF8FAFC) else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (report.isCleared) 0.dp else 2.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (report.isCleared) SafeGreenBorder else Color(0xFFCBD5E1)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = report.zoneName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSubscribedZone) {
                            Surface(
                                color = Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "SUBSCRIBED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = UmNavyDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${report.reporterName} (${report.reporterBadge}) • Updated ${formatRelativeMinutes(report.lastVerifiedEpochMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HazardBadge(severity = effectiveSeverity, compact = true)
            }

            // FR4.1 AI Photo Verification Badge + Offline Sync Queue Status
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AiVerificationBadge(
                    verified = report.aiVerified,
                    confidencePercent = report.aiConfidencePercent,
                    severityLabel = if (report.isCleared) "Cleared by Community" else report.aiEstimatedSeverityLabel
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = when (report.aiVerificationSource) {
                            "GEMINI_API" -> "Gemini API · client-side"
                            "LOCAL_HEURISTIC" -> "Local heuristic"
                            "DEMO_DATA" -> "Demo data"
                            else -> "Unverified"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
                if (report.isDemoData) {
                    Surface(color = Color(0xFFFFF1D6), shape = RoundedCornerShape(8.dp)) {
                        Text("DEMO", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                    }
                }
                if (report.syncStatus == "QUEUED_OFFLINE") {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, UmGoldAccent),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "QUEUED OFFLINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = UmNavyDark,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                } else if (report.syncStatus == "PENDING") {
                    Surface(color = Color(0xFFFFF1D6), shape = RoundedCornerShape(8.dp)) {
                        Text("PENDING SYNC", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                    }
                }
            }

            if (report.photoIsDeviceLocal && report.photoUri == null) {
                Text(
                    text = "Photo is stored only on the reporter's device and is unavailable here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                ReportPhotoPreview(
                    photoUri = report.photoUri,
                    hazardType = report.hazardType,
                    waterDepthCm = if (report.isCleared) 2 else report.estimatedDepthCm,
                    zoneName = report.zoneName
                )
            }

            Text(
                text = report.description,
                style = MaterialTheme.typography.bodyLarge
            )

            Text(
                text = report.aiVerificationSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!report.isCleared) {
                PassabilityIndicatorRow(
                    passability = report.passability,
                    activeCommuteMode = activeCommuteMode,
                    waterDepthCm = report.estimatedDepthCm
                )
            } else {
                Surface(
                    color = SafeGreenBg,
                    border = BorderStroke(1.dp, SafeGreenBorder),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "RESOLVED: ${report.clearVotes} clear votes exceeded Still Flooded votes.",
                        style = MaterialTheme.typography.labelMedium,
                        color = SafeGreenText,
                        modifier = Modifier.padding(9.dp)
                    )
                }
            }

            // FR3.2: Community Verification Actions ("Upvote / Still Flooded" and "Mark as Cleared")
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onUpvoteStillFlooded,
                    enabled = canContribute,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = UmNavyPrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.15f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ThumbUp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Still Flooded (${report.upvotesStillFlooded})",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                OutlinedButton(
                    onClick = onMarkAsCleared,
                    enabled = canContribute && !report.isCleared,
                    border = BorderStroke(1.dp, SafeGreenBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircleOutline,
                        contentDescription = null,
                        tint = SafeGreenText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (report.isCleared) "Cleared" else "Mark Cleared",
                        style = MaterialTheme.typography.labelMedium,
                        color = SafeGreenText
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReportIncidentFormSheet(
    zones: List<CampusZone>,
    initialZoneId: String,
    aiVerification: AiVisionVerificationResult?,
    isVerifyingPhoto: Boolean,
    onVerifyPhoto: (Uri?, String, HazardType, WaterDepthLevel) -> Unit,
    onSubmit: (String, HazardType, WaterDepthLevel, String, Uri?) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var selectedZoneId by rememberSaveable {
        mutableStateOf(zones.find { it.id == initialZoneId }?.id ?: zones.firstOrNull()?.id.orEmpty())
    }
    var zoneDropdownExpanded by remember { mutableStateOf(false) }
    var selectedHazard by rememberSaveable { mutableStateOf(HazardType.FLOOD) }
    var selectedDepth by rememberSaveable { mutableStateOf(WaterDepthLevel.ANKLE_DEEP) }
    var description by rememberSaveable { mutableStateOf("") }
    var photoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val selectedZone = zones.find { it.id == selectedZoneId } ?: zones.firstOrNull()

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            photoUriString = uri.toString()
            onVerifyPhoto(uri, selectedZoneId, selectedHazard, selectedDepth)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            photoUriString = captured.toString()
            onVerifyPhoto(captured, selectedZoneId, selectedHazard, selectedDepth)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(
            text = "Submit UM Campus Hazard Report",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Photos are verified by Gemini Vision AI (or offline pixel-CV fallback) to prevent spam.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // FR3.1 Auto / Selectable UM Location Tag
        ExposedDropdownMenuBox(
            expanded = zoneDropdownExpanded,
            onExpandedChange = { zoneDropdownExpanded = !zoneDropdownExpanded }
        ) {
            OutlinedTextField(
                value = selectedZone?.name ?: "Select UM Location",
                onValueChange = {},
                readOnly = true,
                label = { Text("UM Campus Location Tag (Auto-GPS / Selectable)") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = zoneDropdownExpanded)
                },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = zoneDropdownExpanded,
                onDismissRequest = { zoneDropdownExpanded = false }
            ) {
                zones.forEach { zone ->
                    DropdownMenuItem(
                        text = { Text("${zone.name} (${zone.shortCode})") },
                        onClick = {
                            selectedZoneId = zone.id
                            zoneDropdownExpanded = false
                        }
                    )
                }
            }
        }

        // FR3.1 Hazard Type Selector (Flood, Fallen Tree, Blocked Drain, Slow-Draining)
        Text(
            text = "Hazard Type",
            style = MaterialTheme.typography.titleSmall
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                HazardType.FLOOD,
                HazardType.FALLEN_TREE,
                HazardType.BLOCKED_DRAIN,
                HazardType.SLOW_DRAINING
            ).forEach { type ->
                FilterChip(
                    selected = selectedHazard == type,
                    onClick = { selectedHazard = type },
                    label = { Text(type.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = UmNavyPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // FR3.1 Estimated Water Depth (Ankle-deep, Knee-deep, Impassable + Puddle)
        Text(
            text = "Estimated Water Depth",
            style = MaterialTheme.typography.titleSmall
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                WaterDepthLevel.ANKLE_DEEP,
                WaterDepthLevel.KNEE_DEEP,
                WaterDepthLevel.IMPASSABLE,
                WaterDepthLevel.PUDDLE
            ).forEach { depth ->
                FilterChip(
                    selected = selectedDepth == depth,
                    onClick = {
                        selectedDepth = depth
                        val currentUri = photoUriString?.let(Uri::parse)
                        if (currentUri != null) {
                            onVerifyPhoto(currentUri, selectedZoneId, selectedHazard, depth)
                        }
                    },
                    label = { Text(depth.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = UmNavyPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // FR3.1 Camera / Gallery Photo Upload + Emulator Sample Flood Photo Generator
        Text(
            text = "Flood Evidence Photo (Camera / Gallery)",
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = {
                    val uri = createTempImageUri(context)
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Camera")
            }
            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Gallery")
            }
        }

        OutlinedButton(
            onClick = {
                val sampleUri = generateDemoFloodPhotoUri(context, selectedDepth)
                photoUriString = sampleUri.toString()
                onVerifyPhoto(sampleUri, selectedZoneId, selectedHazard, selectedDepth)
            },
            border = BorderStroke(1.dp, UmGoldAccent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = UmNavyPrimary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Use Sample UM Flood Photo (Instant AI Vision Demo)")
        }

        if (!photoUriString.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
            ) {
                AsyncImage(
                    model = photoUriString,
                    contentDescription = "Selected flood report photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // FR4.1 AI Photo Verification Result Card
        if (isVerifyingPhoto) {
            Surface(
                color = Color(0xFFEFF6FF),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Analyzing floodwater surface & depth with AI Vision...",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        } else if (aiVerification != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (aiVerification.isGenuineFloodHazard) Color(0xFFEFF6FF) else Color(0xFFFEF3C7)
                ),
                border = BorderStroke(
                    1.5.dp,
                    if (aiVerification.isGenuineFloodHazard) Color(0xFF2563EB) else Color(0xFFD97706)
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = aiVerification.summaryBadgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = UmNavyDark,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = aiVerification.technicalReasoning,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Situation Note (e.g., Left lane submerged near bus stop)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    onSubmit(
                        selectedZoneId,
                        selectedHazard,
                        selectedDepth,
                        description,
                        photoUriString?.let(Uri::parse)
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = UmNavyPrimary),
                modifier = Modifier.weight(1.3f)
            ) {
                Text("Publish Verified Report")
            }
        }
    }
}

private fun createTempImageUri(context: Context): Uri {
    val dir = File(context.cacheDir, "flood_photos").apply { mkdirs() }
    val file = File(dir, "um_capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
}

/**
 * Generates a realistic synthetic wet-asphalt + muddy-runoff bitmap in cache so emulator demos
 * without preloaded gallery images can exercise the full Bitmap -> Gemini Vision / pixel-CV pipeline.
 */
private fun generateDemoFloodPhotoUri(context: Context, depthLevel: WaterDepthLevel): Uri {
    val width = 480
    val height = 320
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Overcast storm sky & asphalt road
    paint.color = AndroidColor.rgb(92, 104, 118)
    canvas.drawRect(0f, 0f, width.toFloat(), height * 0.42f, paint)
    paint.color = AndroidColor.rgb(66, 72, 80)
    canvas.drawRect(0f, height * 0.42f, width.toFloat(), height.toFloat(), paint)

    // Tropical campus foliage strip
    paint.color = AndroidColor.rgb(42, 98, 54)
    canvas.drawRect(0f, height * 0.30f, width.toFloat(), height * 0.44f, paint)

    // Muddy floodwater inundation proportional to selected depth
    val waterTop = when (depthLevel) {
        WaterDepthLevel.PUDDLE -> height * 0.72f
        WaterDepthLevel.ANKLE_DEEP -> height * 0.56f
        WaterDepthLevel.KNEE_DEEP, WaterDepthLevel.IMPASSABLE -> height * 0.44f
    }
    paint.color = AndroidColor.rgb(146, 102, 58)
    canvas.drawRect(0f, waterTop, width.toFloat(), height.toFloat(), paint)

    // Water surface specular ripples
    paint.color = AndroidColor.rgb(212, 216, 222)
    paint.strokeWidth = 4f
    canvas.drawLine(40f, waterTop + 22f, 390f, waterTop + 22f, paint)
    canvas.drawLine(80f, waterTop + 58f, 430f, waterTop + 58f, paint)

    val dir = File(context.cacheDir, "flood_photos").apply { mkdirs() }
    val outFile = File(dir, "um_sample_flood_${System.currentTimeMillis()}.jpg")
    FileOutputStream(outFile).use { out ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
    }
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        outFile
    )
}
