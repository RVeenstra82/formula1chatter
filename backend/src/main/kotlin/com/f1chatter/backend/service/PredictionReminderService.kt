package com.f1chatter.backend.service

import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.SentReminder
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.PredictionRepository
import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.repository.SentReminderRepository
import com.f1chatter.backend.repository.SprintPredictionRepository
import com.f1chatter.backend.repository.SprintRaceRepository
import com.f1chatter.backend.repository.UserRepository
import com.f1chatter.backend.util.PredictionWindow
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Mails a nudge to everyone who has not predicted yet, shortly before the
 * window shuts.
 *
 * The job wakes up every quarter of an hour and sends for any deadline now
 * inside the lead-time window. It deliberately asks "is the deadline close?"
 * rather than "is it exactly three hours away": the backend sleeps on Render's
 * free tier, so a run can be missed entirely, and a reminder that arrives
 * ninety minutes late is still worth having. [SentReminder] is what keeps that
 * from turning into a second mail.
 */
@Service
class PredictionReminderService(
    private val raceRepository: RaceRepository,
    private val sprintRaceRepository: SprintRaceRepository,
    private val predictionRepository: PredictionRepository,
    private val sprintPredictionRepository: SprintPredictionRepository,
    private val userRepository: UserRepository,
    private val sentReminderRepository: SentReminderRepository,
    private val authTokenService: AuthTokenService,
    private val mailService: MailService,
    @param:Value("\${app.reminder.lead-time-hours:3}")
    private val leadTimeHours: Long,
    /**
     * Off until the sprint form on the prediction page actually submits — it
     * is still a stub, so a reminder would send people to a form that cannot
     * save. The backend side is complete; flip this once the UI is.
     */
    @param:Value("\${app.reminder.sprint-enabled:false}")
    private val sprintRemindersEnabled: Boolean
) {
    private val logger = KotlinLogging.logger {}

    /**
     * Not `@Transactional`: each marker has to be committed on its own. One
     * transaction around the whole sweep would roll every marker back if a
     * later recipient failed, while the mails already sent cannot be taken
     * back — and the next run would send them all again.
     */
    @Scheduled(cron = "0 */15 * * * *")
    fun sendDueReminders() {
        val now = LocalDateTime.now(ZoneOffset.UTC)
        val windowEnd = now.plusHours(leadTimeHours)

        val targets = dueRaceTargets(now, windowEnd) +
            if (sprintRemindersEnabled) dueSprintTargets(now, windowEnd) else emptyList()

        targets.forEach { target ->
            val recipients = recipientsFor(target)
            if (recipients.isNotEmpty()) {
                logger.info { "Sending ${recipients.size} reminder(s) for ${target.id}" }
            }
            recipients.forEach { remind(it, target) }
        }
    }

    /**
     * The markers are only useful until the deadline they guard has passed, and
     * each one ties an account to a moment in time. AVG art. 5(1)(e): keep them
     * no longer than they are needed for.
     */
    @Scheduled(cron = "0 45 3 * * *")
    @Transactional
    fun purgeOldReminderLog() {
        val removed = sentReminderRepository.deleteSentBefore(Instant.now().minus(LOG_RETENTION))
        if (removed > 0) {
            logger.info { "Purged $removed sent-reminder markers" }
        }
    }

    private fun dueRaceTargets(now: LocalDateTime, windowEnd: LocalDateTime): List<ReminderTarget> =
        raceRepository.findUpcomingRaces(now.toLocalDate())
            .filter { !it.raceCompleted }
            .map {
                ReminderTarget(
                    id = it.id,
                    raceName = it.raceName,
                    isSprint = false,
                    deadline = PredictionWindow.deadlineOf(it.date, it.time),
                    predictionPath = "/races/${it.id}/predict"
                )
            }
            .filter { it.isDue(now, windowEnd) }

    private fun dueSprintTargets(now: LocalDateTime, windowEnd: LocalDateTime): List<ReminderTarget> =
        sprintRaceRepository.findUpcomingSprintRaces(now.toLocalDate())
            .filter { !it.sprintCompleted }
            .map {
                ReminderTarget(
                    id = it.id,
                    raceName = it.raceName,
                    isSprint = true,
                    deadline = PredictionWindow.deadlineOf(it.date, it.time),
                    // The sprint form lives on the race's own prediction page.
                    predictionPath = "/races/${it.season}-${it.round}/predict"
                )
            }
            .filter { it.isDue(now, windowEnd) }

    private fun recipientsFor(target: ReminderTarget): List<User> {
        val alreadyPredicted = if (target.isSprint) {
            sprintPredictionRepository.findUserIdsBySprintRaceId(target.id)
        } else {
            predictionRepository.findUserIdsByRaceId(target.id)
        }.toSet()
        val alreadyMailed = sentReminderRepository.findUserIdsByTargetId(target.id).toSet()

        return userRepository.findReminderRecipients().filter { user ->
            val id = user.id
            id != null && id !in alreadyPredicted && id !in alreadyMailed && isDeliverable(user.email)
        }
    }

    private fun remind(user: User, target: ReminderTarget) {
        // Recorded before the mail goes out, not after: if this process dies
        // mid-send, a missing reminder is a smaller problem than a duplicate,
        // and MailService never throws on a delivery failure anyway.
        sentReminderRepository.save(SentReminder(user = user, targetId = target.id))

        mailService.sendPredictionReminderEmail(
            to = user.email,
            name = user.name,
            raceName = target.raceName,
            isSprint = target.isSprint,
            deadlineUtc = target.deadline,
            predictionPath = target.predictionPath,
            unsubscribeToken = authTokenService.issue(user, AuthTokenType.REMINDER_UNSUBSCRIBE)
        )
    }

    /**
     * A Facebook account that never released an address gets a placeholder on
     * a domain that does not exist. Mailing it only earns bounces, which is
     * how a sending domain loses its reputation.
     */
    private fun isDeliverable(email: String): Boolean =
        email.isNotBlank() && !email.endsWith(PLACEHOLDER_EMAIL_DOMAIN)

    private data class ReminderTarget(
        val id: String,
        val raceName: String,
        val isSprint: Boolean,
        val deadline: LocalDateTime,
        val predictionPath: String
    ) {
        /** Inside the window and not yet past: a closed window needs no nudge. */
        fun isDue(now: LocalDateTime, windowEnd: LocalDateTime): Boolean =
            deadline.isAfter(now) && !deadline.isAfter(windowEnd)
    }

    private companion object {
        const val PLACEHOLDER_EMAIL_DOMAIN = "@f1chatter.local"

        /** A marker outlives its deadline by a month, then has no purpose left. */
        val LOG_RETENTION: Duration = Duration.ofDays(30)
    }
}
