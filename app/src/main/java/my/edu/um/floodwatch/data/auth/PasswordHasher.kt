package my.edu.um.floodwatch.data.auth

import my.edu.um.floodwatch.domain.model.UserRole
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class HashedPassword(
    val hashBase64: String,
    val saltBase64: String,
    val iterations: Int = PasswordHasher.PBKDF2_ITERATIONS
)

object PasswordHasher {
    const val PBKDF2_ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun hashPassword(plainPassword: String, existingSaltBase64: String? = null): HashedPassword {
        val salt = if (existingSaltBase64 != null) {
            Base64.getUrlDecoder().decode(existingSaltBase64)
        } else {
            ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        }
        val spec = PBEKeySpec(plainPassword.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        val hashBytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return HashedPassword(
            hashBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(hashBytes),
            saltBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(salt),
            iterations = PBKDF2_ITERATIONS
        )
    }

    fun verifyPassword(
        plainPassword: String,
        expectedHashBase64: String,
        saltBase64: String
    ): Boolean {
        if (plainPassword.isBlank() || expectedHashBase64.isBlank() || saltBase64.isBlank()) {
            return false
        }
        return runCatching {
            val computed = hashPassword(plainPassword, saltBase64)
            val a = Base64.getUrlDecoder().decode(computed.hashBase64)
            val b = Base64.getUrlDecoder().decode(expectedHashBase64)
            MessageDigest.isEqual(a, b)
        }.getOrDefault(false)
    }

    fun validateUmEmailAndResolveRole(rawEmail: String): Result<Pair<String, UserRole>> {
        val normalized = rawEmail.trim().lowercase()
        val localPart = normalized.substringBefore("@", "")
        if (localPart.length < 2 || !localPart.matches(Regex("^[a-z0-9._-]+$"))) {
            return Result.failure(
                IllegalArgumentException("Enter a valid UM email username (letters, numbers, '.', '_', '-').")
            )
        }
        val role = when {
            normalized.endsWith("@siswa.um.edu.my") -> UserRole.SISWA
            normalized.endsWith("@um.edu.my") -> UserRole.STAFF
            else -> return Result.failure(
                IllegalArgumentException("Only official Universiti Malaya emails (@siswa.um.edu.my or @um.edu.my) are allowed.")
            )
        }
        return Result.success(normalized to role)
    }

    fun validatePasswordStrength(password: String): Result<Unit> {
        if (password.length < 8) {
            return Result.failure(
                IllegalArgumentException("Password must be at least 8 characters long.")
            )
        }
        if (!password.any { it.isLetter() } || !password.any { it.isDigit() }) {
            return Result.failure(
                IllegalArgumentException("Password must contain at least one letter and one number.")
            )
        }
        return Result.success(Unit)
    }

    /**
     * Generates a compact signed JWT-like Bearer token signed with HMAC-SHA256.
     */
    fun generateSignedToken(
        userId: String,
        email: String,
        role: UserRole,
        issuedAtMs: Long,
        expiresAtMs: Long,
        signingSecret: String
    ): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val headerJson = """{"alg":"HS256","typ":"JWT"}"""
        val payloadJson =
            """{"sub":"$userId","email":"$email","role":"${role.name}","iat":${issuedAtMs / 1000},"exp":${expiresAtMs / 1000}}"""
        val unsignedToken =
            "${encoder.encodeToString(headerJson.toByteArray())}.${encoder.encodeToString(payloadJson.toByteArray())}"

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(signingSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val sig = encoder.encodeToString(mac.doFinal(unsignedToken.toByteArray(Charsets.UTF_8)))
        return "$unsignedToken.$sig"
    }
}
