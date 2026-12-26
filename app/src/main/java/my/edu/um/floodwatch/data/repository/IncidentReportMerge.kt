package my.edu.um.floodwatch.data.repository

import my.edu.um.floodwatch.domain.model.IncidentReport

/** Adds device-only media and AI results to a cloud report without changing its shared fields. */
internal fun mergeRemoteReportWithLocalState(
    remote: IncidentReport,
    local: IncidentReport?
): IncidentReport {
    if (local == null) return remote

    val syncStatus = if (remote.syncStatus == "PENDING" && local.syncStatus != "SYNCED") {
        local.syncStatus
    } else {
        remote.syncStatus
    }
    return remote.copy(
        photoUri = local.photoUri ?: remote.photoUri,
        photoIsDeviceLocal = local.photoUri != null || local.photoIsDeviceLocal || remote.photoIsDeviceLocal,
        aiVerified = local.aiVerified,
        aiEstimatedSeverityLabel = local.aiEstimatedSeverityLabel,
        aiConfidencePercent = local.aiConfidencePercent,
        aiVerificationSummary = local.aiVerificationSummary,
        aiVerificationSource = local.aiVerificationSource,
        syncStatus = syncStatus
    )
}
