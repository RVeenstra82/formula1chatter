package com.f1chatter.backend.service

import com.f1chatter.backend.dto.EmailPreferencesDto
import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.repository.UserRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.NoSuchElementException

/**
 * Reads and writes the mail switches on an account.
 *
 * Two ways in, because a reminder has to be stoppable by someone who is not
 * signed in: the profile page, and the one-time link at the bottom of every
 * reminder.
 */
@Service
class EmailPreferenceService(
    private val userRepository: UserRepository,
    private val authTokenService: AuthTokenService
) {
    private val logger = KotlinLogging.logger {}

    fun getPreferences(userId: Long): EmailPreferencesDto {
        val user = userRepository.findByIdOrNull(userId)
            ?: throw NoSuchElementException("User not found")
        return EmailPreferencesDto(raceReminderEmails = user.raceReminderEmails)
    }

    @Transactional
    fun updatePreferences(userId: Long, raceReminderEmails: Boolean): EmailPreferencesDto {
        val user = userRepository.findByIdOrNull(userId)
            ?: throw NoSuchElementException("User not found")

        val saved = userRepository.save(user.copy(raceReminderEmails = raceReminderEmails))
        logger.info { "User $userId set race reminder mail to $raceReminderEmails" }
        return EmailPreferencesDto(raceReminderEmails = saved.raceReminderEmails)
    }

    /**
     * Turns reminders off for whoever the link belongs to.
     *
     * Only ever switches off, never on: that is the whole power of the token,
     * so a leaked or forwarded link cannot be used to sign somebody up.
     * Throws [com.f1chatter.backend.exception.InvalidAuthTokenException] on an
     * unknown, spent or expired link.
     */
    @Transactional
    fun unsubscribeWithToken(rawToken: String) {
        val token = authTokenService.consume(rawToken, AuthTokenType.REMINDER_UNSUBSCRIBE)
        val user = token.user

        userRepository.save(user.copy(raceReminderEmails = false))
        logger.info { "User ${user.id} unsubscribed from race reminders by mail link" }
    }
}
