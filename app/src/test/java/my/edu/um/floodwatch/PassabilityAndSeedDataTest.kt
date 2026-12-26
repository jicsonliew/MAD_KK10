package my.edu.um.floodwatch

import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.repository.chooseConfirmedSafeGate
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.HazardSeverity
import my.edu.um.floodwatch.domain.model.HazardType
import my.edu.um.floodwatch.domain.model.PassabilityBreakdown
import my.edu.um.floodwatch.domain.model.ZoneCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassabilityAndSeedDataTest {

    @Test
    fun ankleDeepWater_isUnsafeForMotorcycle_butCautionForSedan() {
        val breakdown = PassabilityBreakdown.fromWaterDepth(
            depthCm = 18,
            hazardType = HazardType.FLOOD,
            shelteredWalkwayAvailable = false
        )
        assertEquals(HazardSeverity.CAUTION, breakdown.sedan)
        assertEquals(HazardSeverity.UNSAFE, breakdown.motorcycle)
        assertEquals(HazardSeverity.CAUTION, breakdown.pedestrian)
    }

    @Test
    fun kneeDeepWater_isUnsafeAcrossAllVehicles() {
        val breakdown = PassabilityBreakdown.fromWaterDepth(
            depthCm = 38,
            hazardType = HazardType.FLOOD,
            shelteredWalkwayAvailable = false
        )
        assertEquals(HazardSeverity.UNSAFE, breakdown.sedan)
        assertEquals(HazardSeverity.UNSAFE, breakdown.motorcycle)
        assertEquals(HazardSeverity.UNSAFE, breakdown.pedestrian)
    }

    @Test
    fun umPreSeededData_containsAllRequiredGatesHotspotsAndContacts() {
        val zones = UmSeedData.defaultZones()
        val zoneIds = zones.map { it.id }.toSet()
        assertTrue(zoneIds.contains("gate_kl"))
        assertTrue(zoneIds.contains("gate_pj"))
        assertTrue(zoneIds.contains("gate_damansara"))
        assertTrue(zoneIds.contains("gate_16"))
        assertTrue(zoneIds.contains("zone_tasik_varsiti"))
        assertTrue(zoneIds.contains("zone_science_pasum"))
        assertTrue(zoneIds.contains("zone_fsktm"))
        assertTrue(zoneIds.contains("zone_kk8_kk10"))
        assertTrue(zoneIds.contains("zone_kk12"))

        val contacts = UmSeedData.defaultEmergencyContacts()
        assertTrue(contacts.any { it.phoneNumber == "03-7967 7070" })
        assertTrue(contacts.any { it.phoneNumber == "03-7967 3200" })

        val klGate = zones.first { it.id == "gate_kl" }
        assertEquals(HazardSeverity.UNSAFE, klGate.effectiveSeverity(CommuteMode.MOTORCYCLE))
        assertEquals(HazardSeverity.CAUTION, klGate.effectiveSeverity(CommuteMode.CAR_SEDAN))
    }

    @Test
    fun detourSelection_returnsNoGateWhenEveryGateIsUnsafe() {
        val zones = UmSeedData.defaultZones().map { zone ->
            if (zone.category == ZoneCategory.GATE) {
                zone.copy(baseSeverity = HazardSeverity.UNSAFE, waterDepthCm = 60)
            } else {
                zone
            }
        }
        val target = zones.first { it.id == "zone_fsktm" }

        assertEquals(null, chooseConfirmedSafeGate(target, zones, CommuteMode.CAR_SEDAN))
    }
}
