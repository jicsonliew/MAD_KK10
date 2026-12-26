package my.edu.um.floodwatch.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.IncidentReport
import my.edu.um.floodwatch.domain.model.UserProfile
import my.edu.um.floodwatch.domain.model.UserRole
import my.edu.um.floodwatch.domain.model.WaterDepthLevel

class FirebaseDataSource(
    val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun isVerifiedEligibleUser(): Boolean {
        val user = currentUser ?: return false
        val email = user.email?.trim()?.lowercase() ?: return false
        return user.isEmailVerified && (
            email.endsWith("@siswa.um.edu.my") || email.endsWith("@um.edu.my")
        )
    }

    suspend fun loadOrCreateProfile(user: FirebaseUser, fallbackCommute: CommuteMode): UserProfile {
        val ref = firestore.collection("users").document(user.uid)
        val snapshot = ref.get().await()
        val role = roleForEmail(user.email.orEmpty())
        if (!snapshot.exists()) {
            val recovered = mapOf(
                "uid" to user.uid,
                "email" to user.email.orEmpty().lowercase(),
                "displayName" to (user.displayName?.takeIf(String::isNotBlank)
                    ?: user.email.orEmpty().substringBefore('@')),
                "matricOrStaffId" to "",
                "facultyOrCollege" to "Universiti Malaya",
                "role" to role.name,
                "commuteMode" to fallbackCommute.name,
                "subscribedZoneIds" to defaultSubscribedZones,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(recovered).await()
            return profileFromMap(recovered, user, fallbackCommute)
        }
        return profileFromMap(snapshot.data.orEmpty(), user, fallbackCommute)
    }

    suspend fun createProfile(
        user: FirebaseUser,
        displayName: String,
        matricOrStaffId: String,
        facultyOrCollege: String,
        commuteMode: CommuteMode
    ): UserProfile {
        val role = roleForEmail(user.email.orEmpty())
        val profile = mapOf(
            "uid" to user.uid,
            "email" to user.email.orEmpty().lowercase(),
            "displayName" to displayName.trim(),
            "matricOrStaffId" to matricOrStaffId.trim().uppercase(),
            "facultyOrCollege" to facultyOrCollege.trim(),
            "role" to role.name,
            "commuteMode" to commuteMode.name,
            "subscribedZoneIds" to defaultSubscribedZones,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection("users").document(user.uid).set(profile).await()
        return profileFromMap(profile, user, commuteMode)
    }

    suspend fun updatePreferences(
        userId: String,
        commuteMode: CommuteMode,
        subscribedZoneIds: Set<String>
    ) {
        firestore.collection("users").document(userId).update(
            mapOf(
                "commuteMode" to commuteMode.name,
                "subscribedZoneIds" to subscribedZoneIds.toList(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun createReport(report: IncidentReport, userId: String) {
        check(isVerifiedEligibleUser() && currentUser?.uid == userId) {
            "Please verify your UM email and sign in to publish a report."
        }
        val cloudReport = mapOf(
            "reportId" to report.id,
            "zoneId" to report.zoneId,
            "zoneName" to report.zoneName,
            "reporterUid" to userId,
            "reporterName" to report.reporterName.take(80),
            "reporterBadge" to report.reporterBadge.take(80),
            "hazardType" to report.hazardType.name,
            "waterDepthLevel" to report.waterDepthLevel.name,
            "estimatedDepthCm" to report.estimatedDepthCm.coerceIn(0, 200),
            "severity" to report.severity.name,
            "description" to report.description.take(500),
            "photoAvailable" to false,
            "photoIsDeviceLocal" to (report.photoUri != null),
            "aiVerified" to false,
            "aiVerificationSource" to "UNVERIFIED",
            "aiConfidencePercent" to 0,
            "aiVerificationSummary" to "No server-side AI verification is configured.",
            "createdAt" to FieldValue.serverTimestamp(),
            "lastVerifiedAt" to FieldValue.serverTimestamp()
        )
        val reportRef = firestore.collection("reports").document(report.id)
        try {
            reportRef.set(cloudReport).await()
        } catch (error: FirebaseFirestoreException) {
            if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw error
            val existing = reportRef.get().await()
            val isSameReport = existing.exists() &&
                existing.getString("reporterUid") == userId &&
                existing.getString("zoneId") == report.zoneId &&
                existing.getString("hazardType") == report.hazardType.name &&
                existing.getLong("estimatedDepthCm")?.toInt() == report.estimatedDepthCm.coerceIn(0, 200)
            if (!isSameReport) throw error
        }
    }

    suspend fun castVote(reportId: String, userId: String, voteType: String) {
        check(isVerifiedEligibleUser() && currentUser?.uid == userId) {
            "Only verified UM accounts can vote."
        }
        require(voteType == "STILL_FLOODED" || voteType == "CLEAR")
        firestore.collection("reports").document(reportId)
            .collection("votes").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "voteType" to voteType,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    fun observeReports(): Flow<List<IncidentReport>> = callbackFlow {
        val reportDocs = linkedMapOf<String, DocumentSnapshot>()
        val counts = mutableMapOf<String, Pair<Int, Int>>()
        val voteListeners = mutableMapOf<String, ListenerRegistration>()

        fun emitReports() {
            val reports = reportDocs.mapNotNull { (id, doc) ->
                doc.toIncidentReport(id, counts[id] ?: (0 to 0))
            }.sortedByDescending { it.createdAtEpochMs }
            trySend(reports)
        }

        val reportsListener = firestore.collection("reports")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                val currentIds = snapshot.documents.map { it.id }.toSet()
                (reportDocs.keys - currentIds).forEach { removedId ->
                    reportDocs.remove(removedId)
                    voteListeners.remove(removedId)?.remove()
                    counts.remove(removedId)
                }
                snapshot.documents.forEach { doc ->
                    val id = doc.id
                    reportDocs[id] = doc
                    if (id !in voteListeners) {
                        voteListeners[id] = firestore.collection("reports").document(id)
                            .collection("votes")
                            .addSnapshotListener { voteSnapshot, voteError ->
                                if (voteError != null) {
                                    close(voteError)
                                    return@addSnapshotListener
                                }
                                if (voteSnapshot != null) {
                                    val stillFlooded = voteSnapshot.documents.count {
                                        it.getString("voteType") == "STILL_FLOODED"
                                    }
                                    val clear = voteSnapshot.documents.count {
                                        it.getString("voteType") == "CLEAR"
                                    }
                                    counts[id] = stillFlooded to clear
                                    emitReports()
                                }
                            }
                    }
                }
                emitReports()
            }

        awaitClose {
            reportsListener.remove()
            voteListeners.values.forEach(ListenerRegistration::remove)
        }
    }

    private fun profileFromMap(
        data: Map<String, Any>,
        user: FirebaseUser,
        fallbackCommute: CommuteMode
    ): UserProfile {
        val role = roleForEmail(user.email.orEmpty())
        val commute = (data["commuteMode"] as? String)
            ?.let { runCatching { CommuteMode.valueOf(it) }.getOrNull() }
            ?: fallbackCommute
        val subscriptions = (data["subscribedZoneIds"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?.toSet()
            ?: defaultSubscribedZones
        return UserProfile(
            userId = user.uid,
            email = user.email.orEmpty().lowercase(),
            displayName = (data["displayName"] as? String)
                ?.takeIf(String::isNotBlank)
                ?: user.email.orEmpty().substringBefore('@'),
            matricOrStaffId = data["matricOrStaffId"] as? String ?: "",
            facultyOrCollege = data["facultyOrCollege"] as? String ?: "Universiti Malaya",
            role = role,
            isLoggedIn = true,
            commuteMode = commute,
            subscribedZoneIds = subscriptions,
            isEmailVerified = user.isEmailVerified
        )
    }

    private fun roleForEmail(email: String): UserRole =
        if (email.trim().lowercase().endsWith("@um.edu.my")) UserRole.STAFF else UserRole.SISWA

    private fun DocumentSnapshot.toIncidentReport(
        id: String,
        voteCounts: Pair<Int, Int>
    ): IncidentReport? {
        val hazard = getString("hazardType")?.let {
            runCatching { HazardType.valueOf(it) }.getOrNull()
        } ?: return null
        val depthLevel = getString("waterDepthLevel")?.let {
            runCatching { WaterDepthLevel.valueOf(it) }.getOrNull()
        } ?: WaterDepthLevel.ANKLE_DEEP
        val depthCm = getLong("estimatedDepthCm")?.toInt() ?: depthLevel.typicalDepthCm
        val stillFlooded = voteCounts.first
        val clear = voteCounts.second
        val isCleared = clear >= 3 && clear > stillFlooded
        val createdAt = (get("createdAt") as? Timestamp)?.toDate()?.time ?: 0L
        val lastVerified = (get("lastVerifiedAt") as? Timestamp)?.toDate()?.time ?: createdAt
        return IncidentReport(
            id = id,
            zoneId = getString("zoneId") ?: return null,
            zoneName = getString("zoneName") ?: "UM Campus",
            reporterUserId = getString("reporterUid") ?: "",
            reporterName = getString("reporterName") ?: "UM community member",
            reporterBadge = getString("reporterBadge") ?: "UM Community",
            hazardType = hazard,
            waterDepthLevel = depthLevel,
            estimatedDepthCm = depthCm,
            severity = getString("severity")?.let {
                runCatching { HazardSeverity.valueOf(it) }.getOrNull()
            } ?: depthLevel.defaultSeverity,
            description = getString("description") ?: "",
            photoUri = null,
            upvotesStillFlooded = stillFlooded,
            clearVotes = clear,
            isCleared = isCleared,
            aiVerified = false,
            aiEstimatedSeverityLabel = "Community report",
            aiConfidencePercent = 0,
            aiVerificationSummary = "Community-submitted report. AI verification is not server-trusted.",
            createdAtEpochMs = createdAt,
            lastVerifiedEpochMs = lastVerified,
            syncStatus = if (metadata.hasPendingWrites()) "PENDING" else "SYNCED",
            aiVerificationSource = "UNVERIFIED",
            photoIsDeviceLocal = getBoolean("photoIsDeviceLocal") == true,
            isDemoData = false
        )
    }

    companion object {
        private val defaultSubscribedZones = setOf(
            "gate_kl", "zone_fsktm", "zone_kk8_kk10", "zone_kk12", "zone_tasik_varsiti"
        )
    }
}
