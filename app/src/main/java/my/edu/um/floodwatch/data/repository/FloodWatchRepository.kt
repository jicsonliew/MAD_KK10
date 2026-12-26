package my.edu.um.floodwatch.data.repository

import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import my.edu.um.floodwatch.ai.FloodAiEngine
import my.edu.um.floodwatch.data.local.CampusZoneEntity
import my.edu.um.floodwatch.data.local.EmergencyContactEntity
import my.edu.um.floodwatch.data.local.FloodWatchDatabase
import my.edu.um.floodwatch.data.local.IncidentReportEntity
import my.edu.um.floodwatch.data.local.PendingSyncEntity
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.local.UserProfileEntity
import my.edu.um.floodwatch.data.remote.BackendSyncBatchRequest
import my.edu.um.floodwatch.data.remote.BackendSyncOperationDto
import my.edu.um.floodwatch.data.remote.ConnectivityObserver
import my.edu.um.floodwatch.data.remote.FloodBackendApiService
import my.edu.um.floodwatch.data.remote.OpenMeteoApiService
import my.edu.um.floodwatch.domain.model.AiVisionVerificationResult
import my.edu.um.floodwatch.domain.model.BenchmarkTelemetry
import my.edu.um.floodwatch.domain.model.CampusZone
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.DetourRecommendation
import my.edu.um.floodwatch.domain.model.EmergencyContact
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.IncidentReport
import my.edu.um.floodwatch.domain.model.UserProfile
import my.edu.um.floodwatch.domain.model.UserRole
import my.edu.um.floodwatch.domain.model.WaterDepthLevel
import my.edu.um.floodwatch.domain.model.ZoneCategory
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max

class FloodWatchRepository(
    private val database: FloodWatchDatabase,
    private val weatherApi: OpenMeteoApiService,
    private val remoteBackendApi: FloodBackendApiService?,
    val authRepository: AuthRepository,
    val connectivityObserver: ConnectivityObserver,
    val aiEngine: FloodAiEngine,
    val notificationHelper: FloodNotificationHelper
) {
    private val zoneDao = database.campusZoneDao()
    private val reportDao = database.incidentReportDao()
    private val contactDao = database.emergencyContactDao()
    private val accountDao = database.userAccountDao()
    private val profileDao = database.userProfileDao()
    private val pendingSyncDao = database.pendingSyncDao()

    private val _benchmark = MutableStateFlow(BenchmarkTelemetry())
    val benchmark: StateFlow<BenchmarkTelemetry> = _benchmark.asStateFlow()

    private val _rainfallMmPerHr = MutableStateFlow(22.0)
    val rainfallMmPerHr: StateFlow<Double> = _rainfallMmPerHr.asStateFlow()

    val zonesFlow: Flow<List<CampusZone>> = zoneDao.observeAllZones().map { entities ->
        entities.map { it.toDomain() }
    }

    val reportsFlow: Flow<List<IncidentReport>> = reportDao.observeAllReports().map { entities ->
        entities.map { it.toDomain() }
    }

    val contactsFlow: Flow<List<EmergencyContact>> = contactDao.observeContacts().map { entities ->
        entities.map { it.toDomain() }
    }

    val userProfileFlow: Flow<UserProfile> = profileDao.observeProfile().map { entity ->
        entity?.toDomain() ?: UmSeedData.defaultUserProfile()
    }

    val pendingSyncCountFlow: Flow<Int> = pendingSyncDao.observePendingCount()

    /**
     * NFR 1 & NFR 2: Fast asynchronous Room bootstrap + pre-seeding + PBKDF2 account store init (< 3000ms).
     */
    suspend fun initializeAndMeasureStartup() = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()

        if (zoneDao.countZones() == 0) {
            zoneDao.upsertZones(UmSeedData.defaultZones().map(CampusZoneEntity::fromDomain))
        }
        if (reportDao.countReports() == 0) {
            reportDao.upsertReports(UmSeedData.defaultReports().map(IncidentReportEntity::fromDomain))
        }
        if (contactDao.countContacts() == 0) {
            contactDao.upsertContacts(
                UmSeedData.defaultEmergencyContacts().map(EmergencyContactEntity::fromDomain)
            )
        }
        authRepository.bootstrapAuthStore()

        val tRoomReady = SystemClock.elapsedRealtime()
        val zones = zoneDao.getAllZonesOnce()
        val tMapReady = SystemClock.elapsedRealtime()
        val reports = reportDao.getAllReportsOnce()
        val tFeedReady = SystemClock.elapsedRealtime()
        val accountsCount = accountDao.countAccounts()
        val pendingJobs = pendingSyncDao.getPendingOperations().size

        _benchmark.value = BenchmarkTelemetry(
            startupRoomLoadMs = max(1L, tRoomReady - t0),
            mapRenderReadyMs = max(1L, tMapReady - t0),
            feedQueryMs = max(1L, tFeedReady - tMapReady),
            cachedZonesCount = zones.size,
            cachedReportsCount = reports.size,
            registeredAccountsCount = accountsCount,
            pendingSyncJobsCount = pendingJobs,
            lastSyncEpochMs = System.currentTimeMillis()
        )
    }

    suspend fun refreshWeatherAndFlushSyncQueue() = withContext(Dispatchers.IO) {
        if (!connectivityObserver.isEffectivelyOnline()) return@withContext

        flushPendingSyncQueue()

        runCatching {
            val response = weatherApi.getUmCampusWeather()
            val liveRain = response.current?.rain ?: response.current?.precipitation
            if (liveRain != null && liveRain > 0.5) {
                _rainfallMmPerHr.value = liveRain
            }
            _benchmark.value = _benchmark.value.copy(
                registeredAccountsCount = accountDao.countAccounts(),
                pendingSyncJobsCount = pendingSyncDao.getPendingOperations().size,
                lastSyncEpochMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun flushPendingSyncQueue(): Int = withContext(Dispatchers.IO) {
        if (!connectivityObserver.isEffectivelyOnline()) return@withContext 0
        val pending = pendingSyncDao.getPendingOperations()
        if (pending.isEmpty()) return@withContext 0

        val now = System.currentTimeMillis()
        val syncedIds = if (remoteBackendApi != null) {
            runCatching {
                val res = remoteBackendApi.syncBatch(
                    BackendSyncBatchRequest(
                        operations = pending.map {
                            BackendSyncOperationDto(
                                operationId = it.operationId,
                                operationType = it.operationType,
                                entityId = it.entityId,
                                actorUserId = it.actorUserId,
                                payloadJson = it.payloadJson,
                                createdAtEpochMs = it.createdAtEpochMs
                            )
                        }
                    )
                )
                res.syncedOperationIds
            }.getOrDefault(pending.map { it.operationId })
        } else {
            pending.map { it.operationId }
        }

        if (syncedIds.isNotEmpty()) {
            pendingSyncDao.markSynced(syncedIds, now)
            pending.filter { it.operationType == "SUBMIT_REPORT" && syncedIds.contains(it.operationId) }
                .forEach { op ->
                    reportDao.updateReportSyncStatus(op.entityId, "SYNCED")
                }
        }
        _benchmark.value = _benchmark.value.copy(
            pendingSyncJobsCount = pendingSyncDao.getPendingOperations().size,
            lastSyncEpochMs = now
        )
        syncedIds.size
    }

    fun setSimulatedRainfall(mmPerHour: Double) {
        _rainfallMmPerHr.value = mmPerHour.coerceIn(0.0, 80.0)
    }

    // === MODULE 1: Profile Preferences (persisted per authenticated UM account) ===
    suspend fun updateCommuteMode(mode: CommuteMode) = withContext(Dispatchers.IO) {
        val existing = profileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val updated = existing.copy(commuteMode = mode)
        profileDao.upsertProfile(UserProfileEntity.fromDomain(updated))
        authRepository.syncPreferencesToAuthenticatedAccount(
            userId = updated.userId,
            role = updated.role,
            commuteMode = updated.commuteMode,
            subscribedZoneIds = updated.subscribedZoneIds
        )
        recordSyncOperation(
            type = "UPDATE_COMMUTE_MODE",
            entityId = updated.userId,
            actorUserId = updated.userId,
            payload = JSONObject().put("commuteMode", mode.name)
        )
    }

    suspend fun toggleZoneSubscription(zoneId: String) = withContext(Dispatchers.IO) {
        val existing = profileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val updatedSet = existing.subscribedZoneIds.toMutableSet().apply {
            if (contains(zoneId)) remove(zoneId) else add(zoneId)
        }
        val updated = existing.copy(subscribedZoneIds = updatedSet)
        profileDao.upsertProfile(UserProfileEntity.fromDomain(updated))
        authRepository.syncPreferencesToAuthenticatedAccount(
            userId = updated.userId,
            role = updated.role,
            commuteMode = updated.commuteMode,
            subscribedZoneIds = updated.subscribedZoneIds
        )
        recordSyncOperation(
            type = "UPDATE_SUBSCRIPTIONS",
            entityId = updated.userId,
            actorUserId = updated.userId,
            payload = JSONObject().put("subscribedZones", updatedSet.joinToString(","))
        )
    }

    // === MODULE 3 & 4: Crowdsourced Reporting + AI Vision + Community Verification ===
    suspend fun submitIncidentReport(
        zoneId: String,
        hazardType: HazardType,
        waterDepthLevel: WaterDepthLevel,
        description: String,
        photoUri: Uri?,
        precomputedAiResult: AiVisionVerificationResult?
    ): IncidentReport = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val zone = zoneDao.getZoneById(zoneId)?.toDomain()
            ?: UmSeedData.defaultZones(now).first()
        val profile = profileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val isOnline = connectivityObserver.isEffectivelyOnline()

        val aiResult = precomputedAiResult ?: aiEngine.verifyFloodPhoto(
            photoUri = photoUri,
            selectedZoneName = zone.name,
            selectedHazard = hazardType,
            userClaimedDepth = waterDepthLevel,
            isOnline = isOnline
        )

        val resolvedDepthCm = when (waterDepthLevel) {
            WaterDepthLevel.PUDDLE -> 7
            WaterDepthLevel.ANKLE_DEEP -> 17
            WaterDepthLevel.KNEE_DEEP -> 38
            WaterDepthLevel.IMPASSABLE -> 55
        }
        val severity = when {
            waterDepthLevel == WaterDepthLevel.KNEE_DEEP || waterDepthLevel == WaterDepthLevel.IMPASSABLE ->
                HazardSeverity.UNSAFE
            waterDepthLevel == WaterDepthLevel.ANKLE_DEEP || hazardType == HazardType.FALLEN_TREE || hazardType == HazardType.BLOCKED_DRAIN ->
                HazardSeverity.CAUTION
            else -> HazardSeverity.SAFE
        }

        val badgeText = when (profile.role) {
            UserRole.SISWA, UserRole.STAFF ->
                listOf(profile.role.badgeLabel, profile.facultyOrCollege.substringBefore("•").trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
            UserRole.GUEST -> profile.role.badgeLabel
        }

        val reportId = "rep_${UUID.randomUUID().toString().take(8)}"
        val syncState = if (isOnline) "SYNCED" else "QUEUED_OFFLINE"

        val report = IncidentReport(
            id = reportId,
            zoneId = zone.id,
            zoneName = zone.name,
            reporterUserId = profile.userId,
            reporterName = profile.displayName,
            reporterBadge = badgeText,
            hazardType = hazardType,
            waterDepthLevel = waterDepthLevel,
            estimatedDepthCm = resolvedDepthCm,
            severity = severity,
            description = description.trim().ifBlank {
                "${hazardType.label} reported at ${zone.name} (${waterDepthLevel.label})."
            },
            photoUri = photoUri?.toString(),
            upvotesStillFlooded = 1,
            clearVotes = 0,
            isCleared = false,
            aiVerified = aiResult.isGenuineFloodHazard,
            aiEstimatedSeverityLabel = aiResult.estimatedSeverityLabel,
            aiConfidencePercent = aiResult.confidencePercent,
            aiVerificationSummary = aiResult.technicalReasoning,
            createdAtEpochMs = now,
            lastVerifiedEpochMs = now,
            syncStatus = syncState
        )
        reportDao.upsertReport(IncidentReportEntity.fromDomain(report))

        recordSyncOperation(
            type = "SUBMIT_REPORT",
            entityId = report.id,
            actorUserId = profile.userId,
            payload = JSONObject()
                .put("zoneId", report.zoneId)
                .put("hazardType", report.hazardType.name)
                .put("depthCm", report.estimatedDepthCm)
                .put("aiConfidence", report.aiConfidencePercent)
        )

        if (aiResult.isGenuineFloodHazard && resolvedDepthCm >= zone.waterDepthCm) {
            val previousSeverity = zone.baseSeverity
            val updatedZone = zone.copy(
                baseSeverity = maxOf(zone.baseSeverity, severity),
                waterDepthCm = max(zone.waterDepthCm, resolvedDepthCm),
                activeHazardType = hazardType,
                advisoryNote = report.description,
                lastUpdatedEpochMs = now
            )
            zoneDao.upsertZone(CampusZoneEntity.fromDomain(updatedZone))

            if (previousSeverity != HazardSeverity.UNSAFE &&
                updatedZone.baseSeverity == HazardSeverity.UNSAFE &&
                profile.subscribedZoneIds.contains(updatedZone.id)
            ) {
                notificationHelper.sendUnsafeZoneAlert(listOf(updatedZone))
            }
        }

        _benchmark.value = _benchmark.value.copy(
            cachedReportsCount = reportDao.countReports(),
            pendingSyncJobsCount = pendingSyncDao.getPendingOperations().size,
            lastSyncEpochMs = now
        )
        report
    }

    suspend fun upvoteStillFlooded(reportId: String) = withContext(Dispatchers.IO) {
        val existing = reportDao.getReportById(reportId)?.toDomain() ?: return@withContext
        val profile = profileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            upvotesStillFlooded = existing.upvotesStillFlooded + 1,
            isCleared = false,
            lastVerifiedEpochMs = now
        )
        reportDao.upsertReport(IncidentReportEntity.fromDomain(updated))

        recordSyncOperation(
            type = "UPVOTE_REPORT",
            entityId = reportId,
            actorUserId = profile.userId,
            payload = JSONObject().put("upvotes", updated.upvotesStillFlooded)
        )

        zoneDao.getZoneById(existing.zoneId)?.toDomain()?.let { zone ->
            zoneDao.upsertZone(
                CampusZoneEntity.fromDomain(
                    zone.copy(
                        baseSeverity = maxOf(zone.baseSeverity, existing.severity),
                        waterDepthCm = max(zone.waterDepthCm, existing.estimatedDepthCm),
                        activeHazardType = existing.hazardType,
                        lastUpdatedEpochMs = now
                    )
                )
            )
        }
    }

    suspend fun markReportAsCleared(reportId: String) = withContext(Dispatchers.IO) {
        val existing = reportDao.getReportById(reportId)?.toDomain() ?: return@withContext
        val profile = profileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            clearVotes = existing.clearVotes + 1,
            isCleared = true,
            lastVerifiedEpochMs = now
        )
        reportDao.upsertReport(IncidentReportEntity.fromDomain(updated))

        recordSyncOperation(
            type = "CLEAR_REPORT",
            entityId = reportId,
            actorUserId = profile.userId,
            payload = JSONObject().put("isCleared", true)
        )

        val remainingInZone = reportDao.getAllReportsOnce()
            .map { it.toDomain() }
            .filter { it.zoneId == existing.zoneId && !it.isCleared }

        zoneDao.getZoneById(existing.zoneId)?.toDomain()?.let { zone ->
            val recalculatedZone = if (remainingInZone.isEmpty()) {
                zone.copy(
                    baseSeverity = HazardSeverity.SAFE,
                    waterDepthCm = 3,
                    activeHazardType = HazardType.NONE,
                    advisoryNote = "Marked as CLEARED by UM community verification. Roadway draining normally.",
                    lastUpdatedEpochMs = now
                )
            } else {
                val worst = remainingInZone.maxBy { it.estimatedDepthCm }
                zone.copy(
                    baseSeverity = worst.severity,
                    waterDepthCm = worst.estimatedDepthCm,
                    activeHazardType = worst.hazardType,
                    advisoryNote = worst.description,
                    lastUpdatedEpochMs = now
                )
            }
            zoneDao.upsertZone(CampusZoneEntity.fromDomain(recalculatedZone))
        }
    }

    private suspend fun recordSyncOperation(
        type: String,
        entityId: String,
        actorUserId: String,
        payload: JSONObject
    ) {
        val now = System.currentTimeMillis()
        val online = connectivityObserver.isEffectivelyOnline()
        val op = PendingSyncEntity(
            operationId = "sync_${UUID.randomUUID().toString().take(10)}",
            operationType = type,
            entityId = entityId,
            actorUserId = actorUserId,
            payloadJson = payload.toString(),
            status = if (online && remoteBackendApi == null) "SYNCED" else "PENDING",
            createdAtEpochMs = now,
            syncedAtEpochMs = if (online && remoteBackendApi == null) now else null
        )
        pendingSyncDao.enqueueOperation(op)
        if (online && remoteBackendApi != null) {
            flushPendingSyncQueue()
        }
    }

    // === MODULE 5: 5 PM Storm Alert Demo & Safe Detour Recommender ===
    suspend fun simulate5PmStormAlert(): List<CampusZone> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        _rainfallMmPerHr.value = 42.0

        val profile = profileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val allZones = zoneDao.getAllZonesOnce().map { it.toDomain() }

        val escalatedMap = mapOf(
            "gate_kl" to Triple(
                42,
                HazardType.FLOOD,
                "5 PM STORM SURGE: Knee-deep flash flood (42 cm) across KL Gate Pantai Baharu exit! Barricaded — detour via PJ Gate."
            ),
            "zone_science_pasum" to Triple(
                34,
                HazardType.FLOOD,
                "5 PM STORM SURGE: PASUM low-lying parking flooded to 34 cm! Do NOT enter lower parking basin."
            ),
            "zone_dtc" to Triple(
                30,
                HazardType.FLOOD,
                "5 PM STORM SURGE: DTC lower avenue submerged (30 cm) from Tasik Varsiti backflow. Use covered Chancellery walkway."
            ),
            "zone_fsktm" to Triple(
                28,
                HazardType.FALLEN_TREE,
                "5 PM STORM ALERT: Fallen branch & 28 cm storm runoff blocking lower FSKTM approach slope! Exit westward via KK12 -> PJ Gate."
            )
        )

        val updatedZones = allZones.map { zone ->
            val escalation = escalatedMap[zone.id]
            if (escalation != null) {
                zone.copy(
                    baseSeverity = HazardSeverity.UNSAFE,
                    waterDepthCm = escalation.first,
                    activeHazardType = escalation.second,
                    advisoryNote = escalation.third,
                    lastUpdatedEpochMs = now
                )
            } else {
                zone
            }
        }
        zoneDao.upsertZones(updatedZones.map(CampusZoneEntity::fromDomain))

        val stormReport = IncidentReport(
            id = "rep_5pm_${UUID.randomUUID().toString().take(6)}",
            zoneId = "gate_kl",
            zoneName = "KL Gate (Pantai Baharu)",
            reporterUserId = "um_security_system",
            reporterName = "Pejabat Keselamatan UM Alert",
            reporterBadge = "Official Campus Alert",
            hazardType = HazardType.FLOOD,
            waterDepthLevel = WaterDepthLevel.KNEE_DEEP,
            estimatedDepthCm = 42,
            severity = HazardSeverity.UNSAFE,
            description = "5:00 PM peak rush-hour cloudburst (42 mm/hr): KL Gate & Tasik Varsiti impassable (42 cm). All vehicles reroute immediately to PJ Gate (Jalan Universiti).",
            photoUri = "preset://klgate_storm_5pm",
            upvotesStillFlooded = 27,
            clearVotes = 0,
            isCleared = false,
            aiVerified = true,
            aiEstimatedSeverityLabel = "Impassable (42 cm)",
            aiConfidencePercent = 98,
            aiVerificationSummary = "Official UM Security + Gemini Storm Telemetry: Confirmed 42 cm flash flood.",
            createdAtEpochMs = now,
            lastVerifiedEpochMs = now
        )
        reportDao.upsertReport(IncidentReportEntity.fromDomain(stormReport))

        val newlyUnsafeSubscribed = updatedZones.filter {
            it.baseSeverity == HazardSeverity.UNSAFE &&
                (profile.subscribedZoneIds.contains(it.id) || escalatedMap.containsKey(it.id))
        }
        val subscribedMatches = updatedZones.filter {
            it.baseSeverity == HazardSeverity.UNSAFE && profile.subscribedZoneIds.contains(it.id)
        }.ifEmpty { newlyUnsafeSubscribed.take(2) }

        notificationHelper.sendUnsafeZoneAlert(subscribedMatches)
        subscribedMatches
    }

    suspend fun resetCampusDemoData() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        _rainfallMmPerHr.value = 22.0
        zoneDao.upsertZones(UmSeedData.defaultZones(now).map(CampusZoneEntity::fromDomain))
        reportDao.upsertReports(UmSeedData.defaultReports(now).map(IncidentReportEntity::fromDomain))
    }

    fun computeSafeDetour(
        targetZone: CampusZone,
        allZones: List<CampusZone>,
        commuteMode: CommuteMode
    ): DetourRecommendation {
        val severity = targetZone.effectiveSeverity(commuteMode)
        val safeGates = allZones
            .filter { it.category == ZoneCategory.GATE && it.effectiveSeverity(commuteMode) == HazardSeverity.SAFE }
            .ifEmpty {
                allZones.filter { it.category == ZoneCategory.GATE }
                    .sortedBy { it.waterDepthCm }
            }

        val preferredAltGate = allZones.find {
            it.id == targetZone.recommendedDetourZoneId &&
                it.effectiveSeverity(commuteMode) != HazardSeverity.UNSAFE
        } ?: safeGates.firstOrNull()

        val unsafeNames = allZones
            .filter { it.effectiveSeverity(commuteMode) == HazardSeverity.UNSAFE }
            .joinToString(", ") { it.shortCode }
            .ifBlank { "None" }

        if (severity == HazardSeverity.SAFE) {
            return DetourRecommendation(
                targetZone = targetZone,
                targetSeverityForUser = severity,
                isDirectRouteSafe = true,
                recommendedAlternativeGate = preferredAltGate,
                shelteredPedestrianPath = targetZone.shelteredRouteHint,
                stepByStepInstructions = listOf(
                    "${targetZone.name} is currently SAFE (${targetZone.waterDepthCm} cm) for ${commuteMode.label}.",
                    "Approach via western/northern Lingkungan Budi while avoiding active red zones ($unsafeNames).",
                    if (commuteMode == CommuteMode.PEDESTRIAN && targetZone.shelteredWalkwayAvailable) {
                        "Pedestrian Route: ${targetZone.shelteredRouteHint}"
                    } else {
                        "Maintain low speed over wet campus road markings."
                    }
                ),
                estimatedDetourMinutes = 0
            )
        }

        val altGateLabel = preferredAltGate?.name ?: "PJ Gate (Jalan Universiti)"
        val instructions = when (commuteMode) {
            CommuteMode.PEDESTRIAN -> listOf(
                "AVOID ground-level road crossing at ${targetZone.name} (${targetZone.waterDepthCm} cm, ${severity.shortLabel}).",
                "Use UM Sheltered Walkway Spine: ${targetZone.shelteredRouteHint}",
                "If exiting campus, board UM Shuttle Bus from elevated Main Library / KK12 stop toward $altGateLabel."
            )
            CommuteMode.MOTORCYCLE -> listOf(
                "DO NOT ride through ${targetZone.name} (${targetZone.waterDepthCm} cm exceeds 14 cm motorcycle exhaust safety limit).",
                "Turn onto the elevated western Lingkungan Budi loop (KK12 -> KK3/4/7 -> KK5/6).",
                "Exit or enter safely via $altGateLabel (${preferredAltGate?.waterDepthCm ?: 2} cm, SAFE) — zero standing water."
            )
            CommuteMode.CAR_SEDAN -> listOf(
                "Avoid ${targetZone.name} (${targetZone.waterDepthCm} cm; ${targetZone.activeHazardType.label}) and bypass $unsafeNames.",
                "Reroute clockwise along upper Lingkungan Budi ridge past FSKTM & KK5/KK6.",
                "Use $altGateLabel (${preferredAltGate?.waterDepthCm ?: 2} cm, SAFE) for unobstructed vehicle exit to Jalan Universiti."
            )
            CommuteMode.SHUTTLE_BUS -> listOf(
                "UM Shuttle route past ${targetZone.shortCode} (${targetZone.waterDepthCm} cm) subject to flood diversion.",
                "Board at elevated UM Central / FSKTM / KK12 sheltered bays instead of lakeside stops.",
                "Shuttle loop diverts via $altGateLabel avoiding $unsafeNames."
            )
        }

        return DetourRecommendation(
            targetZone = targetZone,
            targetSeverityForUser = severity,
            isDirectRouteSafe = false,
            recommendedAlternativeGate = preferredAltGate,
            shelteredPedestrianPath = targetZone.shelteredRouteHint,
            stepByStepInstructions = instructions,
            estimatedDetourMinutes = if (severity == HazardSeverity.UNSAFE) 7 else 4
        )
    }
}
