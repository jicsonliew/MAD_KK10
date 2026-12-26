package my.edu.um.floodwatch.domain.model

data class CampusZone(
    val id: String,
    val name: String,
    val shortCode: String,
    val subtitle: String,
    val category: ZoneCategory,
    val latitude: Double,
    val longitude: Double,
    val mapX: Float,
    val mapY: Float,
    val baseSeverity: HazardSeverity,
    val waterDepthCm: Int,
    val activeHazardType: HazardType,
    val advisoryNote: String,
    val isHistoricalHotspot: Boolean,
    val isLowLyingParking: Boolean,
    val supportsVehicleAccess: Boolean,
    val shelteredWalkwayAvailable: Boolean,
    val shelteredRouteHint: String,
    val recommendedDetourZoneId: String,
    val lastUpdatedEpochMs: Long
) {
    val passability: PassabilityBreakdown
        get() = PassabilityBreakdown.fromWaterDepth(
            depthCm = waterDepthCm,
            hazardType = activeHazardType,
            shelteredWalkwayAvailable = shelteredWalkwayAvailable
        )

    fun effectiveSeverity(commuteMode: CommuteMode): HazardSeverity {
        val computed = PassabilityBreakdown.evaluateForCommuteMode(
            depthCm = waterDepthCm,
            commuteMode = commuteMode,
            hazardType = activeHazardType,
            shelteredWalkwayAvailable = shelteredWalkwayAvailable
        )
        return maxOf(baseSeverity, computed)
    }
}

data class IncidentReport(
    val id: String,
    val zoneId: String,
    val zoneName: String,
    val reporterUserId: String = "seed_system",
    val reporterName: String,
    val reporterBadge: String,
    val hazardType: HazardType,
    val waterDepthLevel: WaterDepthLevel,
    val estimatedDepthCm: Int,
    val severity: HazardSeverity,
    val description: String,
    val photoUri: String?,
    val upvotesStillFlooded: Int,
    val clearVotes: Int,
    val isCleared: Boolean,
    /** Device-local AI analysis. Firestore reports retain separate, unverified cloud metadata. */
    val aiVerified: Boolean,
    val aiEstimatedSeverityLabel: String,
    val aiConfidencePercent: Int,
    val aiVerificationSummary: String,
    val createdAtEpochMs: Long,
    val lastVerifiedEpochMs: Long,
    val syncStatus: String = "SYNCED",
    val aiVerificationSource: String = "UNVERIFIED",
    val photoIsDeviceLocal: Boolean = false,
    val isDemoData: Boolean = false
) {
    val passability: PassabilityBreakdown
        get() = if (isCleared) {
            PassabilityBreakdown(HazardSeverity.SAFE, HazardSeverity.SAFE, HazardSeverity.SAFE)
        } else {
            PassabilityBreakdown.fromWaterDepth(estimatedDepthCm, hazardType, false)
        }
}

data class EmergencyContact(
    val id: String,
    val name: String,
    val malayName: String,
    val roleDescription: String,
    val phoneNumber: String,
    val operatingHours: String,
    val isPrimaryCampusLine: Boolean
)

data class AuthSession(
    val userId: String,
    val email: String,
    val role: UserRole,
    val accessToken: String,
    val refreshToken: String,
    val issuedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val isEmailVerified: Boolean = false,
    val isFirebaseUser: Boolean = false,
    val isDemoAccount: Boolean = false
) {
    val tokenPreview: String
        get() = if (accessToken.length > 22) {
            "${accessToken.take(12)}...${accessToken.takeLast(8)}"
        } else {
            accessToken
        }
}

data class UserProfile(
    val id: Int = 1,
    val userId: String = "guest_visitor",
    val email: String,
    val displayName: String,
    val matricOrStaffId: String = "",
    val facultyOrCollege: String = "Universiti Malaya",
    val role: UserRole,
    val isLoggedIn: Boolean,
    val commuteMode: CommuteMode,
    val subscribedZoneIds: Set<String>,
    val isEmailVerified: Boolean = false,
    val isDemoAccount: Boolean = false
)

data class AiVisionVerificationResult(
    val isGenuineFloodHazard: Boolean,
    val estimatedDepthLevel: WaterDepthLevel,
    val estimatedSeverityLabel: String,
    val confidencePercent: Int,
    val summaryBadgeText: String,
    val technicalReasoning: String,
    val usedLiveGeminiApi: Boolean,
    val verificationSource: String = if (usedLiveGeminiApi) "GEMINI_API" else "LOCAL_HEURISTIC"
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampEpochMs: Long,
    val sourceLabel: String = "UM FloodWatch AI"
)

data class PredictiveRiskAdvisory(
    val rainfallMmPerHour: Double,
    val conditionLabel: String,
    val is30MinBannerActive: Boolean,
    val minutesToPeak: Int,
    val headline: String,
    val detailMessage: String,
    val highRiskZoneNames: List<String>,
    val updatedAtEpochMs: Long
)

data class DetourRecommendation(
    val targetZone: CampusZone,
    val targetSeverityForUser: HazardSeverity,
    val isDirectRouteSafe: Boolean,
    val recommendedAlternativeGate: CampusZone?,
    val shelteredPedestrianPath: String,
    val stepByStepInstructions: List<String>,
    val estimatedDetourMinutes: Int
)

data class BenchmarkTelemetry(
    val startupInitializationMs: Long = 0L,
    val mapDataQueryMs: Long = 0L,
    val feedQueryMs: Long = 0L,
    val cachedZonesCount: Int = 0,
    val cachedReportsCount: Int = 0,
    val registeredAccountsCount: Int = 0,
    val pendingSyncJobsCount: Int = 0,
    val lastSyncEpochMs: Long = System.currentTimeMillis()
)
