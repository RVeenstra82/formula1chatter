package com.f1chatter.backend.service

import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.model.SentReminder
import com.f1chatter.backend.model.SprintRace
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.PredictionRepository
import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.repository.SentReminderRepository
import com.f1chatter.backend.repository.SprintPredictionRepository
import com.f1chatter.backend.repository.SprintRaceRepository
import com.f1chatter.backend.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class PredictionReminderServiceTest {

    private lateinit var raceRepository: RaceRepository
    private lateinit var sprintRaceRepository: SprintRaceRepository
    private lateinit var predictionRepository: PredictionRepository
    private lateinit var sprintPredictionRepository: SprintPredictionRepository
    private lateinit var userRepository: UserRepository
    private lateinit var sentReminderRepository: SentReminderRepository
    private lateinit var authTokenService: AuthTokenService
    private lateinit var mailService: MailService

    private val forgetful = user(1L, "forgetful@example.com")
    private val diligent = user(2L, "diligent@example.com")

    @BeforeEach
    fun setup() {
        raceRepository = mockk(relaxed = true)
        sprintRaceRepository = mockk(relaxed = true)
        predictionRepository = mockk(relaxed = true)
        sprintPredictionRepository = mockk(relaxed = true)
        userRepository = mockk(relaxed = true)
        sentReminderRepository = mockk(relaxed = true)
        authTokenService = mockk(relaxed = true)
        mailService = mockk(relaxed = true)

        // A relaxed mock answers the generic save() with a bare Object, which
        // blows up on the way back out; hand back what went in instead.
        every { sentReminderRepository.save(any<SentReminder>()) } answers { firstArg() }
        every { userRepository.findReminderRecipients() } returns listOf(forgetful, diligent)
        every { authTokenService.issue(any(), AuthTokenType.REMINDER_UNSUBSCRIBE) } returns "raw-token"
    }

    private fun service(sprintEnabled: Boolean = false) = PredictionReminderService(
        raceRepository = raceRepository,
        sprintRaceRepository = sprintRaceRepository,
        predictionRepository = predictionRepository,
        sprintPredictionRepository = sprintPredictionRepository,
        userRepository = userRepository,
        sentReminderRepository = sentReminderRepository,
        authTokenService = authTokenService,
        mailService = mailService,
        leadTimeHours = 3L,
        sprintRemindersEnabled = sprintEnabled
    )

    private fun user(id: Long, email: String) = User(
        id = id,
        facebookId = null,
        name = "User $id",
        email = email,
        profilePictureUrl = null,
        emailVerified = true
    )

    /** A race whose prediction window shuts [minutes] from now. */
    private fun raceClosingIn(minutes: Long, id: String = "2026-1"): Race {
        // The window shuts five minutes before lights out, so the start has to
        // sit that much further out to land where the test wants it.
        val start = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(minutes + 5)
        return Race(
            id = id,
            season = 2026,
            round = 1,
            raceName = "Dutch Grand Prix",
            circuitId = "zandvoort",
            circuitName = "Circuit Zandvoort",
            country = "Netherlands",
            locality = "Zandvoort",
            date = start.toLocalDate(),
            time = start.toLocalTime()
        )
    }

    private fun sprintClosingIn(minutes: Long): SprintRace {
        val start = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(minutes + 5)
        return SprintRace(
            id = "2026-1-sprint",
            season = 2026,
            round = 1,
            raceName = "Dutch Grand Prix",
            circuitId = "zandvoort",
            circuitName = "Circuit Zandvoort",
            country = "Netherlands",
            locality = "Zandvoort",
            date = start.toLocalDate(),
            time = start.toLocalTime()
        )
    }

    @Test
    fun `mails only the players who have not predicted yet`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns listOf(raceClosingIn(60))
        every { predictionRepository.findUserIdsByRaceId("2026-1") } returns listOf(diligent.id!!)

        service().sendDueReminders()

        verify(exactly = 1) {
            mailService.sendPredictionReminderEmail(
                to = forgetful.email,
                name = any(),
                raceName = "Dutch Grand Prix",
                isSprint = false,
                deadlineUtc = any(),
                predictionPath = "/races/2026-1/predict",
                unsubscribeToken = "raw-token"
            )
        }
        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                to = diligent.email,
                name = any(),
                raceName = any(),
                isSprint = any(),
                deadlineUtc = any(),
                predictionPath = any(),
                unsubscribeToken = any()
            )
        }
    }

    @Test
    fun `records the send before mailing, so a crash cannot produce a duplicate`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns listOf(raceClosingIn(60))
        every { predictionRepository.findUserIdsByRaceId("2026-1") } returns emptyList()

        val marker = slot<SentReminder>()
        every { sentReminderRepository.save(capture(marker)) } answers { marker.captured }

        service().sendDueReminders()

        assertEquals("2026-1", marker.captured.targetId)
    }

    @Test
    fun `never sends a second reminder for the same deadline`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns listOf(raceClosingIn(60))
        every { predictionRepository.findUserIdsByRaceId("2026-1") } returns emptyList()
        every { sentReminderRepository.findUserIdsByTargetId("2026-1") } returns
            listOf(forgetful.id!!, diligent.id!!)

        service().sendDueReminders()

        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `stays quiet while the deadline is still far away`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns
            listOf(raceClosingIn(minutes = 60 * 8))
        every { predictionRepository.findUserIdsByRaceId(any()) } returns emptyList()

        service().sendDueReminders()

        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `stays quiet once the window has shut`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns
            listOf(raceClosingIn(minutes = -10))
        every { predictionRepository.findUserIdsByRaceId(any()) } returns emptyList()

        service().sendDueReminders()

        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `skips the placeholder address a Facebook account without an email gets`() {
        val placeholder = user(3L, "123456@f1chatter.local")
        every { userRepository.findReminderRecipients() } returns listOf(placeholder)
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns listOf(raceClosingIn(60))
        every { predictionRepository.findUserIdsByRaceId("2026-1") } returns emptyList()

        service().sendDueReminders()

        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `leaves a completed race alone`() {
        val finished = raceClosingIn(60).apply { raceCompleted = true }
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns listOf(finished)

        service().sendDueReminders()

        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `sends nothing for a sprint while sprint reminders are switched off`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns emptyList()
        every { sprintRaceRepository.findUpcomingSprintRaces(any<LocalDate>()) } returns
            listOf(sprintClosingIn(60))

        service(sprintEnabled = false).sendDueReminders()

        verify(exactly = 0) { sprintRaceRepository.findUpcomingSprintRaces(any<LocalDate>()) }
        verify(exactly = 0) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }

    @Test
    fun `points a sprint reminder at the race weekend's own prediction page`() {
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns emptyList()
        every { sprintRaceRepository.findUpcomingSprintRaces(any<LocalDate>()) } returns
            listOf(sprintClosingIn(60))
        every { sprintPredictionRepository.findUserIdsBySprintRaceId("2026-1-sprint") } returns emptyList()
        every { userRepository.findReminderRecipients() } returns listOf(forgetful)

        service(sprintEnabled = true).sendDueReminders()

        verify(exactly = 1) {
            mailService.sendPredictionReminderEmail(
                to = forgetful.email,
                name = any(),
                raceName = any(),
                isSprint = true,
                deadlineUtc = any(),
                // The sprint form lives on the race page, not on a route of its own.
                predictionPath = "/races/2026-1/predict",
                unsubscribeToken = any()
            )
        }
    }

    @Test
    fun `a deadline exactly at the edge of the window still gets a reminder`() {
        // 3 hours is the lead time; a minute inside it must count, or a sweep
        // that lands just before the boundary would skip the race entirely.
        every { raceRepository.findUpcomingRaces(any<LocalDate>()) } returns
            listOf(raceClosingIn(minutes = 60 * 3 - 1))
        every { predictionRepository.findUserIdsByRaceId("2026-1") } returns emptyList()
        every { userRepository.findReminderRecipients() } returns listOf(forgetful)

        service().sendDueReminders()

        verify(exactly = 1) {
            mailService.sendPredictionReminderEmail(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        }
    }
}
