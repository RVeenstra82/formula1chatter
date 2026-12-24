package com.f1chatter.backend.service

import com.f1chatter.backend.dto.LoginRequest
import com.f1chatter.backend.dto.RegisterRequest
import com.f1chatter.backend.exception.EmailNotVerifiedException
import com.f1chatter.backend.exception.InvalidCredentialsException
import com.f1chatter.backend.exception.TooManyAttemptsException
import com.f1chatter.backend.model.AuthToken
import com.f1chatter.backend.model.AuthTokenType
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.Instant

/**
 * The security-relevant behaviour of email sign-up and sign-in.
 *
 * The two properties worth protecting are spelled out as tests: a password
 * never becomes usable before the mailbox is proven, and no response tells a
 * caller whether an address is registered.
 */
class EmailAuthServiceTest {

    private lateinit var userRepository: UserRepository
    private lateinit var authTokenService: AuthTokenService
    private lateinit var mailService: MailService
    private lateinit var jwtService: JwtService
    private lateinit var rateLimiter: AuthRateLimiter
    private lateinit var service: EmailAuthService

    // Strength 4 instead of the production 10: this test hashes a dozen
    // passwords and only cares that the algorithm round-trips.
    private val passwordEncoder = BCryptPasswordEncoder(4)

    private val password = "correct horse battery"

    @BeforeEach
    fun setup() {
        userRepository = mockk()
        authTokenService = mockk()
        mailService = mockk(relaxed = true)
        jwtService = mockk()
        rateLimiter = AuthRateLimiter()

        every { jwtService.generateToken(any(), any(), any()) } returns "jwt-token"
        every { authTokenService.issue(any(), any()) } returns "raw-token"

        service = EmailAuthService(
            userRepository,
            authTokenService,
            mailService,
            passwordEncoder,
            jwtService,
            rateLimiter
        )
    }

    private fun registerRequest(email: String = "new@example.com") = RegisterRequest(
        name = "New User",
        email = email,
        password = password,
        acceptedPrivacyPolicy = true
    )

    private fun existingUser(
        email: String = "known@example.com",
        passwordHash: String? = null,
        pendingPasswordHash: String? = null,
        facebookId: String? = null,
        emailVerified: Boolean = false
    ) = User(
        id = 1L,
        facebookId = facebookId,
        name = "Known User",
        email = email,
        profilePictureUrl = null,
        passwordHash = passwordHash,
        pendingPasswordHash = pendingPasswordHash,
        emailVerified = emailVerified
    )

    @Test
    fun `register parks the password instead of activating it`() {
        every { userRepository.findByEmail("new@example.com") } returns null
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured.copy(id = 1L) }

        service.register(registerRequest())

        assertNull(saved.captured.passwordHash, "password must not be usable before verification")
        assertNotNull(saved.captured.pendingPasswordHash)
        assertTrue(passwordEncoder.matches(password, saved.captured.pendingPasswordHash))
        assertEquals(false, saved.captured.emailVerified)
        // AVG art. 7(1): the moment consent was given has to be recorded.
        assertNotNull(saved.captured.consentGivenAt)
        verify { mailService.sendVerificationEmail("new@example.com", "New User", "raw-token") }
    }

    @Test
    fun `register normalises the address so case cannot create a second account`() {
        every { userRepository.findByEmail("new@example.com") } returns null
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured.copy(id = 1L) }

        service.register(registerRequest(email = "  NEW@Example.COM "))

        assertEquals("new@example.com", saved.captured.email)
    }

    @Test
    fun `register on an address that already has a password changes nothing`() {
        val existing = existingUser(passwordHash = passwordEncoder.encode("other password"), emailVerified = true)
        every { userRepository.findByEmail("known@example.com") } returns existing

        service.register(registerRequest(email = "known@example.com"))

        // No write at all: a stranger must not be able to overwrite, or even
        // queue, a password on somebody else's account.
        verify(exactly = 0) { userRepository.save(any()) }
        verify(exactly = 0) { authTokenService.issue(any(), any()) }
        verify { mailService.sendAccountAlreadyExistsEmail("known@example.com", "Known User") }
    }

    @Test
    fun `register on a Facebook account parks the password for linking`() {
        val existing = existingUser(facebookId = "fb-1", emailVerified = true)
        every { userRepository.findByEmail("known@example.com") } returns existing
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured }

        service.register(registerRequest(email = "known@example.com"))

        assertNull(saved.captured.passwordHash, "linking must wait for the verification link")
        assertNotNull(saved.captured.pendingPasswordHash)
        assertEquals("fb-1", saved.captured.facebookId)
        verify { mailService.sendVerificationEmail("known@example.com", "Known User", "raw-token") }
    }

    @Test
    fun `verifyEmail promotes the parked password and signs the user in`() {
        val pending = existingUser(pendingPasswordHash = passwordEncoder.encode(password))
        every { authTokenService.consume("raw-token", AuthTokenType.EMAIL_VERIFICATION) } returns
            AuthToken(
                user = pending,
                type = AuthTokenType.EMAIL_VERIFICATION,
                tokenHash = "hash",
                expiresAt = Instant.now().plusSeconds(60)
            )
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured }

        val response = service.verifyEmail("raw-token")

        assertTrue(saved.captured.emailVerified)
        assertTrue(passwordEncoder.matches(password, saved.captured.passwordHash))
        assertNull(saved.captured.pendingPasswordHash)
        assertEquals("jwt-token", response.token)
        assertEquals(1L, response.user.id)
    }

    @Test
    fun `login succeeds for a verified account`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(passwordHash = passwordEncoder.encode(password), emailVerified = true)

        val response = service.login(LoginRequest("known@example.com", password))

        assertEquals("jwt-token", response.token)
    }

    @Test
    fun `login refuses an account whose password is still parked`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(pendingPasswordHash = passwordEncoder.encode(password))

        // The right password, but the mailbox was never proven — and the error
        // is the same one a wrong password gets.
        assertThrows<InvalidCredentialsException> {
            service.login(LoginRequest("known@example.com", password))
        }
    }

    @Test
    fun `login refuses an unverified account that has a password`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(passwordHash = passwordEncoder.encode(password), emailVerified = false)

        assertThrows<EmailNotVerifiedException> {
            service.login(LoginRequest("known@example.com", password))
        }
    }

    @Test
    fun `login on an unknown address fails the same way as a wrong password`() {
        every { userRepository.findByEmail("nobody@example.com") } returns null

        assertThrows<InvalidCredentialsException> {
            service.login(LoginRequest("nobody@example.com", password))
        }
    }

    @Test
    fun `login locks the account out after repeated failures`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(passwordHash = passwordEncoder.encode(password), emailVerified = true)

        repeat(MAX_LOGIN_FAILURES) {
            assertThrows<InvalidCredentialsException> {
                service.login(LoginRequest("known@example.com", "wrong password"))
            }
        }

        // Even the correct password is refused once the window is used up.
        assertThrows<TooManyAttemptsException> {
            service.login(LoginRequest("known@example.com", password))
        }
    }

    @Test
    fun `requestPasswordReset on an unknown address does nothing and does not throw`() {
        every { userRepository.findByEmail("nobody@example.com") } returns null

        service.requestPasswordReset("nobody@example.com")

        verify(exactly = 0) { authTokenService.issue(any(), any()) }
        verify(exactly = 0) { mailService.sendPasswordResetEmail(any(), any(), any()) }
    }

    @Test
    fun `requestPasswordReset on a Facebook-only account explains by mail`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(facebookId = "fb-1", emailVerified = true)

        service.requestPasswordReset("known@example.com")

        verify { mailService.sendFacebookOnlyAccountEmail("known@example.com", "Known User") }
        verify(exactly = 0) { authTokenService.issue(any(), any()) }
    }

    @Test
    fun `requestPasswordReset mails a link to an account that has a password`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(passwordHash = passwordEncoder.encode(password), emailVerified = true)

        service.requestPasswordReset("known@example.com")

        verify { mailService.sendPasswordResetEmail("known@example.com", "Known User", "raw-token") }
    }

    @Test
    fun `resetPassword stores the new password and confirms the address`() {
        val user = existingUser(passwordHash = passwordEncoder.encode("old password"))
        every { authTokenService.consume("raw-token", AuthTokenType.PASSWORD_RESET) } returns
            AuthToken(
                user = user,
                type = AuthTokenType.PASSWORD_RESET,
                tokenHash = "hash",
                expiresAt = Instant.now().plusSeconds(60)
            )
        val saved = slot<User>()
        every { userRepository.save(capture(saved)) } answers { saved.captured }

        service.resetPassword("raw-token", "a brand new password")

        assertTrue(passwordEncoder.matches("a brand new password", saved.captured.passwordHash))
        assertTrue(saved.captured.emailVerified)
    }

    @Test
    fun `resendVerification stays quiet for an already verified account`() {
        every { userRepository.findByEmail("known@example.com") } returns
            existingUser(passwordHash = "hash", emailVerified = true)

        service.resendVerification("known@example.com")

        verify(exactly = 0) { mailService.sendVerificationEmail(any(), any(), any()) }
    }

    private companion object {
        const val MAX_LOGIN_FAILURES = 10
    }
}
