package my.edu.um.floodwatch

import my.edu.um.floodwatch.data.auth.PasswordHasher
import my.edu.um.floodwatch.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthBackendSecurityTest {

    @Test
    fun pbkdf2Hasher_saltsUniquely_andVerifiesCorrectly() {
        val first = PasswordHasher.hashPassword("UmSiswa2026!")
        val second = PasswordHasher.hashPassword("UmSiswa2026!")

        // Two hashes of the exact same password must have different salts & ciphertext
        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)

        assertTrue(PasswordHasher.verifyPassword("UmSiswa2026!", first.hashBase64, first.saltBase64))
        assertFalse(PasswordHasher.verifyPassword("WrongPassword123", first.hashBase64, first.saltBase64))
        assertFalse(PasswordHasher.verifyPassword("", first.hashBase64, first.saltBase64))
    }

    @Test
    fun umEmailValidator_enforcesOfficialSiswaAndStaffDomains() {
        val siswa = PasswordHasher.validateUmEmailAndResolveRole("  Aiman.Hakim@SISWA.um.edu.my ")
        assertTrue(siswa.isSuccess)
        assertEquals("aiman.hakim@siswa.um.edu.my", siswa.getOrThrow().first)
        assertEquals(UserRole.SISWA, siswa.getOrThrow().second)

        val staff = PasswordHasher.validateUmEmailAndResolveRole("farah.nadia@um.edu.my")
        assertTrue(staff.isSuccess)
        assertEquals(UserRole.STAFF, staff.getOrThrow().second)

        val external = PasswordHasher.validateUmEmailAndResolveRole("student@gmail.com")
        assertTrue(external.isFailure)
    }

    @Test
    fun passwordStrength_andSignedJwtBearerGeneration_workAsExpected() {
        assertTrue(PasswordHasher.validatePasswordStrength("short1").isFailure)
        assertTrue(PasswordHasher.validatePasswordStrength("onlyletters").isFailure)
        assertTrue(PasswordHasher.validatePasswordStrength("123456789").isFailure)
        assertTrue(PasswordHasher.validatePasswordStrength("UmFlood2026").isSuccess)

        val jwt = PasswordHasher.generateSignedToken(
            userId = "usr_siswa_aiman",
            email = "aiman.hakim@siswa.um.edu.my",
            role = UserRole.SISWA,
            issuedAtMs = 1_700_000_000_000L,
            expiresAtMs = 1_700_604_800_000L,
            signingSecret = "test_um_hmac_secret_key_2026"
        )
        val segments = jwt.split(".")
        assertEquals(3, segments.size)
        assertTrue(segments.all { it.isNotBlank() })
    }
}
