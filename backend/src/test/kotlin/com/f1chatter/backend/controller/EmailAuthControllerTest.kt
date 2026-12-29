package com.f1chatter.backend.controller

import com.f1chatter.backend.config.GlobalExceptionHandler
import com.f1chatter.backend.config.SecurityConfig
import com.f1chatter.backend.exception.InvalidCredentialsException
import com.f1chatter.backend.exception.TooManyAttemptsException
import com.f1chatter.backend.service.EmailAuthService
import com.f1chatter.backend.service.EmailPreferenceService
import com.f1chatter.backend.service.JwtService
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*

@WebMvcTest(EmailAuthController::class)
@Import(SecurityConfig::class, GlobalExceptionHandler::class)
class EmailAuthControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var emailAuthService: EmailAuthService

    @MockitoBean
    private lateinit var emailPreferenceService: EmailPreferenceService

    // Not used by the controller: it keeps JwtAuthenticationFilter, which
    // SecurityConfig wires in, out of the slice's dependency graph.
    @MockitoBean
    private lateinit var jwtService: JwtService

    private fun registerBody(
        name: String = "New User",
        email: String = "new@example.com",
        password: String = "correct horse battery",
        acceptedPrivacyPolicy: Boolean = true
    ) = """
        {
            "name": "$name",
            "email": "$email",
            "password": "$password",
            "acceptedPrivacyPolicy": $acceptedPrivacyPolicy
        }
    """.trimIndent()

    @Test
    fun `register answers with the same message for any address`() {
        mockMvc.perform(
            post("/api/auth/register").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody())
        )
            .andExpect(status().isOk)
            // Nothing in the body says whether the address was already taken.
            .andExpect(jsonPath("$.message").value("If this email address can be used, a message is on its way to it."))
    }

    @Test
    fun `register is refused without consent`() {
        mockMvc.perform(
            post("/api/auth/register").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(acceptedPrivacyPolicy = false))
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))

        // AVG art. 7: no consent, no processing — the service must never see it.
        verify(emailAuthService, never()).register(any())
    }

    @Test
    fun `register is refused with a password below the minimum length`() {
        mockMvc.perform(
            post("/api/auth/register").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(password = "short"))
        )
            .andExpect(status().isBadRequest)

        verify(emailAuthService, never()).register(any())
    }

    @Test
    fun `register is refused with a malformed address`() {
        mockMvc.perform(
            post("/api/auth/register").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(email = "not-an-address"))
        )
            .andExpect(status().isBadRequest)

        verify(emailAuthService, never()).register(any())
    }

    @Test
    fun `login answers 401 with a code the UI can translate`() {
        whenever(emailAuthService.login(any())).thenThrow(InvalidCredentialsException())

        mockMvc.perform(
            post("/api/auth/login").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"known@example.com","password":"wrong password"}""")
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
    }

    @Test
    fun `login answers 429 with a Retry-After header when throttled`() {
        whenever(emailAuthService.login(any())).thenThrow(TooManyAttemptsException(900))

        mockMvc.perform(
            post("/api/auth/login").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"known@example.com","password":"wrong password"}""")
        )
            .andExpect(status().isTooManyRequests)
            .andExpect(header().string("Retry-After", "900"))
    }

    @Test
    fun `forgot-password answers the same whether or not the address is known`() {
        mockMvc.perform(
            post("/api/auth/forgot-password").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"nobody@example.com"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("If this email address can be used, a message is on its way to it."))
    }
}
