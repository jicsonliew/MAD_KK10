package my.edu.um.floodwatch.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CampusZoneDao {
    @Query("SELECT * FROM campus_zones ORDER BY category ASC, name ASC")
    fun observeAllZones(): Flow<List<CampusZoneEntity>>

    @Query("SELECT * FROM campus_zones")
    suspend fun getAllZonesOnce(): List<CampusZoneEntity>

    @Query("SELECT * FROM campus_zones WHERE id = :zoneId LIMIT 1")
    suspend fun getZoneById(zoneId: String): CampusZoneEntity?

    @Query("SELECT COUNT(*) FROM campus_zones")
    suspend fun countZones(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZones(zones: List<CampusZoneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZone(zone: CampusZoneEntity)
}

@Dao
interface IncidentReportDao {
    @Query("SELECT * FROM incident_reports ORDER BY isCleared ASC, lastVerifiedEpochMs DESC")
    fun observeAllReports(): Flow<List<IncidentReportEntity>>

    @Query("SELECT * FROM incident_reports ORDER BY lastVerifiedEpochMs DESC")
    suspend fun getAllReportsOnce(): List<IncidentReportEntity>

    @Query("SELECT * FROM incident_reports WHERE id = :reportId LIMIT 1")
    suspend fun getReportById(reportId: String): IncidentReportEntity?

    @Query("SELECT COUNT(*) FROM incident_reports")
    suspend fun countReports(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReports(reports: List<IncidentReportEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: IncidentReportEntity)

    @Query("UPDATE incident_reports SET syncStatus = :status WHERE id = :reportId")
    suspend fun updateReportSyncStatus(reportId: String, status: String)

    @Query("DELETE FROM incident_reports WHERE isDemoData = 1")
    suspend fun deleteDemoReports()
}

@Dao
interface ReportVoteDao {
    @Query("SELECT * FROM report_votes WHERE reportId = :reportId")
    suspend fun getVotesForReport(reportId: String): List<ReportVoteEntity>

    @Query("SELECT * FROM report_votes WHERE reportId = :reportId AND userId = :userId LIMIT 1")
    suspend fun getVote(reportId: String, userId: String): ReportVoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVote(vote: ReportVoteEntity)
}

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimaryCampusLine DESC, id ASC")
    fun observeContacts(): Flow<List<EmergencyContactEntity>>

    @Query("SELECT COUNT(*) FROM emergency_contacts")
    suspend fun countContacts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContacts(contacts: List<EmergencyContactEntity>)
}

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun findByEmail(email: String): UserAccountEntity?

    @Query("SELECT * FROM user_accounts WHERE userId = :userId LIMIT 1")
    suspend fun findById(userId: String): UserAccountEntity?

    @Query("SELECT COUNT(*) FROM user_accounts")
    suspend fun countAccounts(): Int

    @Query("SELECT COUNT(*) FROM user_accounts")
    fun observeAccountCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertNewAccount(account: UserAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(accounts: List<UserAccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: UserAccountEntity)

    @Query(
        "UPDATE user_accounts SET passwordHashBase64 = :newHashBase64, passwordSaltBase64 = :newSaltBase64 WHERE userId = :userId"
    )
    suspend fun updatePasswordCredentials(
        userId: String,
        newHashBase64: String,
        newSaltBase64: String
    )

    @Query("UPDATE user_accounts SET lastLoginEpochMs = :loginEpochMs WHERE userId = :userId")
    suspend fun updateLastLogin(userId: String, loginEpochMs: Long)

    @Query(
        "UPDATE user_accounts SET commuteMode = :commuteMode, subscribedZoneIdsCsv = :subscribedCsv WHERE userId = :userId"
    )
    suspend fun updateUserPreferences(
        userId: String,
        commuteMode: String,
        subscribedCsv: String
    )
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)
}

@Dao
interface PendingSyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOperation(operation: PendingSyncEntity)

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox WHERE status = 'PENDING' ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingOperations(): List<PendingSyncEntity>

    @Query(
        "UPDATE sync_outbox SET status = 'SYNCED', syncedAtEpochMs = :syncedAtMs WHERE operationId IN (:operationIds)"
    )
    suspend fun markSynced(operationIds: List<String>, syncedAtMs: Long)
}
