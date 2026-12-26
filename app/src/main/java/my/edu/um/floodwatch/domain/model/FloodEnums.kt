package my.edu.um.floodwatch.domain.model

enum class HazardSeverity(
    val displayLabel: String,
    val shortLabel: String,
    val actionGuidance: String
) {
    SAFE(
        displayLabel = "Safe",
        shortLabel = "SAFE",
        actionGuidance = "Clear for normal campus transit"
    ),
    CAUTION(
        displayLabel = "Caution / Ankle-Deep",
        shortLabel = "CAUTION",
        actionGuidance = "Proceed slowly; motorcycles & low cars avoid curb pooling"
    ),
    UNSAFE(
        displayLabel = "Unsafe (Road/Walkway Flooded)",
        shortLabel = "UNSAFE",
        actionGuidance = "Do NOT enter floodwater; take recommended UM detour"
    )
}

enum class CommuteMode(
    val label: String,
    val shortLabel: String,
    val maxSafeDepthCm: Int,
    val maxCautionDepthCm: Int,
    val thresholdNote: String
) {
    PEDESTRIAN(
        label = "Pedestrian / Walking",
        shortLabel = "Pedestrian",
        maxSafeDepthCm = 5,
        maxCautionDepthCm = 18,
        thresholdNote = "Safe <= 5 cm | Caution <= 18 cm (uses sheltered walkways when available)"
    ),
    CAR_SEDAN(
        label = "Driving Car",
        shortLabel = "Sedan",
        maxSafeDepthCm = 10,
        maxCautionDepthCm = 24,
        thresholdNote = "Safe <= 10 cm | Caution <= 24 cm (> 25 cm risks air-intake stall)"
    ),
    MOTORCYCLE(
        label = "Riding Motorcycle",
        shortLabel = "Motorcycle",
        maxSafeDepthCm = 7,
        maxCautionDepthCm = 14,
        thresholdNote = "Safe <= 7 cm | Caution <= 14 cm (strictest threshold for exhaust & traction)"
    ),
    SHUTTLE_BUS(
        label = "UM Shuttle Bus",
        shortLabel = "Shuttle Bus",
        maxSafeDepthCm = 16,
        maxCautionDepthCm = 32,
        thresholdNote = "Safe <= 16 cm | Caution <= 32 cm (reroutes if UM gate is barricaded)"
    )
}

enum class ZoneCategory(val label: String) {
    GATE("Campus Gate"),
    FACULTY("Faculty & Academic"),
    HOTSPOT_ROAD("Campus Road & Hotspot"),
    PARKING_LOW_LYING("Low-Lying Parking"),
    WALKWAY("Pedestrian Walkway"),
    RESIDENTIAL_COLLEGE("Kolej Kediaman (KK)")
}

enum class MapLayerFilter(val label: String) {
    ALL("All Zones"),
    PEDESTRIAN_WALKWAYS("Pedestrian Walkways"),
    VEHICLES("Vehicles (Sedan/Motorcycle)"),
    HISTORICAL_HOTSPOTS("Historical Flood & Low-Lying Parking")
}

enum class HazardType(val label: String) {
    NONE("Clear / Normal"),
    FLOOD("Flooded Road / Walkway"),
    FALLEN_TREE("Fallen Tree / Debris"),
    BLOCKED_DRAIN("Blocked Drain"),
    SLOW_DRAINING("Slow-Draining Spot")
}

enum class WaterDepthLevel(
    val label: String,
    val typicalDepthCm: Int,
    val defaultSeverity: HazardSeverity
) {
    PUDDLE("Puddle (< 8 cm)", 6, HazardSeverity.SAFE),
    ANKLE_DEEP("Ankle-deep (10-20 cm)", 16, HazardSeverity.CAUTION),
    KNEE_DEEP("Knee-deep (30-45 cm)", 36, HazardSeverity.UNSAFE),
    IMPASSABLE("Impassable (> 50 cm)", 55, HazardSeverity.UNSAFE)
}

enum class UserRole(val badgeLabel: String) {
    SISWA("UM Siswa"),
    STAFF("UM Staff"),
    GUEST("Guest Visitor")
}

enum class FeedSortOption(val label: String) {
    RECENCY("Most Recent"),
    PROXIMITY_ZONE("Proximity / Subscribed Zone")
}

data class PassabilityBreakdown(
    val sedan: HazardSeverity,
    val motorcycle: HazardSeverity,
    val pedestrian: HazardSeverity
) {
    companion object {
        fun fromWaterDepth(
            depthCm: Int,
            hazardType: HazardType = HazardType.NONE,
            shelteredWalkwayAvailable: Boolean = false
        ): PassabilityBreakdown {
            val treeBlocked = hazardType == HazardType.FALLEN_TREE && depthCm >= 12
            val sedan = when {
                treeBlocked || depthCm > CommuteMode.CAR_SEDAN.maxCautionDepthCm -> HazardSeverity.UNSAFE
                hazardType == HazardType.FALLEN_TREE || depthCm > CommuteMode.CAR_SEDAN.maxSafeDepthCm -> HazardSeverity.CAUTION
                else -> HazardSeverity.SAFE
            }
            val motorcycle = when {
                treeBlocked || depthCm > CommuteMode.MOTORCYCLE.maxCautionDepthCm -> HazardSeverity.UNSAFE
                hazardType == HazardType.FALLEN_TREE || depthCm > CommuteMode.MOTORCYCLE.maxSafeDepthCm -> HazardSeverity.CAUTION
                else -> HazardSeverity.SAFE
            }
            val pedestrian = when {
                depthCm > 35 && !shelteredWalkwayAvailable -> HazardSeverity.UNSAFE
                depthCm > CommuteMode.PEDESTRIAN.maxCautionDepthCm && shelteredWalkwayAvailable -> HazardSeverity.CAUTION
                depthCm > CommuteMode.PEDESTRIAN.maxCautionDepthCm -> HazardSeverity.UNSAFE
                depthCm > CommuteMode.PEDESTRIAN.maxSafeDepthCm -> HazardSeverity.CAUTION
                else -> HazardSeverity.SAFE
            }
            return PassabilityBreakdown(
                sedan = sedan,
                motorcycle = motorcycle,
                pedestrian = pedestrian
            )
        }

        fun evaluateForCommuteMode(
            depthCm: Int,
            commuteMode: CommuteMode,
            hazardType: HazardType = HazardType.NONE,
            shelteredWalkwayAvailable: Boolean = false
        ): HazardSeverity {
            val breakdown = fromWaterDepth(depthCm, hazardType, shelteredWalkwayAvailable)
            return when (commuteMode) {
                CommuteMode.CAR_SEDAN -> breakdown.sedan
                CommuteMode.MOTORCYCLE -> breakdown.motorcycle
                CommuteMode.PEDESTRIAN -> breakdown.pedestrian
                CommuteMode.SHUTTLE_BUS -> when {
                    hazardType == HazardType.FALLEN_TREE && depthCm >= 15 -> HazardSeverity.UNSAFE
                    depthCm > CommuteMode.SHUTTLE_BUS.maxCautionDepthCm -> HazardSeverity.UNSAFE
                    depthCm > CommuteMode.SHUTTLE_BUS.maxSafeDepthCm || hazardType == HazardType.FALLEN_TREE -> HazardSeverity.CAUTION
                    else -> HazardSeverity.SAFE
                }
            }
        }
    }
}
