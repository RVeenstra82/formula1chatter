package com.f1chatter.backend.service

import com.f1chatter.backend.exception.InvalidAuthTokenException
import com.f1chatter.backend.model.AuthToken
import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.AuthTokenRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Issues and redeems the one-time links mailed to users.
 *
 * The raw token exists only in the mail; the database holds its SHA-256 hash,
 * so a copy of the table cannot be replayed against the API.
 */
@Service
class AuthTokenService(
    private val authTokenRepository: AuthTokenRepository
) {
    private val logger = KotlinLogging.logger {}
    private val random = SecureRandom()

    /**
     * Creates a token for [user] and returns the raw value to put in a mail.
     *
     * For sign-in links any earlier token of the same kind is dropped first: a
     * user should have at most one live link, so sending a new one invalidates
     * the old. See [replacesPrevious] for the exception.
     */
    @Transactional
    fun issue(user: User, type: AuthTokenType): String {
        val userId = checkNotNull(user.id) { "Cannot issue a token for an unsaved user" }
        if (replacesPrevious(type)) {
            authTokenRepository.deleteByUserIdAndType(userId, type)
        }

        val rawToken = generateRawToken()
        authTokenRepository.save(
            AuthToken(
                user = user,
                type = type,
                tokenHash = hash(rawToken),
                expiresAt = Instant.now().plus(lifetimeOf(type))
            )
        )

        logger.info { "Issued $type token for user $userId" }
        return rawToken
    }

    /**
     * Redeems [rawToken] and returns the row it belonged to.
     *
     * Marks the token used in the same transaction, so a link that is clicked
     * twice — by the user, or by a mail scanner that follows links — only
     * takes effect once.
     */
    @Transactional
    fun consume(rawToken: String, type: AuthTokenType): AuthToken {
        val token = authTokenRepository.findByTokenHash(hash(rawToken))
            ?: throw InvalidAuthTokenException()

        if (token.type != type || !token.isUsable(Instant.now())) {
            throw InvalidAuthTokenException()
        }

        authTokenRepository.save(token.copy(usedAt = Instant.now()))
        return token
    }

    /** Drops every token a user owns, e.g. when the account is deleted. */
    @Transactional
    fun deleteAllForUser(userId: Long) {
        authTokenRepository.deleteByUserId(userId)
    }

    /**
     * Tokens are useless once expired, and they tie an address to a moment in
     * time, so they are not kept: AVG art. 5(1)(e) asks for personal data to be
     * stored no longer than it is needed for. A day's grace leaves room for
     * clock skew and for a support question about a link that just expired.
     */
    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    fun purgeExpiredTokens() {
        val removed = authTokenRepository.deleteExpiredBefore(Instant.now().minus(RETENTION_GRACE))
        if (removed > 0) {
            logger.info { "Purged $removed expired auth tokens" }
        }
    }

    private fun generateRawToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun hash(rawToken: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(rawToken.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun lifetimeOf(type: AuthTokenType): Duration = when (type) {
        AuthTokenType.EMAIL_VERIFICATION -> VERIFICATION_LIFETIME
        AuthTokenType.PASSWORD_RESET -> RESET_LIFETIME
        AuthTokenType.REMINDER_UNSUBSCRIBE -> UNSUBSCRIBE_LIFETIME
    }

    /**
     * Whether issuing a token of this kind invalidates the previous one.
     *
     * A reminder goes out before every race, and the unsubscribe link in each
     * one has to keep working: people act on the mail still sitting in their
     * inbox, which is rarely the newest one. Sign-in links are the opposite —
     * there should only ever be one live at a time.
     */
    private fun replacesPrevious(type: AuthTokenType): Boolean = when (type) {
        AuthTokenType.EMAIL_VERIFICATION, AuthTokenType.PASSWORD_RESET -> true
        AuthTokenType.REMINDER_UNSUBSCRIBE -> false
    }

    private companion object {
        /** 256 bits of entropy — not guessable, and short enough for one mail line. */
        const val TOKEN_BYTES = 32

        val VERIFICATION_LIFETIME: Duration = Duration.ofHours(24)

        /**
         * Short on purpose: a reset link is a password in an inbox, and the
         * user is expected to click it straight away.
         */
        val RESET_LIFETIME: Duration = Duration.ofHours(1)

        /**
         * An unsubscribe link should still work when somebody digs up a mail
         * from earlier in the season, so it outlives one. It is not a way into
         * the account, which is why a long life is acceptable here.
         */
        val UNSUBSCRIBE_LIFETIME: Duration = Duration.ofDays(400)

        val RETENTION_GRACE: Duration = Duration.ofDays(1)
    }
}
