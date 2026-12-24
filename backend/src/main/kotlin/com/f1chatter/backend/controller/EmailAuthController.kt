package com.f1chatter.backend.controller

import com.f1chatter.backend.dto.AuthResponse
import com.f1chatter.backend.dto.EmailOnlyRequest
import com.f1chatter.backend.dto.LoginRequest
import com.f1chatter.backend.dto.MessageResponse
import com.f1chatter.backend.dto.RegisterRequest
import com.f1chatter.backend.dto.ResetPasswordRequest
import com.f1chatter.backend.dto.VerifyEmailRequest
import com.f1chatter.backend.service.EmailAuthService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Email registration and sign-in, alongside the Facebook flow in
 * [AuthController].
 *
 * Everything that takes an email address answers with the same generic message
 * whether or not that address is known — see
 * [com.f1chatter.backend.service.EmailAuthService].
 */
@RestController
@RequestMapping("/auth")
class EmailAuthController(
    private val emailAuthService: EmailAuthService
) {

    @PostMapping("/register")
    fun register(@Valid @RequestBody request: RegisterRequest): ResponseEntity<MessageResponse> {
        emailAuthService.register(request)
        return ResponseEntity.ok(MessageResponse(CHECK_YOUR_MAILBOX))
    }

    @PostMapping("/login")
    fun login(@Valid @RequestBody request: LoginRequest): ResponseEntity<AuthResponse> =
        ResponseEntity.ok(emailAuthService.login(request))

    @PostMapping("/verify-email")
    fun verifyEmail(@Valid @RequestBody request: VerifyEmailRequest): ResponseEntity<AuthResponse> =
        ResponseEntity.ok(emailAuthService.verifyEmail(request.token))

    @PostMapping("/resend-verification")
    fun resendVerification(@Valid @RequestBody request: EmailOnlyRequest): ResponseEntity<MessageResponse> {
        emailAuthService.resendVerification(request.email)
        return ResponseEntity.ok(MessageResponse(CHECK_YOUR_MAILBOX))
    }

    @PostMapping("/forgot-password")
    fun forgotPassword(@Valid @RequestBody request: EmailOnlyRequest): ResponseEntity<MessageResponse> {
        emailAuthService.requestPasswordReset(request.email)
        return ResponseEntity.ok(MessageResponse(CHECK_YOUR_MAILBOX))
    }

    @PostMapping("/reset-password")
    fun resetPassword(@Valid @RequestBody request: ResetPasswordRequest): ResponseEntity<MessageResponse> {
        emailAuthService.resetPassword(request.token, request.password)
        return ResponseEntity.ok(MessageResponse("Your password has been changed. You can sign in now."))
    }

    private companion object {
        const val CHECK_YOUR_MAILBOX = "If this email address can be used, a message is on its way to it."
    }
}
