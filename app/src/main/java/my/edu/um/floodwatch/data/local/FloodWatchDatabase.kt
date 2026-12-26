package my.edu.um.floodwatch.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CampusZoneEntity::class,
        IncidentReportEntity::class,
        EmergencyContactEntity::class,
        UserAccountEntity::class,
        UserProfileEntity::class,
        PendingSyncEntity::class,
        ReportVoteEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class FloodWatchDatabase : RoomDatabase() {
    abstract fun campusZoneDao(): CampusZoneDao
    abstract fun incidentReportDao(): IncidentReportDao
    abstract fun emergencyContactDao(): EmergencyContactDao
    abstract fun userAccountDao(): UserAccountDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun pendingSyncDao(): PendingSyncDao
    abstract fun reportVoteDao(): ReportVoteDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE incident_reports ADD COLUMN aiVerificationSource TEXT NOT NULL DEFAULT 'UNVERIFIED'")
                db.execSQL("ALTER TABLE incident_reports ADD COLUMN photoIsDeviceLocal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE incident_reports ADD COLUMN isDemoData INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN isEmailVerified INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN isDemoAccount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS report_votes (reportId TEXT NOT NULL, userId TEXT NOT NULL, voteType TEXT NOT NULL, updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(reportId, userId))")
            }
        }

        @Volatile
        private var INSTANCE: FloodWatchDatabase? = null

        fun getInstance(context: Context): FloodWatchDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FloodWatchDatabase::class.java,
                    "um_floodwatch_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .addMigrations(MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
