package my.edu.um.floodwatch.data.repository

import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.edu.um.floodwatch.ai.FloodAiEngine
import my.edu.um.floodwatch.data.local.CampusZoneEntity
import my.edu.um.floodwatch.data.local.EmergencyContactEntity
import my.edu.um.floodwatch.data.local.FloodWatchDatabase
import my.edu.um.floodwatch.data.local.IncidentReportEntity
import my.edu.um.floodwatch.data.local.PendingSyncEntity
import my.edu.um.floodwatch.data.local.ReportVoteEntity
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.local.UserProfileEntity
import my.edu.um.floodwatch.data.remote.ConnectivityObserver
import my.edu.um.floodwatch.data.remote.FirebaseDataSource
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

internal fun chooseConfirmedSafeGate(
    targetZone: CampusZone,
    allZones: List<CampusZone>,
    commuteMode: CommuteMode
): CampusZone? {
    val safeGates = allZones.filter {
        it.category == ZoneCategory.GATE && it.effectiveSeverity(commuteMode) == HazardSeverity.SAFE
    }
    return safeGates.firstOrNull { it.id == targetZone.recommendedDetourZoneId } ?: safeGates.firstOrNull()
}

class FloodWatchRepository(
    private val database: FloodWatchDatabase,
    private val weatherApi: OpenMeteoApiService,
    private val firebaseDataSource: FirebaseDataSource?,
    val authRepository: AuthRepository,
    val connectivityObserver: ConnectivityObserver,
    val aiEngine: FloodAiEngine,
    val notificationHelper: FloodNotificationHelper
) {
    companion object {
        private const val CLEAR_VOTE_THRESHOLD = 3
    }

    private val zoneDao = database.campusZoneDao()
    private val reportDao = database.incidentReportDao()
    private val contactDao = database.emergencyContactDao()
    private val accountDao = database.userAccountDao()
    private val profileDao = database.userProfileDao()
    private val pendingSyncDao = database.pendingSyncDao()
    private val reportVoteDao = database.reportVoteDao()
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationMonitorStarted = AtomicBoolean(false)

    private val syncCoordinator = ConnectivitySyncCoordinator(
        systemOnline = connectivityObserver.systemOnline,
        simulatedOffline = connectivityObserver.simulatedOffline,
        scope = repositoryScope,
        flush = ::flushPendingSyncQueueUnlocked
    )

    private val _benchmark = MutableStateFlow(BenchmarkTelemetry())
    val benchmark: StateFlow<BenchmarkTelemetry> = _benchmark.asStateFlow()

    private val _rainfallMmPerHr = MutableStateFlow(22.0)
    val rainfallMmPerHr: StateFlow<Double> = _rainfallMmPerHr.asStateFlow()

    private val remoteReportsFlow: Flow<List<IncidentReport>> = (
        firebaseDataSource?.observeReports() ?: flowOf(emptyList())
    )
        .onEach(::persistRemoteReports)
        .catch { emit(emptyList()) }
        .shareIn(repositoryScope, SharingStarted.Eagerly, replay = 1)

    val reportsFlow: Flow<List<IncidentReport>> = combine(
        reportDao.observeAllReports(),
        remoteReportsFlow
    ) { local, remote ->
        val localReports = local.map { it.toDomain() }
        val localById = localReports.associateBy(IncidentReport::id)
        val remoteReports = remote.map { mergeRemoteReportWithLocalState(it, localById[it.id]) }
        val remoteIds = remoteReports.mapTo(mutableSetOf(), IncidentReport::id)
        (localReports.filterNot { it.id in remoteIds } + remoteReports)
            .sortedWith(compareBy<IncidentReport> { it.isCleared }.thenByDescending { it.lastVerifiedEpochMs })
    }

    val zonesFlow: Flow<List<CampusZone>> = combine(
        zoneDao.observeAllZones().map { entities -> entities.map { it.toDomain() } },
        reportsFlow
    ) { baseZones, reports ->
        baseZones.map { zone ->
            val activeReport = reports.asSequence()
                .filter { it.zoneId == zone.id && !it.isCleared && !it.isDemoData }
                .maxByOrNull { it.estimatedDepthCm }
            if (activeReport == null) zone else zone.copy(
                baseSeverity = maxOf(zone.baseSeverity, activeReport.severity),
                waterDepthCm = max(zone.waterDepthCm, activeReport.estimatedDepthCm),
                activeHazardType = activeReport.hazardType,
                advisoryNote = activeReport.description,
                lastUpdatedEpochMs = max(zone.lastUpdatedEpochMs, activeReport.lastVerifiedEpochMs)
            )
        }
    }

    val contactsFlow: Flow<List<EmergencyContact>> = contactDao.observeContacts().map { entities ->
        entities.map { it.toDomain() }
    }

    val userProfileFlow: Flow<UserProfile> = profileDao.observeProfile().map { entity ->
        entity?.toDomain() ?: UmSeedData.defaultUserProfile()
    }

    val pendingSyncCountFlow: Flow<Int> = pendingSyncDao.observePendingCount()

    private suspend fun persistRemoteReports(reports: List<IncidentReport>) {
        if (reports.isEmpty()) return
        val mergedReports = reports.map { remote ->
            val local = reportDao.getReportById(remote.id)?.toDomain()
            mergeRemoteReportWithLocalState(remote, local)
        }
        reportDao.upsertReports(mergedReports.map(IncidentReportEntity::fromDomain))
    }

    private fun startRemoteUnsafeZoneNotificationMonitor() {
        if (firebaseDataSource == null || !notificationMonitorStarted.compareAndSet(false, true)) return
        val tracker = RemoteUnsafeTransitionTracker()
        repositoryScope.launch {
            combine(
                remoteReportsFlow,
                zoneDao.observeAllZones().map { entities -> entities.map { it.toDomain() } },
                userProfileFlow
            ) { reports, zones, profile -> Triple(reports, zones, profile) }
                .collect { (reports, zones, profile) ->
                    val newlyUnsafeSubscribedZones = tracker.update(
                        reports = reports,
                        baseZones = zones,
                        subscribedZoneIds = profile.subscribedZoneIds,
                        commuteMode = profile.commuteMode
                    )
                    if (newlyUnsafeSubscribedZones.isNotEmpty()) {
                        notificationHelper.sendUnsafeZoneAlert(newlyUnsafeSubscribedZones)
                    }
                }
        }
    }

    /** Measures Room bootstrap and separate local database reads. It does not measure Compose rendering. */
    suspend fun initializeAndMeasureStartup() = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()

        if (zoneDao.countZones() == 0) {
            zoneDao.upsertZones(UmSeedData.defaultZones().map(CampusZoneEntity::fromDomain))
        }
        if (reportDao.countReports() == 0 && firebaseDataSource == null) {
            reportDao.upsertReports(
                UmSeedData.defaultReports().map {
                    IncidentReportEntity.fromDomain(
                        it.copy(isDemoData = true, syncStatus = "DEMO", aiVerificationSource = "DEMO_DATA")
                    )
                }
            )
        } else if (reportDao.countReports() > 0) {
            val oldSeededReports = reportDao.getAllReportsOnce().filter {
                it.photoUri?.startsWith("preset://") == true
            }
            oldSeededReports.forEach { old ->
                reportDao.upsertReport(old.copy(isDemoData = true, syncStatus = "DEMO", aiVerificationSource = "DEMO_DATA"))
            }
        }
        if (contactDao.countContacts() == 0) {
            contactDao.upsertContacts(
                UmSeedData.defaultEmergencyContacts().map(EmergencyContactEntity::fromDomain)
            )
        }
        authRepository.bootstrapAuthStore()
        startRemoteUnsafeZoneNotificationMonitor()

        val tRoomReady = SystemClock.elapsedRealtime()
        val zones = zoneDao.getAllZonesOnce()
        val tMapReady = SystemClock.elapsedRealtime()
        val reports = reportDao.getAllReportsOnce()
        val tFeedReady = SystemClock.elapsedRealtime()
        val accountsCount = accountDao.countAccounts()
        val pendingJobs = pendingSyncDao.getPendingOperations().size

        _benchmark.value = BenchmarkTelemetry(
            startupInitializationMs = max(1L, tRoomReady - t0),
            mapDataQueryMs = max(1L, tMapReady - tRoomReady),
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

    suspend fun flushPendingSyncQueue(): Int = syncCoordinator.flushNow()

    private suspend fun flushPendingSyncQueueUnlocked(): Int = withContext(Dispatchers.IO) {
        if (!connectivityObserver.isEffectivelyOnline() || firebaseDataSource == null) return@withContext 0
        val pending = pendingSyncDao.getPendingOperations()
        if (pending.isEmpty()) return@withContext 0
        val now = System.currentTimeMillis()
        var syncedCount = 0
        for (operation in pending) {
            if (firebaseDataSource.currentUser?.uid != operation.actorUserId || !firebaseDataSource.isVerifiedEligibleUser()) {
                continue
            }
            val wasUploaded = runCatching {
                when (operation.operationType) {
                    "SUBMIT_REPORT" -> {
                        val report = reportDao.getReportById(operation.entityId)?.toDomain()
                            ?: return@runCatching false
                        if (report.isDemoData) return@runCatching false
                        firebaseDataSource.createReport(report, operation.actorUserId)
                        reportDao.updateReportSyncStatus(report.id, "SYNCED")
                        true
                    }
                    "CAST_VOTE" -> {
                        val voteType = JSONObject(operation.payloadJson).optString("voteType")
                        if (voteType !in setOf("STILL_FLOODED", "CLEAR")) return@runCatching false
                        firebaseDataSource.castVote(operation.entityId, operation.actorUserId, voteType)
                        true
                    }
                    "UPDATE_PROFILE" -> {
                        val payload = JSONObject(operation.payloadJson)
                        val commuteMode = CommuteMode.valueOf(payload.getString("commuteMode"))
                        val subscribed = payload.getString("subscribedZoneIds")
                            .split(",").map(String::trim).filter(String::isNotBlank).toSet()
                        firebaseDataSource.updatePreferences(operation.actorUserId, commuteMode, subscribed)
                        true
                    }
                    else -> false
                }
            }.getOrDefault(false)
            if (wasUploaded) {
                pendingSyncDao.markSynced(listOf(operation.operationId), now)
                syncedCount++
            }
        }
        _benchmark.value = _benchmark.value.copy(
            pendingSyncJobsCount = pendingSyncDao.getPendingOperations().size,
            lastSyncEpochMs = now
        )
        syncedCount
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
        recordProfileSync(updated)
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
        recordProfileSync(updated)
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
        val session = authRepository.activeSessionFlow.value
        val firebaseUser = firebaseDataSource?.currentUser
        check(
            session?.isFirebaseUser == true && session.isEmailVerified &&
                firebaseUser?.uid == session.userId && firebaseDataSource.isVerifiedEligibleUser()
        ) { "Only signed-in, email-verified UM users can publish shared reports. Guest and demo mode are read-only." }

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
        val syncState = if (isOnline) "PENDING" else "QUEUED_OFFLINE"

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
            aiVerified = aiResult.isGenuineFloodHazard && aiResult.usedLiveGeminiApi,
            aiEstimatedSeverityLabel = aiResult.estimatedSeverityLabel,
            aiConfidencePercent = aiResult.confidencePercent,
            aiVerificationSummary = aiResult.technicalReasoning,
            createdAtEpochMs = now,
            lastVerifiedEpochMs = now,
            syncStatus = syncState,
            aiVerificationSource = aiResult.verificationSource,
            photoIsDeviceLocal = photoUri != null,
            isDemoData = false
        )
        reportDao.upsertReport(IncidentReportEntity.fromDomain(report))
        reportVoteDao.upsertVote(
            ReportVoteEntity(report.id, profile.userId, "STILL_FLOODED", now)
        )
        recordSyncOperation(
            type = "SUBMIT_REPORT",
            entityId = report.id,
            actorUserId = profile.userId,
            payload = JSONObject(),
            operationId = "report_${report.id}"
        )
        recordSyncOperation(
            type = "CAST_VOTE",
            entityId = report.id,
            actorUserId = profile.userId,
            payload = JSONObject().put("voteType", "STILL_FLOODED"),
            operationId = "vote_${report.id}_${profile.userId}"
        )

        _benchmark.value = _benchmark.value.copy(
            cachedReportsCount = reportDao.countReports(),
            pendingSyncJobsCount = pendingSyncDao.getPendingOperations().size,
            lastSyncEpochMs = now
        )
        reportDao.getReportById(report.id)?.toDomain() ?: report
    }

    suspend fun upvoteStillFlooded(reportId: String): Boolean = castVote(reportId, "STILL_FLOODED")

    suspend fun markReportAsCleared(reportId: String): Boolean = castVote(reportId, "CLEAR")

    private suspend fun castVote(reportId: String, voteType: String): Boolean = withContext(Dispatchers.IO) {
        val session = authRepository.activeSessionFlow.value ?: return@withContext false
        if (!session.isFirebaseUser || !session.isEmailVerified || firebaseDataSource?.isVerifiedEligibleUser() != true) {
            return@withContext false
        }
        val existing = reportDao.getReportById(reportId)?.toDomain() ?: return@withContext false
        if (existing.isDemoData) return@withContext false
        val profile = profileDao.getProfileOnce()?.toDomain() ?: return@withContext false
        val userId = session.userId
        val now = System.currentTimeMillis()
        val previousVote = reportVoteDao.getVote(reportId, userId)?.voteType
        var stillFloodedCount = existing.upvotesStillFlooded
        var clearCount = existing.clearVotes
        if (previousVote == "STILL_FLOODED") stillFloodedCount = (stillFloodedCount - 1).coerceAtLeast(0)
        if (previousVote == "CLEAR") clearCount = (clearCount - 1).coerceAtLeast(0)
        if (voteType == "STILL_FLOODED") stillFloodedCount++ else clearCount++
        reportVoteDao.upsertVote(ReportVoteEntity(reportId, userId, voteType, now))
        reportDao.upsertReport(
            IncidentReportEntity.fromDomain(
                existing.copy(
                    upvotesStillFlooded = stillFloodedCount,
                    clearVotes = clearCount,
                    isCleared = clearCount >= CLEAR_VOTE_THRESHOLD && clearCount > stillFloodedCount,
                    lastVerifiedEpochMs = now
                )
            )
        )
        recordSyncOperation(
            type = "CAST_VOTE",
            entityId = reportId,
            actorUserId = userId,
            payload = JSONObject().put("voteType", voteType),
            operationId = "vote_${reportId}_$userId"
        )
        true
    }

    private suspend fun recordSyncOperation(
        type: String,
        entityId: String,
        actorUserId: String,
        payload: JSONObject,
        operationId: String = "sync_${UUID.randomUUID().toString().take(10)}"
    ) {
        val session = authRepository.activeSessionFlow.value
        if (firebaseDataSource == null || session?.isFirebaseUser != true ||
            !session.isEmailVerified || session.userId != actorUserId
        ) return
        val now = System.currentTimeMillis()
        val online = connectivityObserver.isEffectivelyOnline()
        val op = PendingSyncEntity(
            operationId = operationId,
            operationType = type,
            entityId = entityId,
            actorUserId = actorUserId,
            payloadJson = payload.toString(),
            status = "PENDING",
            createdAtEpochMs = now,
            syncedAtEpochMs = null
        )
        pendingSyncDao.enqueueOperation(op)
        if (online) {
            flushPendingSyncQueue()
        }
    }

    private suspend fun recordProfileSync(profile: UserProfile) {
        if (!profile.isLoggedIn || profile.role == UserRole.GUEST || profile.isDemoAccount) return
        recordSyncOperation(
            type = "UPDATE_PROFILE",
            entityId = profile.userId,
            actorUserId = profile.userId,
            payload = JSONObject()
                .put("commuteMode", profile.commuteMode.name)
                .put("subscribedZoneIds", profile.subscribedZoneIds.joinToString(",")),
            operationId = "profile_${profile.userId}"
        )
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
            lastVerifiedEpochMs = now,
            syncStatus = "DEMO",
            aiVerificationSource = "DEMO_DATA",
            photoIsDeviceLocal = false,
            isDemoData = true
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
        reportDao.deleteDemoReports()
        reportDao.upsertReports(
            UmSeedData.defaultReports(now).map {
                IncidentReportEntity.fromDomain(
                    it.copy(isDemoData = true, syncStatus = "DEMO", aiVerificationSource = "DEMO_DATA")
                )
            }
        )
    }

    fun computeSafeDetour(
        targetZone: CampusZone,
        allZones: List<CampusZone>,
        commuteMode: CommuteMode
    ): DetourRecommendation {
        val severity = targetZone.effectiveSeverity(commuteMode)
        val preferredAltGate = chooseConfirmedSafeGate(targetZone, allZones, commuteMode)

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

        val altGateLabel = preferredAltGate?.name
        val noSafeGateInstruction = "No gate is currently confirmed SAFE for ${commuteMode.shortLabel}. Stay at an elevated safe campus location and wait for a new verified update."
        val instructions = when (commuteMode) {
            CommuteMode.PEDESTRIAN -> listOf(
                "AVOID ground-level road crossing at ${targetZone.name} (${targetZone.waterDepthCm} cm, ${severity.shortLabel}).",
                "Use UM Sheltered Walkway Spine: ${targetZone.shelteredRouteHint}",
                if (altGateLabel == null) noSafeGateInstruction
                else "If exiting campus, board UM Shuttle Bus from elevated Main Library / KK12 stop toward $altGateLabel."
            )
            CommuteMode.MOTORCYCLE -> listOf(
                "DO NOT ride through ${targetZone.name} (${targetZone.waterDepthCm} cm exceeds 14 cm motorcycle exhaust safety limit).",
                "Turn onto the elevated western Lingkungan Budi loop (KK12 -> KK3/4/7 -> KK5/6).",
                if (preferredAltGate == null) noSafeGateInstruction
                else "Exit or enter via $altGateLabel (${preferredAltGate.waterDepthCm} cm, SAFE)."
            )
            CommuteMode.CAR_SEDAN -> listOf(
                "Avoid ${targetZone.name} (${targetZone.waterDepthCm} cm; ${targetZone.activeHazardType.label}) and bypass $unsafeNames.",
                "Reroute clockwise along upper Lingkungan Budi ridge past FSKTM & KK5/KK6.",
                if (preferredAltGate == null) noSafeGateInstruction
                else "Use $altGateLabel (${preferredAltGate.waterDepthCm} cm, SAFE) for exit to Jalan Universiti."
            )
            CommuteMode.SHUTTLE_BUS -> listOf(
                "UM Shuttle route past ${targetZone.shortCode} (${targetZone.waterDepthCm} cm) subject to flood diversion.",
                "Board at elevated UM Central / FSKTM / KK12 sheltered bays instead of lakeside stops.",
                if (altGateLabel == null) noSafeGateInstruction
                else "Shuttle loop diverts via $altGateLabel avoiding $unsafeNames."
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
