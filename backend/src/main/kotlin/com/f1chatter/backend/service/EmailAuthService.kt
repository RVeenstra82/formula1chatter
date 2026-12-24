package com.f1chatter.backend.service

import com.f1chatter.backend.dto.AuthResponse
import com.f1chatter.backend.dto.LoginRequest
import com.f1chatter.backend.dto.RegisterRequest
import com.f1chatter.backend.dto.UserDto
import com.f1chatter.backend.exception.EmailNotVerifiedException
import com.f1chatter.backend.exception.InvalidCredentialsException
import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.UserRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * Registration, sign-in and password recovery with an email address, next to
 * the existing Facebook sign-in.
 *
 * Two rules shape everything here:
 *
 * 1. **A password only becomes usable once the mailbox is proven.** A chosen
 *    password is parked in [User.pendingPasswordHash] and promoted to
 *    [User.passwordHash] when the verification link is followed. Without that,
 *    registering with someone else's address would hand you their account —
 *    this app already has accounts whose address came from Facebook.
 * 2. **No endpoint reveals whether an address is registered.** Registration,
 *    password reset and resend all answer the same way for a known and an
 *    unknown address; the difference is only ever visible inside the mailbox.
 *    A public leaderboard plus an address oracle is more than this app needs
 *    to give away.
 */
@Service
class EmailAuthService(
    private val userRepository: UserRepository,
    private val authTokenService: AuthTokenService,
    private val mailService: MailService,
    private val passwordEncoder: PasswordEncoder,
    private val jwtService: JwtService,
    private val rateLimiter: AuthRateLimiter
) {
    private val logger = KotlinLogging.logger {}

    @Transactional
    fun register(request: RegisterRequest) {
        val email = normalize(request.email)
        rateLimiter.checkMailAllowed(email)

        when (val existing = userRepository.findByEmail(email)) {
            null -> createUnverifiedAccount(request.name.trim(), email, request.password)
            else -> handleExistingAccountRegistration(existing, email, request.password)
        }
    }

    /**
     * Completes a registration, or links a password to an existing Facebook
     * account, and signs the user in — following the link is proof enough that
     * the mailbox is theirs.
     */
    @Transactional
    fun verifyEmail(rawToken: String): AuthResponse {
        val token = authTokenService.consume(rawToken, AuthTokenType.EMAIL_VERIFICATION)
        val user = token.user

        val verified = userRepository.save(
            user.copy(
                emailVerified = true,
                passwordHash = user.pendingPasswordHash ?: user.passwordHash,
                pendingPasswordHash = null
            )
        )

        logger.info { "Email verified for user ${verified.id}" }
        return authResponseFor(verified)
    }

    fun login(request: LoginRequest): AuthResponse {
        val email = normalize(request.email)
        rateLimiter.checkLoginAllowed(email)

        val user = userRepository.findByEmail(email)
        if (!passwordMatches(user, request.password)) {
            rateLimiter.recordLoginFailure(email)
            logger.info { "Failed sign-in attempt" }
            throw InvalidCredentialsException()
        }
        checkNotNull(user)

        // Checked after the password, so the answer only reaches someone who
        // already holds the credentials for the account.
        if (!user.emailVerified) throw EmailNotVerifiedException()

        rateLimiter.clearLoginFailures(email)
        logger.info { "Password sign-in for user ${user.id}" }
        return authResponseFor(user)
    }

    @Transactional
    fun requestPasswordReset(rawEmail: String) {
        val email = normalize(rawEmail)
        rateLimiter.checkMailAllowed(email)

        val user = userRepository.findByEmail(email) ?: return
        if (user.passwordHash == null && user.pendingPasswordHash == null) {
            // Facebook-only account: there is nothing to reset, and the page
            // must not say so, so the explanation goes to the mailbox.
            mailService.sendFacebookOnlyAccountEmail(email, user.name)
            return
        }

        val token = authTokenService.issue(user, AuthTokenType.PASSWORD_RESET)
        mailService.sendPasswordResetEmail(email, user.name, token)
    }

    @Transactional
    fun resetPassword(rawToken: String, newPassword: String) {
        val token = authTokenService.consume(rawToken, AuthTokenType.PASSWORD_RESET)

        userRepository.save(
            token.user.copy(
                passwordHash = passwordEncoder.encode(newPassword),
                pendingPasswordHash = null,
                // Only someone who read the mailbox can get here, so the
                // address is proven even if it never was before.
                emailVerified = true
            )
        )

        rateLimiter.clearLoginFailures(token.user.email)
        logger.info { "Password reset completed for user ${token.user.id}" }
    }

    @Transactional
    fun resendVerification(rawEmail: String) {
        val email = normalize(rawEmail)
        rateLimiter.checkMailAllowed(email)

        val user = userRepository.findByEmail(email) ?: return
        if (user.emailVerified && user.pendingPasswordHash == null) return

        val token = authTokenService.issue(user, AuthTokenType.EMAIL_VERIFICATION)
        mailService.sendVerificationEmail(email, user.name, token)
    }

    private fun createUnverifiedAccount(name: String, email: String, password: String) {
        val user = userRepository.save(
            User(
                facebookId = null,
                name = name,
                email = email,
                profilePictureUrl = null,
                pendingPasswordHash = passwordEncoder.encode(password),
                emailVerified = false,
                consentGivenAt = Instant.now(),
                createdAt = Instant.now()
            )
        )

        val token = authTokenService.issue(user, AuthTokenType.EMAIL_VERIFICATION)
        mailService.sendVerificationEmail(email, name, token)
        logger.info { "Registered unverified account ${user.id}" }
    }

    private fun handleExistingAccountRegistration(existing: User, email: String, password: String) {
        if (existing.passwordHash != null) {
            // Already has a password. Say nothing here; tell the mailbox owner.
            mailService.sendAccountAlreadyExistsEmail(email, existing.name)
            return
        }

        // A Facebook account with this address. Park the password and only
        // attach it once the link is followed, so this cannot be used to bolt
        // a password onto somebody else's account.
        val updated = userRepository.save(
            existing.copy(
                pendingPasswordHash = passwordEncoder.encode(password),
                consentGivenAt = existing.consentGivenAt ?: Instant.now()
            )
        )

        val token = authTokenService.issue(updated, AuthTokenType.EMAIL_VERIFICATION)
        mailService.sendVerificationEmail(email, updated.name, token)
        logger.info { "Password registration pending for existing account ${updated.id}" }
    }

    /**
     * Verifies the password, and burns the same amount of time when the
     * address is unknown or has no password. Skipping the BCrypt round in
     * those cases would make the endpoint answer measurably faster for
     * addresses that do not exist, which is the oracle the generic error
     * message is there to prevent.
     */
    private fun passwordMatches(user: User?, password: String): Boolean {
        val hash = user?.passwordHash
        if (hash == null) {
            passwordEncoder.matches(password, DUMMY_HASH)
            return false
        }
        return passwordEncoder.matches(password, hash)
    }

    private fun authResponseFor(user: User): AuthResponse {
        val id = checkNotNull(user.id)
        return AuthResponse(
            token = jwtService.generateToken(id, user.name, user.email),
            user = UserDto(
                id = id,
                name = user.name,
                email = user.email,
                profilePictureUrl = user.profilePictureUrl
            )
        )
    }

    private fun normalize(email: String) = email.trim().lowercase()

    private companion object {
        /** A real BCrypt hash of a value nobody knows, used only for timing parity. */
        const val DUMMY_HASH = "\$2a\$10\$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"
    }
}
