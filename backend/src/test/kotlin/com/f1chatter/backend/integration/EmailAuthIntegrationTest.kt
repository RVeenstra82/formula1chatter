package com.f1chatter.backend.integration

import com.f1chatter.backend.dto.LoginRequest
import com.f1chatter.backend.dto.RegisterRequest
import com.f1chatter.backend.exception.InvalidAuthTokenException
import com.f1chatter.backend.exception.InvalidCredentialsException
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.AuthTokenRepository
import com.f1chatter.backend.repository.UserRepository
import com.f1chatter.backend.service.EmailAuthService
import com.f1chatter.backend.service.MailService
import com.f1chatter.backend.service.UserService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean

/**
 * The sign-up flow end to end against a real database.
 *
 * Deliberately **not** `@Transactional`: each service call has to commit on its
 * own, the way it does in production. Running the whole test inside one
 * transaction would hide exactly the JPA problems this test exists to catch.
 *
 * [MailService] is the one collaborator that is faked — it is also how the test
 * gets hold of the raw token, which by design exists nowhere else.
 */
@SpringBootTest
@ActiveProfiles("test")
class EmailAuthIntegrationTest {

    @Autowired
    private lateinit var emailAuthService: EmailAuthService

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var authTokenRepository: AuthTokenRepository

    @Autowired
    private lateinit var userService: UserService

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @MockitoBean
    private lateinit var mailService: MailService

    private val password = "correct horse battery"
    private val createdEmails = mutableListOf<String>()

    @AfterEach
    fun cleanup() {
        createdEmails.forEach { email ->
            userRepository.findByEmail(email)?.id?.let { userService.deleteUserAndData(it) }
        }
        createdEmails.clear()
    }

    private fun register(email: String, name: String = "Integration User") {
        createdEmails += email
        emailAuthService.register(
            RegisterRequest(
                name = name,
                email = email,
                password = password,
                acceptedPrivacyPolicy = true
            )
        )
    }

    private fun captureVerificationToken(email: String): String {
        val tokenCaptor = argumentCaptor<String>()
        verify(mailService).sendVerificationEmail(org.mockito.kotlin.eq(email), any(), tokenCaptor.capture())
        return tokenCaptor.lastValue
    }

    @Test
    fun `register, verify and sign in`() {
        val email = "flow@example.com"
        register(email)

        val stored = requireNotNull(userRepository.findByEmail(email))
        assertThat(stored.passwordHash).isNull()
        assertThat(stored.pendingPasswordHash).isNotNull()
        assertThat(stored.emailVerified).isFalse()
        assertThat(stored.consentGivenAt).isNotNull()

        // Before verification the right password is still refused.
        assertThrows<InvalidCredentialsException> {
            emailAuthService.login(LoginRequest(email, password))
        }

        val response = emailAuthService.verifyEmail(captureVerificationToken(email))
        assertThat(response.token).isNotBlank()
        assertThat(response.user.email).isEqualTo(email)

        val verified = requireNotNull(userRepository.findByEmail(email))
        assertThat(verified.emailVerified).isTrue()
        assertThat(passwordEncoder.matches(password, verified.passwordHash)).isTrue()
        assertThat(verified.pendingPasswordHash).isNull()

        assertThat(emailAuthService.login(LoginRequest(email, password)).token).isNotBlank()
    }

    @Test
    fun `a verification link works only once`() {
        val email = "once@example.com"
        register(email)
        val token = captureVerificationToken(email)

        emailAuthService.verifyEmail(token)

        assertThrows<InvalidAuthTokenException> { emailAuthService.verifyEmail(token) }
    }

    @Test
    fun `registering on a Facebook account links it only after the link is followed`() {
        val email = "linked@example.com"
        createdEmails += email
        userRepository.save(
            User(
                facebookId = "fb-integration",
                name = "Facebook User",
                email = email,
                profilePictureUrl = null,
                emailVerified = true
            )
        )

        register(email, name = "Impostor Name")

        val pending = requireNotNull(userRepository.findByEmail(email))
        // Still no usable password: whoever asked has not proven the mailbox.
        assertThat(pending.passwordHash).isNull()
        assertThat(pending.pendingPasswordHash).isNotNull()
        // And the account keeps its own name — registering must not rename it.
        assertThat(pending.name).isEqualTo("Facebook User")

        emailAuthService.verifyEmail(captureVerificationToken(email))

        val linked = requireNotNull(userRepository.findByEmail(email))
        assertThat(linked.facebookId).isEqualTo("fb-integration")
        assertThat(passwordEncoder.matches(password, linked.passwordHash)).isTrue()
        // One account, not two: the predictions stay on a single profile.
        assertThat(userRepository.findAll().count { it.email == email }).isEqualTo(1)
    }

    @Test
    fun `password reset replaces the password and burns the link`() {
        val email = "reset@example.com"
        register(email)
        emailAuthService.verifyEmail(captureVerificationToken(email))

        emailAuthService.requestPasswordReset(email)
        val resetCaptor = argumentCaptor<String>()
        verify(mailService).sendPasswordResetEmail(org.mockito.kotlin.eq(email), any(), resetCaptor.capture())
        val resetToken = resetCaptor.lastValue

        emailAuthService.resetPassword(resetToken, "a brand new password")

        assertThat(emailAuthService.login(LoginRequest(email, "a brand new password")).token).isNotBlank()
        assertThrows<InvalidCredentialsException> {
            emailAuthService.login(LoginRequest(email, password))
        }
        assertThrows<InvalidAuthTokenException> {
            emailAuthService.resetPassword(resetToken, "yet another password")
        }
    }

    @Test
    fun `a second registration on the same address does not overwrite the password`() {
        val email = "taken@example.com"
        register(email)
        emailAuthService.verifyEmail(captureVerificationToken(email))

        emailAuthService.register(
            RegisterRequest(
                name = "Impostor",
                email = email,
                password = "the impostors password",
                acceptedPrivacyPolicy = true
            )
        )

        val user = requireNotNull(userRepository.findByEmail(email))
        assertThat(passwordEncoder.matches(password, user.passwordHash)).isTrue()
        assertThat(user.pendingPasswordHash).isNull()
        verify(mailService).sendAccountAlreadyExistsEmail(org.mockito.kotlin.eq(email), any())
    }

    @Test
    fun `deleting the account removes its outstanding links`() {
        val email = "gone@example.com"
        register(email)

        val userId = requireNotNull(userRepository.findByEmail(email)?.id)
        assertThat(authTokenRepository.findAll().any { it.user.id == userId }).isTrue()

        userService.deleteUserAndData(userId)
        createdEmails.remove(email)

        assertThat(authTokenRepository.findAll().none { it.user.id == userId }).isTrue()
    }

    @Test
    fun `a reset request for an unknown address sends nothing`() {
        emailAuthService.requestPasswordReset("stranger@example.com")

        verify(mailService, never()).sendPasswordResetEmail(any(), any(), any())
        verify(mailService, never()).sendFacebookOnlyAccountEmail(any(), any())
    }
}
