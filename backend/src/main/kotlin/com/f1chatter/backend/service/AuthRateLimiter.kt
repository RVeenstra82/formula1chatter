package com.f1chatter.backend.service

import com.f1chatter.backend.exception.TooManyAttemptsException
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.stereotype.Service
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Throttles the endpoints an attacker would hammer: password guessing and
 * mail-sending.
 *
 * Counters live in memory and are keyed on the lowercased email address rather
 * than the caller's IP. That is deliberate: it keeps a botnet from spreading a
 * guessing run for one account across many addresses, and it means no IP
 * addresses are collected for this at all (AVG art. 5(1)(c), data minimisation).
 * The trade-off is that someone who knows an address can keep its owner locked
 * out for the window — acceptable here, where the window is short and the
 * alternative stores more personal data than the feature is worth.
 *
 * The app runs as a single instance; on more than one, this would have to move
 * to shared storage to be worth anything.
 */
@Service
class AuthRateLimiter {

    private val loginFailures = Caffeine.newBuilder()
        .expireAfterWrite(LOGIN_WINDOW_MINUTES, TimeUnit.MINUTES)
        .maximumSize(MAX_TRACKED_KEYS)
        .build<String, AtomicInteger>()

    private val mailRequests = Caffeine.newBuilder()
        .expireAfterWrite(MAIL_WINDOW_MINUTES, TimeUnit.MINUTES)
        .maximumSize(MAX_TRACKED_KEYS)
        .build<String, AtomicInteger>()

    /** Throws when this address has used up its sign-in attempts. */
    fun checkLoginAllowed(email: String) {
        val attempts = loginFailures.getIfPresent(key(email))?.get() ?: 0
        if (attempts >= MAX_LOGIN_FAILURES) {
            throw TooManyAttemptsException(TimeUnit.MINUTES.toSeconds(LOGIN_WINDOW_MINUTES))
        }
    }

    fun recordLoginFailure(email: String) {
        loginFailures.get(key(email)) { AtomicInteger(0) }?.incrementAndGet()
    }

    /** A sign-in that worked clears the account's strike count. */
    fun clearLoginFailures(email: String) {
        loginFailures.invalidate(key(email))
    }

    /**
     * Throws when this address has already been mailed too often. Stops the
     * sign-up and reset endpoints from being used to flood somebody's inbox.
     */
    fun checkMailAllowed(email: String) {
        val sent = mailRequests.get(key(email)) { AtomicInteger(0) }?.incrementAndGet() ?: 1
        if (sent > MAX_MAILS_PER_WINDOW) {
            throw TooManyAttemptsException(TimeUnit.MINUTES.toSeconds(MAIL_WINDOW_MINUTES))
        }
    }

    private fun key(email: String) = email.trim().lowercase()

    private companion object {
        const val MAX_LOGIN_FAILURES = 10
        const val LOGIN_WINDOW_MINUTES = 15L

        const val MAX_MAILS_PER_WINDOW = 5
        const val MAIL_WINDOW_MINUTES = 60L

        const val MAX_TRACKED_KEYS = 10_000L
    }
}
