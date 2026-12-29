package com.f1chatter.backend.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.stereotype.Service
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Sends the transactional mail this app needs.
 *
 * Spring Boot only creates a [JavaMailSender] when `spring.mail.host` is set,
 * so an environment without SMTP configured (local development, the test
 * profile, CI) falls back to writing the link to the log. That keeps the whole
 * sign-up flow runnable without an SMTP server, and makes a misconfigured
 * production environment loud rather than silent.
 *
 * Messages are bilingual: the app itself is Dutch-first with an English
 * toggle, and a registration request carries no locale.
 */
@Service
class MailService(
    private val mailSenderProvider: ObjectProvider<JavaMailSender>,
    private val environment: Environment,
    @param:Value("\${app.mail.from:F1 Chatter <no-reply@f1chatter.local>}")
    private val fromAddress: String,
    @param:Value("\${app.frontend-url}")
    private val frontendUrl: String,
    /**
     * Deadlines are stored as UTC but read by people in one place, so the
     * reminder prints a wall-clock time they recognise. Overridable for a
     * group that sits elsewhere.
     */
    @param:Value("\${app.reminder.display-zone:Europe/Amsterdam}")
    private val reminderDisplayZone: String
) {
    private val logger = KotlinLogging.logger {}

    private val isDevProfile: Boolean by lazy {
        environment.activeProfiles.contains("dev") || environment.activeProfiles.isEmpty()
    }

    fun sendVerificationEmail(to: String, name: String, token: String) {
        // The token travels in the URL fragment. A query string reaches browser
        // history, proxy and CDN access logs and the Referer header of every
        // request the landing page makes; a fragment is never sent to a server.
        val link = "$frontendUrl/verify-email#token=$token"
        send(
            to = to,
            subject = "Bevestig je e-mailadres | Confirm your email address",
            body = """
                Hoi $name,

                Bevestig je e-mailadres voor F1 Chatter via onderstaande link:
                $link

                Deze link is 24 uur geldig en werkt één keer.
                Heb je dit niet aangevraagd? Dan hoef je niets te doen; zonder
                bevestiging wordt het account niet actief en verwijderen we het.

                ---

                Hi $name,

                Confirm your email address for F1 Chatter with the link below:
                $link

                The link is valid for 24 hours and works once.
                Didn't request this? You can ignore this message. Without
                confirmation the account never becomes active and is removed.
            """.trimIndent()
        )
    }

    fun sendPasswordResetEmail(to: String, name: String, token: String) {
        val link = "$frontendUrl/reset-password#token=$token"
        send(
            to = to,
            subject = "Wachtwoord opnieuw instellen | Reset your password",
            body = """
                Hoi $name,

                Stel via onderstaande link een nieuw wachtwoord in voor F1 Chatter:
                $link

                Deze link is 1 uur geldig en werkt één keer.
                Heb je dit niet aangevraagd? Dan hoef je niets te doen; je
                huidige wachtwoord blijft gewoon werken.

                ---

                Hi $name,

                Set a new F1 Chatter password with the link below:
                $link

                The link is valid for 1 hour and works once.
                Didn't request this? You can ignore this message — your current
                password keeps working.
            """.trimIndent()
        )
    }

    /**
     * Sent when someone registers with an address that already has a password
     * account. The registration endpoint itself answers the same way whether
     * or not the address is known, so this mail is the only place the
     * difference shows — and it only reaches the person who owns the mailbox.
     */
    fun sendAccountAlreadyExistsEmail(to: String, name: String) {
        send(
            to = to,
            subject = "Je hebt al een account | You already have an account",
            body = """
                Hoi $name,

                Er is zojuist geprobeerd een F1 Chatter-account aan te maken met
                dit e-mailadres, maar je hebt er al een. Log in met je
                bestaande wachtwoord, of gebruik "wachtwoord vergeten" als je
                het niet meer weet:
                $frontendUrl/forgot-password

                Was jij dit niet? Dan hoef je niets te doen.

                ---

                Hi $name,

                Someone just tried to create an F1 Chatter account with this
                email address, but you already have one. Sign in with your
                existing password, or use "forgot password" if you don't
                remember it:
                $frontendUrl/forgot-password

                Wasn't you? You can ignore this message.
            """.trimIndent()
        )
    }

    /**
     * Sent when a Facebook-only account asks for a password reset: there is no
     * password to reset, and saying so on the page would leak which addresses
     * have an account.
     */
    fun sendFacebookOnlyAccountEmail(to: String, name: String) {
        send(
            to = to,
            subject = "Inloggen bij F1 Chatter | Signing in to F1 Chatter",
            body = """
                Hoi $name,

                Je vroeg een nieuw wachtwoord aan, maar jouw account logt in via
                Facebook en heeft geen wachtwoord. Gebruik de knop "Inloggen met
                Facebook" op $frontendUrl.

                Wil je voortaan met een wachtwoord inloggen? Registreer dan met
                ditzelfde e-mailadres; na bevestiging wordt het aan je
                bestaande account gekoppeld en behoud je al je voorspellingen.

                ---

                Hi $name,

                You asked for a new password, but your account signs in through
                Facebook and has no password. Use the "Login with Facebook"
                button on $frontendUrl.

                Prefer a password from now on? Register with this same email
                address; after confirming, it is linked to your existing
                account and you keep all your predictions.
            """.trimIndent()
        )
    }

    /**
     * The nudge that goes out shortly before a prediction window shuts.
     *
     * Only ever sent to someone who has not predicted yet, so it never tells a
     * player something they already know. [unsubscribeToken] belongs to this
     * one mail and turns the whole series off — see
     * [com.f1chatter.backend.model.AuthTokenType.REMINDER_UNSUBSCRIBE].
     */
    fun sendPredictionReminderEmail(
        to: String,
        name: String,
        raceName: String,
        isSprint: Boolean,
        deadlineUtc: LocalDateTime,
        predictionPath: String,
        unsubscribeToken: String
    ) {
        val deadline = formatDeadline(deadlineUtc)
        val link = "$frontendUrl$predictionPath"
        val unsubscribeLink = "$frontendUrl/unsubscribe#token=$unsubscribeToken"
        val whatNl = if (isSprint) "sprintvoorspelling" else "voorspelling"
        val whatEn = if (isSprint) "sprint prediction" else "prediction"

        send(
            to = to,
            subject = "Laatste kans: $raceName | Last chance: $raceName",
            body = """
                Hoi $name,

                Je hebt nog geen $whatNl ingevuld voor $raceName.
                Dat kan nog tot $deadline.

                Invullen: $link

                Geen zin meer in deze herinneringen? Zet ze hier uit:
                $unsubscribeLink

                ---

                Hi $name,

                You haven't entered a $whatEn for $raceName yet.
                The window closes at $deadline.

                Make your picks: $link

                Rather not get these reminders? Turn them off here:
                $unsubscribeLink
            """.trimIndent()
        )
    }

    /**
     * Renders a UTC deadline as a wall-clock time, with the zone spelled out
     * so a reader elsewhere is not quietly misled.
     */
    private fun formatDeadline(deadlineUtc: LocalDateTime): String {
        val zone = ZoneId.of(reminderDisplayZone)
        val local = deadlineUtc.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone)
        return "${DEADLINE_FORMAT.format(local)} (${zone.id})"
    }

    private fun send(to: String, subject: String, body: String) {
        val mailSender = mailSenderProvider.ifAvailable
        if (mailSender == null) {
            logUndeliveredMail(to, subject, body)
            return
        }

        val message = SimpleMailMessage().apply {
            setFrom(fromAddress)
            setTo(to)
            setSubject(subject)
            setText(body)
        }

        try {
            mailSender.send(message)
            logger.info { "Sent '$subject' mail" }
        } catch (e: Exception) {
            // A failed send must not take down registration: the account exists,
            // and the user can ask for a new link. Never log the address here —
            // this path is reachable in production.
            logger.error(e) { "Failed to send '$subject' mail: ${e.message}" }
        }
    }

    private fun logUndeliveredMail(to: String, subject: String, body: String) {
        if (isDevProfile) {
            // Local development has no SMTP server, so the link has to be
            // readable somewhere or the flow cannot be walked through by hand.
            logger.info { "No SMTP configured. Mail to $to — $subject\n$body" }
        } else {
            // Outside development the recipient is personal data that has no
            // business sitting in a log file, so only the failure is recorded.
            logger.error { "No SMTP configured: '$subject' mail was NOT delivered. Set MAIL_HOST." }
        }
    }

    private companion object {
        /** Numeric on purpose: one mail carries both languages. */
        val DEADLINE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")
    }
}
