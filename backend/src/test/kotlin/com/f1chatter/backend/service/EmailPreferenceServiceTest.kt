package com.f1chatter.backend.service

import com.f1chatter.backend.exception.InvalidAuthTokenException
import com.f1chatter.backend.model.AuthToken
import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.repository.findByIdOrNull
import java.time.Instant

class EmailPreferenceServiceTest {

    private lateinit var userRepository: UserRepository
    private lateinit var authTokenService: AuthTokenService
    private lateinit var service: EmailPreferenceService

    private val subscribed = User(
        id = 7L,
        facebookId = null,
        name = "Reminder Fan",
        email = "fan@example.com",
        profilePictureUrl = null,
        emailVerified = true,
        raceReminderEmails = true
    )

    @BeforeEach
    fun setup() {
        userRepository = mockk(relaxed = true)
        authTokenService = mockk(relaxed = true)
        service = EmailPreferenceService(userRepository, authTokenService)
        mockkStatic("org.springframework.data.repository.CrudRepositoryExtensionsKt")
    }

    @Test
    fun `reads the switch off the account`() {
        every { userRepository.findByIdOrNull(7L) } returns subscribed

        assertTrue(service.getPreferences(7L).raceReminderEmails)
    }

    @Test
    fun `updating the switch writes it through`() {
        every { userRepository.findByIdOrNull(7L) } returns subscribed
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured }

        val result = service.updatePreferences(7L, raceReminderEmails = false)

        assertFalse(saved.captured.raceReminderEmails)
        assertFalse(result.raceReminderEmails)
    }

    @Test
    fun `a valid unsubscribe link switches reminders off`() {
        every { authTokenService.consume("raw", AuthTokenType.REMINDER_UNSUBSCRIBE) } returns AuthToken(
            id = 1L,
            user = subscribed,
            type = AuthTokenType.REMINDER_UNSUBSCRIBE,
            tokenHash = "hash",
            expiresAt = Instant.now().plusSeconds(60)
        )
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured }

        service.unsubscribeWithToken("raw")

        assertFalse(saved.captured.raceReminderEmails)
    }

    @Test
    fun `a spent or unknown link changes nothing`() {
        every {
            authTokenService.consume("raw", AuthTokenType.REMINDER_UNSUBSCRIBE)
        } throws InvalidAuthTokenException()

        assertThrows<InvalidAuthTokenException> { service.unsubscribeWithToken("raw") }

        verify(exactly = 0) { userRepository.save(any<User>()) }
    }
}
