package my.edu.um.floodwatch.ui.screens

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.repository.FloodWatchRepository
import my.edu.um.floodwatch.domain.model.AiVisionVerificationResult
import my.edu.um.floodwatch.domain.model.AuthSession
import my.edu.um.floodwatch.domain.model.BenchmarkTelemetry
import my.edu.um.floodwatch.domain.model.CampusZone
import my.edu.um.floodwatch.domain.model.ChatMessage
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.DetourRecommendation
import my.edu.um.floodwatch.domain.model.EmergencyContact
import my.edu.um.floodwatch.domain.model.FeedSortOption
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.IncidentReport
import my.edu.um.floodwatch.domain.model.MapLayerFilter
import my.edu.um.floodwatch.domain.model.PredictiveRiskAdvisory
import my.edu.um.floodwatch.domain.model.UserProfile
import my.edu.um.floodwatch.domain.model.WaterDepthLevel
import java.util.UUID

data class FloodWatchUiState(
    val isBootstrapping: Boolean = true,
    val profile: UserProfile = UmSeedData.defaultUserProfile(),
    val activeSession: AuthSession? = null,
    val registeredAccountsCount: Int = 2,
    val pendingSyncCount: Int = 0,
    val isFirebaseConfigured: Boolean = false,
    val isAuthSubmitting: Boolean = false,
    val zones: List<CampusZone> = emptyList(),
    val reports: List<IncidentReport> = emptyList(),
    val emergencyContacts: List<EmergencyContact> = emptyList(),
    val selectedMapLayer: MapLayerFilter = MapLayerFilter.ALL,
    val selectedZoneId: String? = "zone_tasik_varsiti",
    val selectedDetourTargetId: String = "gate_kl",
    val feedSortOption: FeedSortOption = FeedSortOption.RECENCY,
    val feedFilterZoneId: String? = null,
    val isOnline: Boolean = true,
    val isSimulatedOffline: Boolean = false,
    val predictiveAdvisory: PredictiveRiskAdvisory = PredictiveRiskAdvisory(
        rainfallMmPerHour = 22.0,
        conditionLabel = "Heavy Afternoon Storm (22 mm/hr)",
        is30MinBannerActive = true,
        minutesToPeak = 30,
        headline = "30-MIN PREDICTIVE RISK BANNER: RUNOFF RISING",
        detailMessage = "Sustained 22 mm/hr rainfall over Pantai Valley. Watch Tasik Varsiti, Gate 16, KL Gate & PASUM Parking.",
        highRiskZoneNames = listOf("TASIK VARSITI", "GATE 16", "PASUM / SCI", "KL GATE"),
        updatedAtEpochMs = System.currentTimeMillis()
    ),
    val benchmark: BenchmarkTelemetry = BenchmarkTelemetry(),
    val stormSummaryText: String = "",
    val isSummaryLoading: Boolean = false,
    val chatMessages: List<ChatMessage> = emptyList(),
    val isChatResponding: Boolean = false,
    val activePhotoVerification: AiVisionVerificationResult? = null,
    val isVerifyingPhoto: Boolean = false,
    val authErrorMessage: String? = null,
    val passwordChangeError: String? = null,
    val snackbarMessage: String? = null,
    val isGeminiConfigured: Boolean = false
) {
    val selectedZone: CampusZone?
        get() = zones.find { it.id == selectedZoneId } ?: zones.firstOrNull()

    val sortedReports: List<IncidentReport>
        get() {
            val filtered = if (feedFilterZoneId.isNullOrBlank()) {
                reports
            } else {
                reports.filter { it.zoneId == feedFilterZoneId }
            }
            return when (feedSortOption) {
                FeedSortOption.RECENCY -> filtered.sortedWith(
                    compareBy<IncidentReport> { it.isCleared }
                        .thenByDescending { it.lastVerifiedEpochMs }
                )
                FeedSortOption.PROXIMITY_ZONE -> filtered.sortedWith(
                    compareBy<IncidentReport> { it.isCleared }
                        .thenByDescending { profile.subscribedZoneIds.contains(it.zoneId) }
                        .thenByDescending { it.estimatedDepthCm }
                        .thenBy { it.zoneName }
                )
            }
        }
}

private data class LocalInteractionState(
    val isBootstrapping: Boolean = true,
    val isAuthSubmitting: Boolean = false,
    val selectedMapLayer: MapLayerFilter = MapLayerFilter.ALL,
    val selectedZoneId: String? = "zone_tasik_varsiti",
    val selectedDetourTargetId: String = "gate_kl",
    val feedSortOption: FeedSortOption = FeedSortOption.RECENCY,
    val feedFilterZoneId: String? = null,
    val stormSummaryText: String = "",
    val isSummaryLoading: Boolean = false,
    val chatMessages: List<ChatMessage> = listOf(
        ChatMessage(
            id = "welcome_ai",
            isUser = false,
            text = "Salam & welcome to UM FloodWatch AI! Ask me about any UM gate (KL Gate, PJ Gate, Damansara, Gate 16), PASUM parking, or safest routes between faculties and KK1-KK13.",
            timestampEpochMs = System.currentTimeMillis(),
            sourceLabel = "UM FloodWatch Advisor"
        )
    ),
    val isChatResponding: Boolean = false,
    val activePhotoVerification: AiVisionVerificationResult? = null,
    val isVerifyingPhoto: Boolean = false,
    val authErrorMessage: String? = null,
    val passwordChangeError: String? = null,
    val snackbarMessage: String? = null
)

class FloodWatchViewModel(
    private val repository: FloodWatchRepository
) : ViewModel() {

    private val localState = MutableStateFlow(LocalInteractionState())

    private val coreDataFlow = combine(
        repository.userProfileFlow,
        repository.zonesFlow,
        repository.reportsFlow,
        repository.contactsFlow
    ) { profile, zones, reports, contacts ->
        Quadruple(profile, zones, reports, contacts)
    }

    private val envFlow = combine(
        repository.connectivityObserver.systemOnline,
        repository.connectivityObserver.simulatedOffline,
        repository.rainfallMmPerHr,
        repository.benchmark
    ) { sysOnline, simOffline, rainMm, bench ->
        Quadruple(sysOnline, simOffline, rainMm, bench)
    }

    private val authMetaFlow = combine(
        repository.authRepository.activeSessionFlow,
        repository.authRepository.registeredAccountCountFlow,
        repository.pendingSyncCountFlow
    ) { session, accountCount, pendingSync ->
        Triple(session, accountCount, pendingSync)
    }

    val uiState: StateFlow<FloodWatchUiState> = combine(
        coreDataFlow,
        envFlow,
        authMetaFlow,
        localState
    ) { core, env, authMeta, local ->
        val (profile, zones, reports, contacts) = core
        val (sysOnline, simOffline, rainMm, bench) = env
        val (session, accountCount, pendingSync) = authMeta
        val effectivelyOnline = sysOnline && !simOffline
        val predictive = repository.aiEngine.evaluatePredictiveRisk(rainMm, zones)

        FloodWatchUiState(
            isBootstrapping = local.isBootstrapping,
            profile = profile,
            activeSession = session,
            registeredAccountsCount = accountCount,
            pendingSyncCount = pendingSync,
            isFirebaseConfigured = repository.authRepository.isFirebaseConfigured,
            isAuthSubmitting = local.isAuthSubmitting,
            zones = zones,
            reports = reports,
            emergencyContacts = contacts,
            selectedMapLayer = local.selectedMapLayer,
            selectedZoneId = local.selectedZoneId,
            selectedDetourTargetId = local.selectedDetourTargetId,
            feedSortOption = local.feedSortOption,
            feedFilterZoneId = local.feedFilterZoneId,
            isOnline = effectivelyOnline,
            isSimulatedOffline = simOffline,
            predictiveAdvisory = predictive,
            benchmark = bench.copy(
                registeredAccountsCount = accountCount,
                pendingSyncJobsCount = pendingSync
            ),
            stormSummaryText = local.stormSummaryText,
            isSummaryLoading = local.isSummaryLoading,
            chatMessages = local.chatMessages,
            isChatResponding = local.isChatResponding,
            activePhotoVerification = local.activePhotoVerification,
            isVerifyingPhoto = local.isVerifyingPhoto,
            authErrorMessage = local.authErrorMessage,
            passwordChangeError = local.passwordChangeError,
            snackbarMessage = local.snackbarMessage,
            isGeminiConfigured = repository.aiEngine.isGeminiKeyConfigured
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FloodWatchUiState(
            isGeminiConfigured = repository.aiEngine.isGeminiKeyConfigured,
            isFirebaseConfigured = repository.authRepository.isFirebaseConfigured
        )
    )

    init {
        viewModelScope.launch {
            repository.initializeAndMeasureStartup()
            localState.update { it.copy(isBootstrapping = false) }
            repository.refreshWeatherAndFlushSyncQueue()
            refreshStormSummary()
        }
    }

    // === Firebase Authentication, registration, recovery and local demo access ===
    fun loginWithUmCredentials(email: String, password: String) {
        viewModelScope.launch {
            localState.update { it.copy(isAuthSubmitting = true, authErrorMessage = null) }
            val result = repository.authRepository.loginWithUmCredentials(email, password)
            result.fold(
                onSuccess = { profile ->
                    localState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            authErrorMessage = null,
                            snackbarMessage = "Authenticated ${profile.displayName} (${profile.role.badgeLabel} • ${profile.commuteMode.shortLabel})"
                        )
                    }
                    refreshStormSummary()
                },
                onFailure = { err ->
                    localState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            authErrorMessage = err.message
                        )
                    }
                }
            )
        }
    }

    fun registerUmAccount(
        email: String,
        password: String,
        confirmPassword: String,
        displayName: String,
        matricOrStaffId: String,
        facultyOrCollege: String
    ) {
        viewModelScope.launch {
            localState.update { it.copy(isAuthSubmitting = true, authErrorMessage = null) }
            val currentCommute = uiState.value.profile.commuteMode
            val result = repository.authRepository.registerUmAccount(
                rawEmail = email,
                password = password,
                confirmPassword = confirmPassword,
                displayNameInput = displayName,
                matricOrStaffIdInput = matricOrStaffId,
                facultyOrCollegeInput = facultyOrCollege,
                initialCommuteMode = currentCommute
            )
            result.fold(
                onSuccess = { profile ->
                    localState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            authErrorMessage = null,
                            snackbarMessage = "Verification email sent to ${profile.email}. Verify it, then sign in to publish or vote."
                        )
                    }
                },
                onFailure = { err ->
                    localState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            authErrorMessage = err.message
                        )
                    }
                }
            )
        }
    }

    fun resendVerificationEmail(email: String, password: String) {
        viewModelScope.launch {
            localState.update { it.copy(isAuthSubmitting = true, authErrorMessage = null) }
            val result = repository.authRepository.resendVerificationEmail(email, password)
            result.fold(
                onSuccess = {
                    localState.update {
                        it.copy(isAuthSubmitting = false, snackbarMessage = "If this UM account is unverified, Firebase has sent a verification link.")
                    }
                },
                onFailure = { error ->
                    localState.update { it.copy(isAuthSubmitting = false, authErrorMessage = error.message) }
                }
            )
        }
    }

    fun sendPasswordResetEmail(email: String) {
        viewModelScope.launch {
            localState.update { it.copy(isAuthSubmitting = true, authErrorMessage = null) }
            val result = repository.authRepository.sendPasswordResetEmail(email)
            result.fold(
                onSuccess = {
                    localState.update {
                        it.copy(isAuthSubmitting = false, snackbarMessage = "If a Firebase account exists for this UM address, a password reset link has been sent.")
                    }
                },
                onFailure = { error ->
                    localState.update { it.copy(isAuthSubmitting = false, authErrorMessage = error.message) }
                }
            )
        }
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            val preferredMode = uiState.value.profile.commuteMode
            repository.authRepository.loginAsGuestVisitor(preferredMode)
            localState.update {
                it.copy(
                    authErrorMessage = null,
                    snackbarMessage = "Guest mode is read-only. Sign in with a verified UM account to publish or vote."
                )
            }
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.authRepository.changePassword(
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmNewPassword = confirmNewPassword
            )
            result.fold(
                onSuccess = {
                    localState.update {
                        it.copy(
                            passwordChangeError = null,
                            snackbarMessage = "Firebase password updated successfully."
                        )
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    localState.update { it.copy(passwordChangeError = err.message) }
                }
            )
        }
    }

    fun clearPasswordChangeError() {
        localState.update { it.copy(passwordChangeError = null) }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.authRepository.logout()
            localState.update {
                it.copy(snackbarMessage = "Signed out • Session token revoked")
            }
        }
    }

    fun clearAuthError() {
        localState.update { it.copy(authErrorMessage = null) }
    }

    fun selectCommuteMode(mode: CommuteMode) {
        viewModelScope.launch {
            repository.updateCommuteMode(mode)
            localState.update {
                it.copy(snackbarMessage = "Commute thresholds adjusted for ${mode.label}")
            }
            refreshStormSummary()
        }
    }

    fun toggleZoneSubscription(zoneId: String) {
        viewModelScope.launch {
            repository.toggleZoneSubscription(zoneId)
        }
    }

    // === Module 2: Map & Layer Filters ===
    fun selectMapLayer(layer: MapLayerFilter) {
        localState.update { it.copy(selectedMapLayer = layer) }
    }

    fun selectMapZone(zoneId: String?) {
        localState.update { it.copy(selectedZoneId = zoneId) }
    }

    // === Module 3 & 4.1: Crowdsourced Incident Report & AI Photo Verification ===
    fun setFeedSort(option: FeedSortOption) {
        localState.update { it.copy(feedSortOption = option) }
    }

    fun setFeedZoneFilter(zoneId: String?) {
        localState.update { it.copy(feedFilterZoneId = zoneId) }
    }

    fun runAiPhotoVerification(
        photoUri: Uri?,
        zoneId: String,
        hazardType: HazardType,
        waterDepthLevel: WaterDepthLevel
    ) {
        viewModelScope.launch {
            localState.update { it.copy(isVerifyingPhoto = true) }
            val zoneName = uiState.value.zones.find { it.id == zoneId }?.name ?: "UM Campus"
            val verification = repository.aiEngine.verifyFloodPhoto(
                photoUri = photoUri,
                selectedZoneName = zoneName,
                selectedHazard = hazardType,
                userClaimedDepth = waterDepthLevel,
                isOnline = uiState.value.isOnline
            )
            localState.update {
                it.copy(
                    activePhotoVerification = verification,
                    isVerifyingPhoto = false
                )
            }
        }
    }

    fun clearPhotoVerification() {
        localState.update { it.copy(activePhotoVerification = null, isVerifyingPhoto = false) }
    }

    fun submitReport(
        zoneId: String,
        hazardType: HazardType,
        waterDepthLevel: WaterDepthLevel,
        description: String,
        photoUri: Uri?,
        onCompleted: () -> Unit
    ) {
        viewModelScope.launch {
            val preverified = localState.value.activePhotoVerification
            val result = runCatching {
                repository.submitIncidentReport(
                    zoneId = zoneId,
                    hazardType = hazardType,
                    waterDepthLevel = waterDepthLevel,
                    description = description,
                    photoUri = photoUri,
                    precomputedAiResult = preverified
                )
            }
            result.fold(
                onSuccess = { report ->
                    val aiStatus = when (report.aiVerificationSource) {
                        "GEMINI_API" -> "Gemini API analyzed the photo on this device"
                        "LOCAL_HEURISTIC" -> "local photo heuristic used"
                        else -> "AI verification unavailable"
                    }
                    localState.update {
                        it.copy(
                            activePhotoVerification = null,
                            snackbarMessage = if (report.syncStatus == "SYNCED") {
                                "Shared report confirmed by Firestore (${report.zoneName}). $aiStatus."
                            } else {
                                "Saved in Room as pending sync (${report.zoneName}). $aiStatus."
                            }
                        )
                    }
                    refreshStormSummary()
                    onCompleted()
                },
                onFailure = { error ->
                    localState.update { it.copy(snackbarMessage = error.message ?: "Report could not be submitted.") }
                }
            )
        }
    }

    fun upvoteReportStillFlooded(reportId: String) {
        viewModelScope.launch {
            val accepted = repository.upvoteStillFlooded(reportId)
            localState.update {
                it.copy(snackbarMessage = if (accepted) "Still Flooded vote saved and syncing." else "Only a verified UM account can vote. Guest and demo sessions are read-only.")
            }
        }
    }

    fun markReportCleared(reportId: String) {
        viewModelScope.launch {
            val accepted = repository.markReportAsCleared(reportId)
            localState.update {
                it.copy(snackbarMessage = if (accepted) "Clear vote saved. The report clears after 3 clear votes exceed Still Flooded votes." else "Only a verified UM account can vote. Guest and demo sessions are read-only.")
            }
            refreshStormSummary()
        }
    }

    // === Module 4.2 & 4.3: Smart Storm Summary, Q&A Chatbot & Predictive Rainfall ===
    fun refreshStormSummary() {
        viewModelScope.launch {
            val snapshot = uiState.value
            if (snapshot.zones.isEmpty()) return@launch
            localState.update { it.copy(isSummaryLoading = true) }
            val summary = repository.aiEngine.generateStormSummary(
                zones = snapshot.zones,
                reports = snapshot.reports,
                commuteMode = snapshot.profile.commuteMode,
                predictiveAdvisory = snapshot.predictiveAdvisory,
                isOnline = snapshot.isOnline
            )
            localState.update {
                it.copy(stormSummaryText = summary, isSummaryLoading = false)
            }
        }
    }

    fun askAiQuestion(questionText: String) {
        val trimmed = questionText.trim()
        if (trimmed.isBlank()) return
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed,
            timestampEpochMs = System.currentTimeMillis(),
            sourceLabel = uiState.value.profile.displayName
        )
        localState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg,
                isChatResponding = true
            )
        }

        viewModelScope.launch {
            val snapshot = uiState.value
            val (answer, usedLiveGemini) = repository.aiEngine.answerCampusQuestion(
                question = trimmed,
                zones = snapshot.zones,
                reports = snapshot.reports,
                commuteMode = snapshot.profile.commuteMode,
                predictiveAdvisory = snapshot.predictiveAdvisory,
                isOnline = snapshot.isOnline
            )
            val aiMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = answer,
                timestampEpochMs = System.currentTimeMillis(),
                sourceLabel = if (usedLiveGemini) "Gemini 2.5 Flash • Live UM Grounding" else "UM Campus NLP Engine (Offline-Ready)"
            )
            localState.update {
                it.copy(
                    chatMessages = it.chatMessages + aiMsg,
                    isChatResponding = false
                )
            }
        }
    }

    fun setSimulatedRainfall(mmPerHr: Double) {
        repository.setSimulatedRainfall(mmPerHr)
        refreshStormSummary()
    }

    // === Module 5: Safe Detour, 5 PM Storm Alert, Sync Flush & Offline Toggle ===
    fun selectDetourTarget(zoneId: String) {
        localState.update { it.copy(selectedDetourTargetId = zoneId) }
    }

    fun computeCurrentDetour(): DetourRecommendation? {
        val state = uiState.value
        val target = state.zones.find { it.id == state.selectedDetourTargetId }
            ?: state.zones.firstOrNull()
            ?: return null
        return repository.computeSafeDetour(target, state.zones, state.profile.commuteMode)
    }

    fun trigger5PmStormAlertDemo() {
        viewModelScope.launch {
            val alertedZones = repository.simulate5PmStormAlert()
            val names = alertedZones.joinToString(", ") { it.shortCode }
            localState.update {
                it.copy(
                    selectedZoneId = "gate_kl",
                    snackbarMessage = "5 PM Storm Surge Triggered! Alert sent for: $names"
                )
            }
            refreshStormSummary()
        }
    }

    fun resetDemoCampusData() {
        viewModelScope.launch {
            repository.resetCampusDemoData()
            localState.update {
                it.copy(snackbarMessage = "Reset UM campus map & reports to baseline storm snapshot")
            }
            refreshStormSummary()
        }
    }

    fun setSimulatedOfflineMode(enabled: Boolean) {
        repository.connectivityObserver.setSimulatedOffline(enabled)
        viewModelScope.launch {
            if (!enabled) {
                val flushed = repository.flushPendingSyncQueue()
                localState.update {
                    it.copy(
                        snackbarMessage = if (flushed > 0) {
                            "Online restored • Flushed $flushed queued offline operation(s)"
                        } else {
                            "Online connectivity restored"
                        }
                    )
                }
            } else {
                localState.update {
                    it.copy(snackbarMessage = "Offline Mode enabled • Queuing mutations in Room outbox")
                }
            }
        }
    }

    fun flushOfflineQueueManual() {
        viewModelScope.launch {
            val flushed = repository.flushPendingSyncQueue()
            localState.update {
                it.copy(
                    snackbarMessage = if (flushed > 0) {
                        "Synced $flushed pending operation(s)"
                    } else {
                        "Outbox is up to date (0 pending operations)"
                    }
                )
            }
        }
    }

    fun dismissSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }

    private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    class Factory(private val repository: FloodWatchRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FloodWatchViewModel(repository) as T
        }
    }
}
