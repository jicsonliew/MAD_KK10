package my.edu.um.floodwatch.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import my.edu.um.floodwatch.data.auth.PasswordHasher
import my.edu.um.floodwatch.data.auth.SessionTokenManager
import my.edu.um.floodwatch.data.local.PendingSyncDao
import my.edu.um.floodwatch.data.local.PendingSyncEntity
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.local.UserAccountDao
import my.edu.um.floodwatch.data.local.UserAccountEntity
import my.edu.um.floodwatch.data.local.UserProfileDao
import my.edu.um.floodwatch.data.local.UserProfileEntity
import my.edu.um.floodwatch.data.remote.BackendChangePasswordRequest
import my.edu.um.floodwatch.data.remote.BackendLoginRequest
import my.edu.um.floodwatch.data.remote.BackendRegisterRequest
import my.edu.um.floodwatch.data.remote.ConnectivityObserver
import my.edu.um.floodwatch.data.remote.FloodBackendApiService
import my.edu.um.floodwatch.domain.model.AuthSession
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.UserProfile
import my.edu.um.floodwatch.domain.model.UserRole
import org.json.JSONObject
import java.util.UUID

class AuthRepository(
    private val userAccountDao: UserAccountDao,
    private val userProfileDao: UserProfileDao,
    private val pendingSyncDao: PendingSyncDao,
    private val sessionTokenManager: SessionTokenManager,
    private val connectivityObserver: ConnectivityObserver,
    private val remoteBackendApi: FloodBackendApiService?
) {

    val activeSessionFlow: StateFlow<AuthSession?> = sessionTokenManager.sessionFlow
    val registeredAccountCountFlow: Flow<Int> = userAccountDao.observeAccountCount()

    val isRemoteBackendConfigured: Boolean
        get() = remoteBackendApi != null

    suspend fun bootstrapAuthStore() = withContext(Dispatchers.IO) {
        if (userAccountDao.countAccounts() == 0) {
            userAccountDao.upsertAccounts(UmSeedData.defaultUserAccounts())
        }
        val currentProfile = userProfileDao.getProfileOnce()
        val persistedSession = sessionTokenManager.sessionFlow.value

        if (persistedSession != null && sessionTokenManager.currentValidBearerToken() != null) {
            if (persistedSession.role == UserRole.GUEST) {
                val base = currentProfile?.toDomain() ?: UmSeedData.defaultUserProfile()
                userProfileDao.upsertProfile(
                    UserProfileEntity.fromDomain(
                        base.copy(
                            userId = persistedSession.userId,
                            email = persistedSession.email,
                            role = UserRole.GUEST,
                            isLoggedIn = true
                        )
                    )
                )
            } else {
                val account = userAccountDao.findById(persistedSession.userId)
                    ?: userAccountDao.findByEmail(persistedSession.email)
                if (account != null) {
                    userProfileDao.upsertProfile(
                        UserProfileEntity.fromDomain(account.toActiveUserProfile(isLoggedIn = true))
                    )
                } else {
                    sessionTokenManager.clearSession()
                    ensureLoggedOutProfile(currentProfile)
                }
            }
        } else {
            ensureLoggedOutProfile(currentProfile)
        }
    }

    private suspend fun ensureLoggedOutProfile(existing: UserProfileEntity?) {
        val base = existing?.toDomain() ?: UmSeedData.defaultUserProfile()
        userProfileDao.upsertProfile(
            UserProfileEntity.fromDomain(base.copy(isLoggedIn = false))
        )
    }

    /**
     * Authenticates an existing UM Siswa (@siswa.um.edu.my) or Staff (@um.edu.my) account
     * against remote REST API (when configured & online) or local PBKDF2-HMAC-SHA256 credential store.
     */
    suspend fun loginWithUmCredentials(
        rawEmail: String,
        password: String
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        val (normalizedEmail, expectedRole) = PasswordHasher.validateUmEmailAndResolveRole(rawEmail)
            .getOrElse { return@withContext Result.failure(it) }

        if (password.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter your UM account password.")
            )
        }

        val now = System.currentTimeMillis()

        // 1. Optional Remote REST Backend authentication if configured & online
        if (remoteBackendApi != null && connectivityObserver.isEffectivelyOnline()) {
            val remoteAuth = runCatching {
                remoteBackendApi.loginAccount(
                    BackendLoginRequest(email = normalizedEmail, password = password)
                )
            }.getOrNull()

            if (remoteAuth != null) {
                val hashed = PasswordHasher.hashPassword(password)
                val syncedEntity = UserAccountEntity(
                    userId = remoteAuth.userId,
                    email = remoteAuth.email.lowercase(),
                    displayName = remoteAuth.displayName,
                    matricOrStaffId = remoteAuth.matricOrStaffId.orEmpty(),
                    facultyOrCollege = remoteAuth.facultyOrCollege ?: "Universiti Malaya",
                    role = remoteAuth.role,
                    passwordHashBase64 = hashed.hashBase64,
                    passwordSaltBase64 = hashed.saltBase64,
                    commuteMode = remoteAuth.commuteMode ?: CommuteMode.CAR_SEDAN.name,
                    subscribedZoneIdsCsv = remoteAuth.subscribedZoneIds?.joinToString(",")
                        ?: "gate_kl,zone_fsktm,zone_tasik_varsiti",
                    createdAtEpochMs = now,
                    lastLoginEpochMs = now
                )
                userAccountDao.upsertAccount(syncedEntity)
                sessionTokenManager.issueNewSession(
                    userId = syncedEntity.userId,
                    email = syncedEntity.email,
                    role = expectedRole,
                    remoteAccessToken = remoteAuth.accessToken,
                    remoteRefreshToken = remoteAuth.refreshToken
                )
                val activeProfile = syncedEntity.toActiveUserProfile(isLoggedIn = true)
                userProfileDao.upsertProfile(UserProfileEntity.fromDomain(activeProfile))
                return@withContext Result.success(activeProfile)
            }
        }

        // 2. Local Cryptographic PBKDF2-HMAC-SHA256 Authentication
        val account = userAccountDao.findByEmail(normalizedEmail)
            ?: return@withContext Result.failure(
                IllegalArgumentException(
                    "No UM account registered for $normalizedEmail. Switch to 'Register UM ID' to create an account."
                )
            )

        val passwordValid = PasswordHasher.verifyPassword(
            plainPassword = password,
            expectedHashBase64 = account.passwordHashBase64,
            saltBase64 = account.passwordSaltBase64
        )
        if (!passwordValid) {
            return@withContext Result.failure(
                IllegalArgumentException("Incorrect password for $normalizedEmail.")
            )
        }

        userAccountDao.updateLastLogin(account.userId, now)
        val role = runCatching { UserRole.valueOf(account.role) }.getOrDefault(expectedRole)
        sessionTokenManager.issueNewSession(
            userId = account.userId,
            email = account.email,
            role = role
        )

        val activeProfile = account.copy(lastLoginEpochMs = now).toActiveUserProfile(isLoggedIn = true)
        userProfileDao.upsertProfile(UserProfileEntity.fromDomain(activeProfile))
        Result.success(activeProfile)
    }

    /**
     * Registers a new UM Siswa or Staff account with PBKDF2-HMAC-SHA256 password hashing,
     * unique email check, Matric/Staff ID metadata, and signed Bearer session issuance.
     */
    suspend fun registerUmAccount(
        rawEmail: String,
        password: String,
        confirmPassword: String,
        displayNameInput: String,
        matricOrStaffIdInput: String,
        facultyOrCollegeInput: String,
        initialCommuteMode: CommuteMode
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        val (normalizedEmail, resolvedRole) = PasswordHasher.validateUmEmailAndResolveRole(rawEmail)
            .getOrElse { return@withContext Result.failure(it) }

        val cleanName = displayNameInput.trim()
        if (cleanName.length < 2) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter your full name (at least 2 characters).")
            )
        }

        PasswordHasher.validatePasswordStrength(password)
            .getOrElse { return@withContext Result.failure(it) }

        if (password != confirmPassword) {
            return@withContext Result.failure(
                IllegalArgumentException("Password and Confirm Password do not match.")
            )
        }

        val existing = userAccountDao.findByEmail(normalizedEmail)
        if (existing != null) {
            return@withContext Result.failure(
                IllegalArgumentException("An account for $normalizedEmail already exists. Please use 'UM Sign In'.")
            )
        }

        val now = System.currentTimeMillis()
        val cleanMatric = matricOrStaffIdInput.trim().uppercase().ifBlank {
            if (resolvedRole == UserRole.SISWA) "SISWA-UM" else "STAFF-UM"
        }
        val cleanFaculty = facultyOrCollegeInput.trim().ifBlank {
            if (resolvedRole == UserRole.SISWA) "FSKTM / Universiti Malaya" else "Universiti Malaya Staff"
        }
        val defaultSubscriptions = setOf(
            "gate_kl",
            "zone_fsktm",
            "zone_kk8_kk10",
            "zone_kk12",
            "zone_tasik_varsiti"
        )

        var userId = "usr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        var remoteAccessToken: String? = null
        var remoteRefreshToken: String? = null

        if (remoteBackendApi != null && connectivityObserver.isEffectivelyOnline()) {
            runCatching {
                remoteBackendApi.registerAccount(
                    BackendRegisterRequest(
                        email = normalizedEmail,
                        password = password,
                        displayName = cleanName,
                        matricOrStaffId = cleanMatric,
                        facultyOrCollege = cleanFaculty,
                        commuteMode = initialCommuteMode.name
                    )
                )
            }.onSuccess { res ->
                userId = res.userId
                remoteAccessToken = res.accessToken
                remoteRefreshToken = res.refreshToken
            }
        }

        val hashed = PasswordHasher.hashPassword(password)
        val newAccount = UserAccountEntity(
            userId = userId,
            email = normalizedEmail,
            displayName = cleanName,
            matricOrStaffId = cleanMatric,
            facultyOrCollege = cleanFaculty,
            role = resolvedRole.name,
            passwordHashBase64 = hashed.hashBase64,
            passwordSaltBase64 = hashed.saltBase64,
            commuteMode = initialCommuteMode.name,
            subscribedZoneIdsCsv = defaultSubscriptions.joinToString(","),
            createdAtEpochMs = now,
            lastLoginEpochMs = now
        )
        userAccountDao.insertNewAccount(newAccount)

        // Queue registration event for backend audit/sync when offline or local-first
        if (remoteAccessToken == null) {
            val payload = JSONObject()
                .put("email", normalizedEmail)
                .put("displayName", cleanName)
                .put("role", resolvedRole.name)
                .put("matricOrStaffId", cleanMatric)
                .put("facultyOrCollege", cleanFaculty)
                .toString()
            pendingSyncDao.enqueueOperation(
                PendingSyncEntity(
                    operationId = "sync_${UUID.randomUUID().toString().take(10)}",
                    operationType = "REGISTER_ACCOUNT",
                    entityId = userId,
                    actorUserId = userId,
                    payloadJson = payload,
                    status = if (connectivityObserver.isEffectivelyOnline()) "SYNCED" else "PENDING",
                    createdAtEpochMs = now,
                    syncedAtEpochMs = if (connectivityObserver.isEffectivelyOnline()) now else null
                )
            )
        }

        sessionTokenManager.issueNewSession(
            userId = userId,
            email = normalizedEmail,
            role = resolvedRole,
            remoteAccessToken = remoteAccessToken,
            remoteRefreshToken = remoteRefreshToken
        )

        val profile = newAccount.toActiveUserProfile(isLoggedIn = true)
        userProfileDao.upsertProfile(UserProfileEntity.fromDomain(profile))
        Result.success(profile)
    }

    /**
     * One-tap Guest Visitor session with dedicated ephemeral JWT token.
     */
    suspend fun loginAsGuestVisitor(preferredCommuteMode: CommuteMode): UserProfile =
        withContext(Dispatchers.IO) {
            val existing = userProfileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
            val guestId = "guest_visitor_session"
            val guestEmail = "guest@visitor.um.edu.my"
            sessionTokenManager.issueNewSession(
                userId = guestId,
                email = guestEmail,
                role = UserRole.GUEST
            )
            val guestProfile = existing.copy(
                userId = guestId,
                email = guestEmail,
                displayName = "UM Campus Visitor",
                matricOrStaffId = "VISITOR-PASS",
                facultyOrCollege = "Campus Guest Access",
                role = UserRole.GUEST,
                isLoggedIn = true,
                commuteMode = preferredCommuteMode
            )
            userProfileDao.upsertProfile(UserProfileEntity.fromDomain(guestProfile))
            guestProfile
        }

    /**
     * Rotates password hash + cryptographic salt for the currently logged-in UM Siswa/Staff account.
     */
    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val activeSession = sessionTokenManager.sessionFlow.value
            ?: return@withContext Result.failure(IllegalStateException("No active authenticated session."))

        if (activeSession.role == UserRole.GUEST) {
            return@withContext Result.failure(
                IllegalArgumentException("Guest Visitor mode does not use a password. Sign in with a UM account.")
            )
        }

        val account = userAccountDao.findById(activeSession.userId)
            ?: userAccountDao.findByEmail(activeSession.email)
            ?: return@withContext Result.failure(IllegalStateException("Registered UM account record not found."))

        if (!PasswordHasher.verifyPassword(currentPassword, account.passwordHashBase64, account.passwordSaltBase64)) {
            return@withContext Result.failure(
                IllegalArgumentException("Current password is incorrect.")
            )
        }

        PasswordHasher.validatePasswordStrength(newPassword)
            .getOrElse { return@withContext Result.failure(it) }

        if (newPassword != confirmNewPassword) {
            return@withContext Result.failure(
                IllegalArgumentException("New password and confirmation do not match.")
            )
        }

        if (currentPassword == newPassword) {
            return@withContext Result.failure(
                IllegalArgumentException("New password must differ from your current password.")
            )
        }

        if (remoteBackendApi != null && connectivityObserver.isEffectivelyOnline()) {
            runCatching {
                remoteBackendApi.changePassword(
                    BackendChangePasswordRequest(
                        currentPassword = currentPassword,
                        newPassword = newPassword
                    )
                )
            }
        }

        val newHashed = PasswordHasher.hashPassword(newPassword)
        userAccountDao.updatePasswordCredentials(
            userId = account.userId,
            newHashBase64 = newHashed.hashBase64,
            newSaltBase64 = newHashed.saltBase64
        )
        // Rotate Bearer session token after credential change
        sessionTokenManager.issueNewSession(
            userId = account.userId,
            email = account.email,
            role = activeSession.role
        )
        Result.success(Unit)
    }

    suspend fun syncPreferencesToAuthenticatedAccount(
        userId: String,
        role: UserRole,
        commuteMode: CommuteMode,
        subscribedZoneIds: Set<String>
    ) = withContext(Dispatchers.IO) {
        if (role == UserRole.GUEST) return@withContext
        userAccountDao.updateUserPreferences(
            userId = userId,
            commuteMode = commuteMode.name,
            subscribedCsv = subscribedZoneIds.joinToString(",")
        )
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        if (remoteBackendApi != null && connectivityObserver.isEffectivelyOnline()) {
            runCatching { remoteBackendApi.logoutAccount() }
        }
        sessionTokenManager.clearSession()
        val existing = userProfileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        userProfileDao.upsertProfile(
            UserProfileEntity.fromDomain(existing.copy(isLoggedIn = false))
        )
    }
}
