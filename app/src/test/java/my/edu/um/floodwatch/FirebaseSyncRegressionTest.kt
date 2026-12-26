package my.edu.um.floodwatch

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.repository.ConnectivitySyncCoordinator
import my.edu.um.floodwatch.data.repository.mergeRemoteReportWithLocalState
import my.edu.um.floodwatch.data.repository.RemoteUnsafeTransitionTracker
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.IncidentReport
import my.edu.um.floodwatch.domain.model.WaterDepthLevel
import my.edu.um.floodwatch.domain.model.ZoneCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicInteger

class FirebaseSyncRegressionTest {

    @Test
    fun connectivityCoordinator_flushesOnActualReconnectAndSerializesRequests() = runBlocking {
        val online = MutableStateFlow(false)
        val simulatedOffline = MutableStateFlow(false)
        val calls = AtomicInteger()
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val coordinator = ConnectivitySyncCoordinator(online, simulatedOffline, scope) {
            val call = calls.incrementAndGet()
            if (call == 1) {
                firstEntered.complete(Unit)
                releaseFirst.await()
            }
            call
        }

        try {
            online.value = true
            withTimeout(2_000) { firstEntered.await() }
            val concurrentRequest = launch { coordinator.flushNow() }
            releaseFirst.complete(Unit)
            concurrentRequest.join()
            assertEquals(2, calls.get())

            online.value = false
            kotlinx.coroutines.delay(50)
            simulatedOffline.value = true
            online.value = true
            kotlinx.coroutines.delay(50)
            assertEquals(2, calls.get())
            simulatedOffline.value = false
            withTimeout(2_000) {
                while (calls.get() < 3) kotlinx.coroutines.delay(10)
            }
            assertEquals(3, calls.get())
        } finally {
            coordinator.close()
            scope.cancel()
        }
    }

    @Test
    fun remoteUnsafeTracker_ignoresInitialAndRepeatedSnapshotsAndPendingReports() {
        val tracker = RemoteUnsafeTransitionTracker()
        val zone = UmSeedData.defaultZones().first { it.id == "zone_fsktm" }.copy(
            category = ZoneCategory.HOTSPOT_ROAD,
            baseSeverity = HazardSeverity.SAFE,
            waterDepthCm = 0,
            activeHazardType = HazardType.NONE
        )
        val subscribed = setOf(zone.id)
        val report = floodReport("remote-1", zone.id, "SYNCED")

        assertTrue(tracker.update(emptyList(), listOf(zone), subscribed, CommuteMode.CAR_SEDAN).isEmpty())
        assertEquals(1, tracker.update(listOf(report), listOf(zone), subscribed, CommuteMode.CAR_SEDAN).size)
        assertTrue(tracker.update(listOf(report), listOf(zone), subscribed, CommuteMode.CAR_SEDAN).isEmpty())
    }

    @Test
    fun remoteUnsafeTracker_doesNotAlertForUnconfirmedOrUnsubscribedReports() {
        val tracker = RemoteUnsafeTransitionTracker()
        val zone = UmSeedData.defaultZones().first { it.id == "zone_fsktm" }.copy(
            baseSeverity = HazardSeverity.SAFE,
            waterDepthCm = 0,
            activeHazardType = HazardType.NONE
        )

        tracker.update(emptyList(), listOf(zone), setOf(zone.id), CommuteMode.CAR_SEDAN)
        assertTrue(
            tracker.update(
                listOf(floodReport("pending", zone.id, "PENDING")),
                listOf(zone),
                setOf(zone.id),
                CommuteMode.CAR_SEDAN
            ).isEmpty()
        )
        assertEquals(
            1,
            tracker.update(
                listOf(floodReport("pending", zone.id, "SYNCED")),
                listOf(zone),
                setOf(zone.id),
                CommuteMode.CAR_SEDAN
            ).size
        )

        val unsubscribedTracker = RemoteUnsafeTransitionTracker()
        unsubscribedTracker.update(emptyList(), listOf(zone), emptySet(), CommuteMode.CAR_SEDAN)
        assertTrue(
            unsubscribedTracker.update(
                listOf(floodReport("unsubscribed", zone.id, "SYNCED")),
                listOf(zone),
                emptySet(),
                CommuteMode.CAR_SEDAN
            ).isEmpty()
        )
    }

    @Test
    fun remoteMerge_preservesLocalPhotoAndAiWithoutPromotingPendingWrites() {
        val local = floodReport("local-report", "zone_fsktm", "PENDING").copy(
            photoUri = "content://local-photo/123",
            photoIsDeviceLocal = true,
            aiVerified = true,
            aiEstimatedSeverityLabel = "Gemini result",
            aiConfidencePercent = 87,
            aiVerificationSummary = "Device-local Gemini analysis",
            aiVerificationSource = "GEMINI_API"
        )
        val pendingRemote = floodReport("local-report", "zone_fsktm", "PENDING").copy(
            photoUri = null,
            aiVerified = false,
            aiConfidencePercent = 0,
            aiVerificationSource = "UNVERIFIED"
        )

        val pendingMerge = mergeRemoteReportWithLocalState(pendingRemote, local)
        assertEquals(local.photoUri, pendingMerge.photoUri)
        assertEquals("GEMINI_API", pendingMerge.aiVerificationSource)
        assertEquals(87, pendingMerge.aiConfidencePercent)
        assertEquals("PENDING", pendingMerge.syncStatus)

        val confirmedMerge = mergeRemoteReportWithLocalState(pendingRemote.copy(syncStatus = "SYNCED"), local)
        assertEquals("SYNCED", confirmedMerge.syncStatus)
        assertEquals("UNVERIFIED", pendingRemote.aiVerificationSource)
        assertEquals(0, pendingRemote.aiConfidencePercent)
    }

    private fun floodReport(id: String, zoneId: String, syncStatus: String) = IncidentReport(
        id = id,
        zoneId = zoneId,
        zoneName = "FSKTM",
        reporterName = "Verified UM user",
        reporterBadge = "Student",
        hazardType = HazardType.FLOOD,
        waterDepthLevel = WaterDepthLevel.KNEE_DEEP,
        estimatedDepthCm = 40,
        severity = HazardSeverity.UNSAFE,
        description = "Flood report",
        photoUri = null,
        upvotesStillFlooded = 1,
        clearVotes = 0,
        isCleared = false,
        aiVerified = false,
        aiEstimatedSeverityLabel = "Community report",
        aiConfidencePercent = 0,
        aiVerificationSummary = "Unverified by cloud",
        createdAtEpochMs = 100,
        lastVerifiedEpochMs = 100,
        syncStatus = syncStatus,
        aiVerificationSource = "UNVERIFIED"
    )
}
