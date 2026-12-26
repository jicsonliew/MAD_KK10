package my.edu.um.floodwatch.data.repository

import my.edu.um.floodwatch.domain.model.CampusZone
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.IncidentReport

/** Tracks only confirmed remote report IDs so cached and pending snapshots never alert. */
internal class RemoteUnsafeTransitionTracker {
    private var previousConfirmedReportIds: Set<String>? = null
    private var previousUnsafeSubscribedZoneIds: Set<String> = emptySet()

    fun update(
        reports: List<IncidentReport>,
        baseZones: List<CampusZone>,
        subscribedZoneIds: Set<String>,
        commuteMode: CommuteMode
    ): List<CampusZone> {
        val confirmedReports = reports.filter {
            it.syncStatus == "SYNCED" && !it.isDemoData
        }
        val confirmedIds = confirmedReports.mapTo(mutableSetOf(), IncidentReport::id)
        val newConfirmedReports = previousConfirmedReportIds?.let { previous ->
            confirmedReports.filterNot { it.id in previous }
        }.orEmpty()

        val reportsByZone = confirmedReports
            .filterNot(IncidentReport::isCleared)
            .groupBy(IncidentReport::zoneId)
        val zonesWithReports = baseZones.map { zone ->
            val report = reportsByZone[zone.id]?.maxByOrNull(IncidentReport::estimatedDepthCm)
            if (report == null) zone else zone.copy(
                baseSeverity = maxOf(zone.baseSeverity, report.severity),
                waterDepthCm = maxOf(zone.waterDepthCm, report.estimatedDepthCm),
                activeHazardType = report.hazardType,
                advisoryNote = report.description,
                lastUpdatedEpochMs = maxOf(zone.lastUpdatedEpochMs, report.lastVerifiedEpochMs)
            )
        }
        val unsafeSubscribedZones = zonesWithReports.filter {
            it.id in subscribedZoneIds && it.effectiveSeverity(commuteMode) == HazardSeverity.UNSAFE
        }
        val unsafeIds = unsafeSubscribedZones.mapTo(mutableSetOf(), CampusZone::id)
        val newlyUnsafeIds = unsafeIds - previousUnsafeSubscribedZoneIds
        val zonesCausedByNewReports = newConfirmedReports.mapTo(mutableSetOf(), IncidentReport::zoneId)

        val alerts = unsafeSubscribedZones.filter {
            it.id in newlyUnsafeIds && it.id in zonesCausedByNewReports
        }
        previousConfirmedReportIds = confirmedIds
        previousUnsafeSubscribedZoneIds = unsafeIds
        return alerts
    }
}
