package my.edu.um.floodwatch.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import my.edu.um.floodwatch.domain.model.CampusZone
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.EmergencyContact
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.IncidentReport
import my.edu.um.floodwatch.domain.model.UserProfile
import my.edu.um.floodwatch.domain.model.UserRole
import my.edu.um.floodwatch.domain.model.WaterDepthLevel
import my.edu.um.floodwatch.domain.model.ZoneCategory

@Entity(tableName = "campus_zones")
data class CampusZoneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val shortCode: String,
    val subtitle: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val mapX: Float,
    val mapY: Float,
    val baseSeverity: String,
    val waterDepthCm: Int,
    val activeHazardType: String,
    val advisoryNote: String,
    val isHistoricalHotspot: Boolean,
    val isLowLyingParking: Boolean,
    val supportsVehicleAccess: Boolean,
    val shelteredWalkwayAvailable: Boolean,
    val shelteredRouteHint: String,
    val recommendedDetourZoneId: String,
    val lastUpdatedEpochMs: Long
) {
    fun toDomain(): CampusZone = CampusZone(
        id = id,
        name = name,
        shortCode = shortCode,
        subtitle = subtitle,
        category = runCatching { ZoneCategory.valueOf(category) }.getOrDefault(ZoneCategory.HOTSPOT_ROAD),
        latitude = latitude,
        longitude = longitude,
        mapX = mapX,
        mapY = mapY,
        baseSeverity = runCatching { HazardSeverity.valueOf(baseSeverity) }.getOrDefault(HazardSeverity.SAFE),
        waterDepthCm = waterDepthCm,
        activeHazardType = runCatching { HazardType.valueOf(activeHazardType) }.getOrDefault(HazardType.NONE),
        advisoryNote = advisoryNote,
        isHistoricalHotspot = isHistoricalHotspot,
        isLowLyingParking = isLowLyingParking,
        supportsVehicleAccess = supportsVehicleAccess,
        shelteredWalkwayAvailable = shelteredWalkwayAvailable,
        shelteredRouteHint = shelteredRouteHint,
        recommendedDetourZoneId = recommendedDetourZoneId,
        lastUpdatedEpochMs = lastUpdatedEpochMs
    )

    companion object {
        fun fromDomain(zone: CampusZone): CampusZoneEntity = CampusZoneEntity(
            id = zone.id,
            name = zone.name,
            shortCode = zone.shortCode,
            subtitle = zone.subtitle,
            category = zone.category.name,
            latitude = zone.latitude,
            longitude = zone.longitude,
            mapX = zone.mapX,
            mapY = zone.mapY,
            baseSeverity = zone.baseSeverity.name,
            waterDepthCm = zone.waterDepthCm,
            activeHazardType = zone.activeHazardType.name,
            advisoryNote = zone.advisoryNote,
            isHistoricalHotspot = zone.isHistoricalHotspot,
            isLowLyingParking = zone.isLowLyingParking,
            supportsVehicleAccess = zone.supportsVehicleAccess,
            shelteredWalkwayAvailable = zone.shelteredWalkwayAvailable,
            shelteredRouteHint = zone.shelteredRouteHint,
            recommendedDetourZoneId = zone.recommendedDetourZoneId,
            lastUpdatedEpochMs = zone.lastUpdatedEpochMs
        )
    }
}

@Entity(tableName = "incident_reports")
data class IncidentReportEntity(
    @PrimaryKey val id: String,
    val zoneId: String,
    val zoneName: String,
    val reporterUserId: String,
    val reporterName: String,
    val reporterBadge: String,
    val hazardType: String,
    val waterDepthLevel: String,
    val estimatedDepthCm: Int,
    val severity: String,
    val description: String,
    val photoUri: String?,
    val upvotesStillFlooded: Int,
    val clearVotes: Int,
    val isCleared: Boolean,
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
    fun toDomain(): IncidentReport = IncidentReport(
        id = id,
        zoneId = zoneId,
        zoneName = zoneName,
        reporterUserId = reporterUserId,
        reporterName = reporterName,
        reporterBadge = reporterBadge,
        hazardType = runCatching { HazardType.valueOf(hazardType) }.getOrDefault(HazardType.FLOOD),
        waterDepthLevel = runCatching { WaterDepthLevel.valueOf(waterDepthLevel) }.getOrDefault(WaterDepthLevel.ANKLE_DEEP),
        estimatedDepthCm = estimatedDepthCm,
        severity = runCatching { HazardSeverity.valueOf(severity) }.getOrDefault(HazardSeverity.CAUTION),
        description = description,
        photoUri = photoUri,
        upvotesStillFlooded = upvotesStillFlooded,
        clearVotes = clearVotes,
        isCleared = isCleared,
        aiVerified = aiVerified,
        aiEstimatedSeverityLabel = aiEstimatedSeverityLabel,
        aiConfidencePercent = aiConfidencePercent,
        aiVerificationSummary = aiVerificationSummary,
        createdAtEpochMs = createdAtEpochMs,
        lastVerifiedEpochMs = lastVerifiedEpochMs,
        syncStatus = syncStatus,
        aiVerificationSource = aiVerificationSource,
        photoIsDeviceLocal = photoIsDeviceLocal,
        isDemoData = isDemoData
    )

    companion object {
        fun fromDomain(report: IncidentReport): IncidentReportEntity = IncidentReportEntity(
            id = report.id,
            zoneId = report.zoneId,
            zoneName = report.zoneName,
            reporterUserId = report.reporterUserId,
            reporterName = report.reporterName,
            reporterBadge = report.reporterBadge,
            hazardType = report.hazardType.name,
            waterDepthLevel = report.waterDepthLevel.name,
            estimatedDepthCm = report.estimatedDepthCm,
            severity = report.severity.name,
            description = report.description,
            photoUri = report.photoUri,
            upvotesStillFlooded = report.upvotesStillFlooded,
            clearVotes = report.clearVotes,
            isCleared = report.isCleared,
            aiVerified = report.aiVerified,
            aiEstimatedSeverityLabel = report.aiEstimatedSeverityLabel,
            aiConfidencePercent = report.aiConfidencePercent,
            aiVerificationSummary = report.aiVerificationSummary,
            createdAtEpochMs = report.createdAtEpochMs,
            lastVerifiedEpochMs = report.lastVerifiedEpochMs,
            syncStatus = report.syncStatus,
            aiVerificationSource = report.aiVerificationSource,
            photoIsDeviceLocal = report.photoIsDeviceLocal,
            isDemoData = report.isDemoData
        )
    }
}

@Entity(tableName = "report_votes", primaryKeys = ["reportId", "userId"])
data class ReportVoteEntity(
    val reportId: String,
    val userId: String,
    val voteType: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "emergency_contacts")
data class EmergencyContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val malayName: String,
    val roleDescription: String,
    val phoneNumber: String,
    val operatingHours: String,
    val isPrimaryCampusLine: Boolean
) {
    fun toDomain(): EmergencyContact = EmergencyContact(
        id = id,
        name = name,
        malayName = malayName,
        roleDescription = roleDescription,
        phoneNumber = phoneNumber,
        operatingHours = operatingHours,
        isPrimaryCampusLine = isPrimaryCampusLine
    )

    companion object {
        fun fromDomain(contact: EmergencyContact): EmergencyContactEntity = EmergencyContactEntity(
            id = contact.id,
            name = contact.name,
            malayName = contact.malayName,
            roleDescription = contact.roleDescription,
            phoneNumber = contact.phoneNumber,
            operatingHours = contact.operatingHours,
            isPrimaryCampusLine = contact.isPrimaryCampusLine
        )
    }
}

/**
 * Local-only seeded demo account store. Production credentials are managed by Firebase Authentication.
 */
@Entity(
    tableName = "user_accounts",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserAccountEntity(
    @PrimaryKey val userId: String,
    val email: String,
    val displayName: String,
    val matricOrStaffId: String,
    val facultyOrCollege: String,
    val role: String,
    val passwordHashBase64: String,
    val passwordSaltBase64: String,
    val commuteMode: String,
    val subscribedZoneIdsCsv: String,
    val createdAtEpochMs: Long,
    val lastLoginEpochMs: Long
) {
    fun toActiveUserProfile(isLoggedIn: Boolean = true): UserProfile = UserProfile(
        id = 1,
        userId = userId,
        email = email,
        displayName = displayName,
        matricOrStaffId = matricOrStaffId,
        facultyOrCollege = facultyOrCollege,
        role = runCatching { UserRole.valueOf(role) }.getOrDefault(UserRole.SISWA),
        isLoggedIn = isLoggedIn,
        commuteMode = runCatching { CommuteMode.valueOf(commuteMode) }.getOrDefault(CommuteMode.CAR_SEDAN),
        subscribedZoneIds = subscribedZoneIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    )
}

/**
 * Active session projection table observed by UI across Guest and Registered UM sessions.
 */
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val userId: String = "guest_visitor",
    val email: String,
    val displayName: String,
    val matricOrStaffId: String = "",
    val facultyOrCollege: String = "Universiti Malaya",
    val role: String,
    val isLoggedIn: Boolean,
    val commuteMode: String,
    val subscribedZoneIdsCsv: String,
    val isEmailVerified: Boolean = false,
    val isDemoAccount: Boolean = false
) {
    fun toDomain(): UserProfile = UserProfile(
        id = id,
        userId = userId,
        email = email,
        displayName = displayName,
        matricOrStaffId = matricOrStaffId,
        facultyOrCollege = facultyOrCollege,
        role = runCatching { UserRole.valueOf(role) }.getOrDefault(UserRole.GUEST),
        isLoggedIn = isLoggedIn,
        commuteMode = runCatching { CommuteMode.valueOf(commuteMode) }.getOrDefault(CommuteMode.CAR_SEDAN),
        subscribedZoneIds = subscribedZoneIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet(),
        isEmailVerified = isEmailVerified,
        isDemoAccount = isDemoAccount
    )

    companion object {
        fun fromDomain(profile: UserProfile): UserProfileEntity = UserProfileEntity(
            id = profile.id,
            userId = profile.userId,
            email = profile.email,
            displayName = profile.displayName,
            matricOrStaffId = profile.matricOrStaffId,
            facultyOrCollege = profile.facultyOrCollege,
            role = profile.role.name,
            isLoggedIn = profile.isLoggedIn,
            commuteMode = profile.commuteMode.name,
            subscribedZoneIdsCsv = profile.subscribedZoneIds.joinToString(","),
            isEmailVerified = profile.isEmailVerified,
            isDemoAccount = profile.isDemoAccount
        )
    }
}

/**
 * Offline-first backend sync outbox queuing mutations made while disconnected.
 */
@Entity(tableName = "sync_outbox")
data class PendingSyncEntity(
    @PrimaryKey val operationId: String,
    val operationType: String,
    val entityId: String,
    val actorUserId: String,
    val payloadJson: String,
    val status: String, // "PENDING" | "SYNCED"
    val createdAtEpochMs: Long,
    val syncedAtEpochMs: Long? = null
)
