package com.f1chatter.backend.service

import com.f1chatter.backend.exception.InvalidAuthTokenException
import com.f1chatter.backend.model.AuthToken
import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.AuthTokenRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.MessageDigest
import java.time.Instant

class AuthTokenServiceTest {

    private lateinit var repository: AuthTokenRepository
    private lateinit var service: AuthTokenService

    private val user = User(
        id = 1L,
        facebookId = null,
        name = "Token User",
        email = "token@example.com",
        profilePictureUrl = null
    )

    @BeforeEach
    fun setup() {
        repository = mockk(relaxed = true)
        service = AuthTokenService(repository)
    }

    private fun sha256Hex(value: String) =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    @Test
    fun `issue stores only the hash of the token it hands out`() {
        val saved = slot<AuthToken>()
        every { repository.save(capture(saved)) } answers { saved.captured }

        val rawToken = service.issue(user, AuthTokenType.EMAIL_VERIFICATION)

        // The raw value must never be recoverable from the table: a dump of
        // auth_tokens should be useless to whoever reads it.
        assertFalse(saved.captured.tokenHash.contains(rawToken))
        assertEquals(sha256Hex(rawToken), saved.captured.tokenHash)
    }

    @Test
    fun `issue invalidates any earlier token of the same kind`() {
        every { repository.save(any()) } answers { firstArg() }

        service.issue(user, AuthTokenType.PASSWORD_RESET)

        verify { repository.deleteByUserIdAndType(1L, AuthTokenType.PASSWORD_RESET) }
    }

    @Test
    fun `consume accepts a live token and marks it used`() {
        val rawToken = "raw-value"
        val token = AuthToken(
            id = 5L,
            user = user,
            type = AuthTokenType.EMAIL_VERIFICATION,
            tokenHash = sha256Hex(rawToken),
            expiresAt = Instant.now().plusSeconds(600)
        )
        every { repository.findByTokenHash(sha256Hex(rawToken)) } returns token
        val saved = slot<AuthToken>()
        every { repository.save(capture(saved)) } answers { saved.captured }

        val result = service.consume(rawToken, AuthTokenType.EMAIL_VERIFICATION)

        assertEquals(5L, result.id)
        assertNotNull(saved.captured.usedAt)
    }

    @Test
    fun `consume rejects a token that was already used`() {
        val rawToken = "raw-value"
        every { repository.findByTokenHash(sha256Hex(rawToken)) } returns AuthToken(
            user = user,
            type = AuthTokenType.EMAIL_VERIFICATION,
            tokenHash = sha256Hex(rawToken),
            expiresAt = Instant.now().plusSeconds(600),
            usedAt = Instant.now().minusSeconds(10)
        )

        assertThrows<InvalidAuthTokenException> {
            service.consume(rawToken, AuthTokenType.EMAIL_VERIFICATION)
        }
    }

    @Test
    fun `consume rejects an expired token`() {
        val rawToken = "raw-value"
        every { repository.findByTokenHash(sha256Hex(rawToken)) } returns AuthToken(
            user = user,
            type = AuthTokenType.EMAIL_VERIFICATION,
            tokenHash = sha256Hex(rawToken),
            expiresAt = Instant.now().minusSeconds(1)
        )

        assertThrows<InvalidAuthTokenException> {
            service.consume(rawToken, AuthTokenType.EMAIL_VERIFICATION)
        }
    }

    @Test
    fun `consume refuses to use a verification token as a reset token`() {
        val rawToken = "raw-value"
        every { repository.findByTokenHash(sha256Hex(rawToken)) } returns AuthToken(
            user = user,
            type = AuthTokenType.EMAIL_VERIFICATION,
            tokenHash = sha256Hex(rawToken),
            expiresAt = Instant.now().plusSeconds(600)
        )

        // Otherwise a verification link, which is handed out on registration
        // for any address, would double as a password-reset link.
        assertThrows<InvalidAuthTokenException> {
            service.consume(rawToken, AuthTokenType.PASSWORD_RESET)
        }
    }

    @Test
    fun `consume rejects an unknown token`() {
        every { repository.findByTokenHash(any()) } returns null

        assertThrows<InvalidAuthTokenException> {
            service.consume("nonsense", AuthTokenType.PASSWORD_RESET)
        }
    }
}
