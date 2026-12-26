package my.edu.um.floodwatch.data.repository

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import my.edu.um.floodwatch.data.auth.PasswordHasher
import my.edu.um.floodwatch.data.auth.SessionTokenManager
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.data.local.UserAccountDao
import my.edu.um.floodwatch.data.local.UserProfileDao
import my.edu.um.floodwatch.data.local.UserProfileEntity
import my.edu.um.floodwatch.data.remote.ConnectivityObserver
import my.edu.um.floodwatch.data.remote.FirebaseDataSource
import my.edu.um.floodwatch.domain.model.AuthSession
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.domain.model.UserProfile
import my.edu.um.floodwatch.domain.model.UserRole

class AuthRepository(
    private val userAccountDao: UserAccountDao,
    private val userProfileDao: UserProfileDao,
    private val sessionTokenManager: SessionTokenManager,
    private val connectivityObserver: ConnectivityObserver,
    private val firebase: FirebaseDataSource?
) {
    private var lastVerificationEmailAtMs = 0L

    val activeSessionFlow: StateFlow<AuthSession?> = sessionTokenManager.sessionFlow
    val registeredAccountCountFlow: Flow<Int> = userAccountDao.observeAccountCount()

    val isFirebaseConfigured: Boolean
        get() = firebase != null

    suspend fun bootstrapAuthStore() = withContext(Dispatchers.IO) {
        if (userAccountDao.countAccounts() == 0) {
            userAccountDao.upsertAccounts(UmSeedData.defaultUserAccounts())
        }
        val localProfile = userProfileDao.getProfileOnce()
        val firebaseUser = firebase?.currentUser
        if (firebaseUser != null) {
            runCatching { firebaseUser.reload().await() }
            if (firebaseUser.isEmailVerified) {
                val profile = runCatching {
                    firebase.loadOrCreateProfile(
                        user = firebaseUser,
                        fallbackCommute = localProfile?.toDomain()?.commuteMode ?: CommuteMode.CAR_SEDAN
                    )
                }.getOrElse {
                    ensureLoggedOutProfile(localProfile)
                    return@withContext
                }
                sessionTokenManager.issueNewSession(
                    userId = profile.userId,
                    email = profile.email,
                    role = profile.role,
                    isEmailVerified = true,
                    isFirebaseUser = true
                )
                userProfileDao.upsertProfile(UserProfileEntity.fromDomain(profile))
                return@withContext
            }
            firebase.auth.signOut()
        }

        val session = sessionTokenManager.sessionFlow.value
        if (session?.role == UserRole.GUEST && sessionTokenManager.currentValidBearerToken() != null) {
            val base = localProfile?.toDomain() ?: UmSeedData.defaultUserProfile()
            userProfileDao.upsertProfile(
                UserProfileEntity.fromDomain(
                    base.copy(
                        userId = session.userId,
                        email = session.email,
                        role = UserRole.GUEST,
                        isLoggedIn = true,
                        isEmailVerified = false,
                        isDemoAccount = false
                    )
                )
            )
            return@withContext
        }
        if (session?.isDemoAccount == true) {
            val account = userAccountDao.findById(session.userId)
            if (account != null) {
                val profile = account.toActiveUserProfile(isLoggedIn = true).copy(isDemoAccount = true)
                userProfileDao.upsertProfile(UserProfileEntity.fromDomain(profile))
                return@withContext
            }
        }
        sessionTokenManager.clearSession()
        ensureLoggedOutProfile(localProfile)
    }

    private suspend fun ensureLoggedOutProfile(existing: UserProfileEntity?) {
        val base = existing?.toDomain() ?: UmSeedData.defaultUserProfile()
        userProfileDao.upsertProfile(
            UserProfileEntity.fromDomain(
                base.copy(isLoggedIn = false, isEmailVerified = false, isDemoAccount = false)
            )
        )
    }

    suspend fun loginWithUmCredentials(rawEmail: String, password: String): Result<UserProfile> =
        withContext(Dispatchers.IO) {
            val (email, expectedRole) = PasswordHasher.validateUmEmailAndResolveRole(rawEmail)
                .getOrElse { return@withContext Result.failure(it) }
            if (password.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter your password."))
            }

            if (isDemoEmail(email)) {
                val demoAccount = userAccountDao.findByEmail(email)
                    ?: return@withContext Result.failure(IllegalArgumentException("This demo account is not available."))
                if (!PasswordHasher.verifyPassword(password, demoAccount.passwordHashBase64, demoAccount.passwordSaltBase64)) {
                    return@withContext Result.failure(IllegalArgumentException("Incorrect demo password."))
                }
                val profile = demoAccount.toActiveUserProfile(isLoggedIn = true).copy(
                    role = expectedRole,
                    isEmailVerified = false,
                    isDemoAccount = true
                )
                sessionTokenManager.issueNewSession(
                    userId = profile.userId,
                    email = profile.email,
                    role = profile.role,
                    isDemoAccount = true
                )
                userProfileDao.upsertProfile(UserProfileEntity.fromDomain(profile))
                return@withContext Result.success(profile)
            }

            val source = firebase
                ?: return@withContext Result.failure(
                    IllegalStateException("Firebase is not configured on this build. Add the teammate-provided google-services.json file and rebuild.")
                )
            if (!connectivityObserver.isEffectivelyOnline()) {
                return@withContext Result.failure(IllegalStateException("Internet is required to sign in to a UM account."))
            }
            try {
                val user = source.auth.signInWithEmailAndPassword(email, password).await().user
                    ?: return@withContext Result.failure(IllegalStateException("Firebase did not return a user account."))
                user.reload().await()
                if (!user.isEmailVerified) {
                    val sent = sendVerificationIfAllowed(user)
                    source.auth.signOut()
                    return@withContext Result.failure(
                        IllegalStateException(
                            if (sent) "Please verify your UM email. A verification link has been sent."
                            else "Please verify your UM email. Use Resend verification if you need another link."
                        )
                    )
                }
                val profile = source.loadOrCreateProfile(user, CommuteMode.CAR_SEDAN)
                sessionTokenManager.issueNewSession(
                    userId = profile.userId,
                    email = profile.email,
                    role = profile.role,
                    isEmailVerified = true,
                    isFirebaseUser = true
                )
                userProfileDao.upsertProfile(UserProfileEntity.fromDomain(profile))
                Result.success(profile)
            } catch (error: Throwable) {
                Result.failure(IllegalArgumentException(friendlyAuthError(error), error))
            }
        }

    suspend fun registerUmAccount(
        rawEmail: String,
        password: String,
        confirmPassword: String,
        displayNameInput: String,
        matricOrStaffIdInput: String,
        facultyOrCollegeInput: String,
        initialCommuteMode: CommuteMode
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        val (email, role) = PasswordHasher.validateUmEmailAndResolveRole(rawEmail)
            .getOrElse { return@withContext Result.failure(it) }
        val source = firebase
            ?: return@withContext Result.failure(
                IllegalStateException("Firebase is not configured on this build. Add google-services.json and rebuild.")
            )
        val name = displayNameInput.trim()
        val id = matricOrStaffIdInput.trim().uppercase()
        if (name.length < 2) return@withContext Result.failure(IllegalArgumentException("Please enter your full name."))
        if (id.isBlank()) {
            val requiredId = if (role == UserRole.SISWA) "matric number" else "staff ID"
            return@withContext Result.failure(IllegalArgumentException("Please enter your $requiredId."))
        }
        PasswordHasher.validatePasswordStrength(password).getOrElse { return@withContext Result.failure(it) }
        if (password != confirmPassword) {
            return@withContext Result.failure(IllegalArgumentException("Password and confirmation do not match."))
        }
        if (!connectivityObserver.isEffectivelyOnline()) {
            return@withContext Result.failure(IllegalStateException("Internet is required to create a Firebase account."))
        }
        try {
            val user = source.auth.createUserWithEmailAndPassword(email, password).await().user
                ?: return@withContext Result.failure(IllegalStateException("Firebase did not return a user account."))
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
            val profile = source.createProfile(
                user = user,
                displayName = name,
                matricOrStaffId = id,
                facultyOrCollege = facultyOrCollegeInput.trim().ifBlank { "Universiti Malaya" },
                commuteMode = initialCommuteMode
            )
            val emailSent = runCatching { sendVerificationIfAllowed(user) }.getOrDefault(false)
            source.auth.signOut()
            sessionTokenManager.clearSession()
            userProfileDao.upsertProfile(
                UserProfileEntity.fromDomain(profile.copy(isLoggedIn = false, isEmailVerified = false))
            )
            if (!emailSent) {
                return@withContext Result.failure(
                    IllegalStateException("Account created, but Firebase could not send the verification email. Sign in and choose Resend verification.")
                )
            }
            Result.success(profile.copy(isLoggedIn = false, isEmailVerified = false))
        } catch (error: Throwable) {
            Result.failure(IllegalArgumentException(friendlyAuthError(error), error))
        }
    }

    suspend fun resendVerificationEmail(rawEmail: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        val (email) = PasswordHasher.validateUmEmailAndResolveRole(rawEmail)
            .getOrElse { return@withContext Result.failure(it) }
        val source = firebase ?: return@withContext Result.failure(IllegalStateException("Firebase is not configured."))
        if (!connectivityObserver.isEffectivelyOnline()) {
            return@withContext Result.failure(IllegalStateException("Connect to the internet to resend verification."))
        }
        try {
            val user = source.auth.signInWithEmailAndPassword(email, password).await().user
                ?: return@withContext Result.failure(IllegalStateException("Could not find the UM account."))
            user.reload().await()
            if (user.isEmailVerified) {
                source.auth.signOut()
                return@withContext Result.success(Unit)
            }
            val sent = sendVerificationIfAllowed(user)
            source.auth.signOut()
            if (sent) Result.success(Unit)
            else Result.failure(IllegalStateException("Please wait a minute before requesting another verification email."))
        } catch (error: Throwable) {
            Result.failure(IllegalArgumentException(friendlyAuthError(error), error))
        }
    }

    suspend fun sendPasswordResetEmail(rawEmail: String): Result<Unit> = withContext(Dispatchers.IO) {
        val (email) = PasswordHasher.validateUmEmailAndResolveRole(rawEmail)
            .getOrElse { return@withContext Result.failure(it) }
        val source = firebase ?: return@withContext Result.failure(IllegalStateException("Firebase is not configured."))
        if (!connectivityObserver.isEffectivelyOnline()) {
            return@withContext Result.failure(IllegalStateException("Connect to the internet to reset your password."))
        }
        runCatching { source.auth.sendPasswordResetEmail(email).await() }
            .fold({ Result.success(Unit) }, { Result.failure(IllegalArgumentException(friendlyAuthError(it), it)) })
    }

    private suspend fun sendVerificationIfAllowed(user: com.google.firebase.auth.FirebaseUser): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastVerificationEmailAtMs < VERIFICATION_COOLDOWN_MS) return false
        user.sendEmailVerification().await()
        lastVerificationEmailAtMs = now
        return true
    }

    suspend fun loginAsGuestVisitor(preferredCommuteMode: CommuteMode): UserProfile = withContext(Dispatchers.IO) {
        firebase?.auth?.signOut()
        val existing = userProfileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        val guestId = "guest_visitor_session"
        val guestEmail = "guest@visitor.um.edu.my"
        sessionTokenManager.issueNewSession(userId = guestId, email = guestEmail, role = UserRole.GUEST)
        val guestProfile = existing.copy(
            userId = guestId,
            email = guestEmail,
            displayName = "UM Campus Visitor",
            matricOrStaffId = "VISITOR-PASS",
            facultyOrCollege = "Campus Guest Access",
            role = UserRole.GUEST,
            isLoggedIn = true,
            commuteMode = preferredCommuteMode,
            isEmailVerified = false,
            isDemoAccount = false
        )
        userProfileDao.upsertProfile(UserProfileEntity.fromDomain(guestProfile))
        guestProfile
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val session = sessionTokenManager.sessionFlow.value
            ?: return@withContext Result.failure(IllegalStateException("No active account session."))
        if (session.role == UserRole.GUEST || session.isDemoAccount) {
            return@withContext Result.failure(IllegalArgumentException("Password changes are unavailable in Guest or demo mode."))
        }
        val source = firebase
            ?: return@withContext Result.failure(IllegalStateException("Firebase is not configured."))
        val user = source.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Please sign in again before changing your password."))
        PasswordHasher.validatePasswordStrength(newPassword).getOrElse { return@withContext Result.failure(it) }
        if (newPassword != confirmNewPassword) {
            return@withContext Result.failure(IllegalArgumentException("New password and confirmation do not match."))
        }
        if (currentPassword == newPassword) {
            return@withContext Result.failure(IllegalArgumentException("New password must differ from your current password."))
        }
        try {
            val credential = EmailAuthProvider.getCredential(session.email, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            Result.success(Unit)
        } catch (error: Throwable) {
            Result.failure(IllegalArgumentException(friendlyAuthError(error), error))
        }
    }

    suspend fun syncPreferencesToAuthenticatedAccount(
        userId: String,
        role: UserRole,
        commuteMode: CommuteMode,
        subscribedZoneIds: Set<String>
    ) = withContext(Dispatchers.IO) {
        if (role == UserRole.GUEST) return@withContext
        val session = sessionTokenManager.sessionFlow.value
        if (session?.isDemoAccount == true) return@withContext
        val localAccount = userAccountDao.findById(userId)
        if (localAccount != null) {
            userAccountDao.updateUserPreferences(userId, commuteMode.name, subscribedZoneIds.joinToString(","))
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        firebase?.auth?.signOut()
        sessionTokenManager.clearSession()
        val existing = userProfileDao.getProfileOnce()?.toDomain() ?: UmSeedData.defaultUserProfile()
        userProfileDao.upsertProfile(
            UserProfileEntity.fromDomain(
                existing.copy(isLoggedIn = false, isEmailVerified = false, isDemoAccount = false)
            )
        )
    }

    private fun isDemoEmail(email: String): Boolean =
        email.equals(UmSeedData.DEMO_SISWA_EMAIL, true) || email.equals(UmSeedData.DEMO_STAFF_EMAIL, true)

    private fun friendlyAuthError(error: Throwable): String = when (error) {
        is FirebaseAuthUserCollisionException -> "An account for this email already exists. Please sign in."
        is FirebaseAuthWeakPasswordException -> "Password is too weak. Use at least 8 characters with letters and numbers."
        is FirebaseAuthInvalidCredentialsException -> "Email or password is invalid. Check your UM email and try again."
        is FirebaseAuthInvalidUserException -> "No Firebase account was found for this email. Please register first."
        is FirebaseAuthException -> when (error.errorCode) {
            "ERROR_USER_NOT_FOUND" -> "No Firebase account was found for this email. Please register first."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account for this email already exists. Please sign in."
            "ERROR_NETWORK_REQUEST_FAILED" -> "Network connection failed. Check your internet and try again."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a little and try again."
            else -> "Firebase Authentication could not complete this request. Please try again."
        }
        else -> error.message?.takeIf(String::isNotBlank) ?: "The request could not be completed. Please try again."
    }

    companion object {
        private const val VERIFICATION_COOLDOWN_MS = 60_000L
    }
}
