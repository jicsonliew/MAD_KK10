package my.edu.um.floodwatch.data.auth

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import my.edu.um.floodwatch.domain.model.AuthSession
import my.edu.um.floodwatch.domain.model.UserRole
import java.util.UUID

class SessionTokenManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "um_floodwatch_auth_session"
        private const val KEY_SIGNING_SECRET = "hmac_signing_secret"
        private const val KEY_USER_ID = "active_user_id"
        private const val KEY_EMAIL = "active_email"
        private const val KEY_ROLE = "active_role"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_ISSUED_AT = "issued_at_ms"
        private const val KEY_EXPIRES_AT = "expires_at_ms"
        private const val KEY_EMAIL_VERIFIED = "email_verified"
        private const val KEY_IS_FIREBASE = "is_firebase_user"
        private const val KEY_IS_DEMO = "is_demo_account"

        private const val TOKEN_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days
        private const val FIREBASE_MANAGED_SESSION_MARKER = "firebase-auth-managed"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val signingSecret: String by lazy {
        prefs.getString(KEY_SIGNING_SECRET, null) ?: UUID.randomUUID().toString().replace("-", "").also {
            prefs.edit().putString(KEY_SIGNING_SECRET, it).apply()
        }
    }

    private val _sessionFlow = MutableStateFlow(loadPersistedSession())
    val sessionFlow: StateFlow<AuthSession?> = _sessionFlow.asStateFlow()

    fun issueNewSession(
        userId: String,
        email: String,
        role: UserRole,
        remoteAccessToken: String? = null,
        remoteRefreshToken: String? = null,
        isEmailVerified: Boolean = false,
        isFirebaseUser: Boolean = false,
        isDemoAccount: Boolean = false
    ): AuthSession {
        val now = System.currentTimeMillis()
        val expiresAt = now + TOKEN_TTL_MS
        val accessToken = remoteAccessToken ?: if (isFirebaseUser) {
            FIREBASE_MANAGED_SESSION_MARKER
        } else {
            PasswordHasher.generateSignedToken(
                userId = userId,
                email = email,
                role = role,
                issuedAtMs = now,
                expiresAtMs = expiresAt,
                signingSecret = signingSecret
            )
        }
        val refreshToken = remoteRefreshToken ?: if (isFirebaseUser) {
            ""
        } else {
            "um_rt_" + UUID.randomUUID().toString().replace("-", "")
        }

        val session = AuthSession(
            userId = userId,
            email = email,
            role = role,
            accessToken = accessToken,
            refreshToken = refreshToken,
            issuedAtEpochMs = now,
            expiresAtEpochMs = expiresAt,
            isEmailVerified = isEmailVerified,
            isFirebaseUser = isFirebaseUser,
            isDemoAccount = isDemoAccount
        )
        persistSession(session)
        _sessionFlow.value = session
        return session
    }

    fun currentValidBearerToken(): String? {
        val current = _sessionFlow.value ?: return null
        if (current.isFirebaseUser) return null
        if (current.expiresAtEpochMs <= System.currentTimeMillis()) {
            // Auto-rotate expired local session if refresh token is present
            if (current.refreshToken.isNotBlank()) {
                return issueNewSession(current.userId, current.email, current.role).accessToken
            }
            clearSession()
            return null
        }
        return current.accessToken
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_ROLE)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_ISSUED_AT)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_EMAIL_VERIFIED)
            .remove(KEY_IS_FIREBASE)
            .remove(KEY_IS_DEMO)
            .apply()
        _sessionFlow.value = null
    }

    private fun persistSession(session: AuthSession) {
        prefs.edit()
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_ROLE, session.role.name)
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putLong(KEY_ISSUED_AT, session.issuedAtEpochMs)
            .putLong(KEY_EXPIRES_AT, session.expiresAtEpochMs)
            .putBoolean(KEY_EMAIL_VERIFIED, session.isEmailVerified)
            .putBoolean(KEY_IS_FIREBASE, session.isFirebaseUser)
            .putBoolean(KEY_IS_DEMO, session.isDemoAccount)
            .apply()
    }

    private fun loadPersistedSession(): AuthSession? {
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val roleStr = prefs.getString(KEY_ROLE, null) ?: return null
        val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, "") ?: ""
        val issuedAt = prefs.getLong(KEY_ISSUED_AT, 0L)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (expiresAt <= System.currentTimeMillis()) return null

        val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.GUEST)
        return AuthSession(
            userId = userId,
            email = email,
            role = role,
            accessToken = accessToken,
            refreshToken = refreshToken,
            issuedAtEpochMs = issuedAt,
            expiresAtEpochMs = expiresAt,
            isEmailVerified = prefs.getBoolean(KEY_EMAIL_VERIFIED, false),
            isFirebaseUser = prefs.getBoolean(KEY_IS_FIREBASE, false),
            isDemoAccount = prefs.getBoolean(KEY_IS_DEMO, false)
        )
    }

}
