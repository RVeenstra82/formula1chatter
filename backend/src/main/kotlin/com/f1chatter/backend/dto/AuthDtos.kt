package com.f1chatter.backend.dto

import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * Shared password bounds.
 *
 * The lower bound follows NIST SP 800-63B: length is what makes a password
 * hard to guess, so we ask for a long one instead of imposing character-class
 * rules that mostly produce `Password1!`. The upper bound is BCrypt's own —
 * it silently ignores everything past 72 bytes, and a password that is
 * truncated without the user knowing is worse than one that is rejected.
 */
object PasswordPolicy {
    const val MIN_LENGTH = 10
    const val MAX_LENGTH = 72
}

data class RegisterRequest(
    @field:NotBlank(message = "Name is required")
    @field:Size(max = 100, message = "Name may be at most 100 characters")
    val name: String = "",

    @field:NotBlank(message = "Email is required")
    @field:Email(message = "Enter a valid email address")
    @field:Size(max = 254, message = "Email may be at most 254 characters")
    val email: String = "",

    @field:Size(
        min = PasswordPolicy.MIN_LENGTH,
        max = PasswordPolicy.MAX_LENGTH,
        message = "Password must be between 10 and 72 characters"
    )
    val password: String = "",

    /**
     * AVG art. 6(1)(a)/7: consent has to be an active, informed choice, so the
     * box is unticked by default and the request is refused without it.
     */
    @field:AssertTrue(message = "You must accept the privacy statement to register")
    val acceptedPrivacyPolicy: Boolean = false
)

data class LoginRequest(
    @field:NotBlank(message = "Email is required")
    @field:Email(message = "Enter a valid email address")
    val email: String = "",

    @field:NotBlank(message = "Password is required")
    val password: String = ""
)

data class EmailOnlyRequest(
    @field:NotBlank(message = "Email is required")
    @field:Email(message = "Enter a valid email address")
    val email: String = ""
)

data class ResetPasswordRequest(
    @field:NotBlank(message = "Token is required")
    val token: String = "",

    @field:Size(
        min = PasswordPolicy.MIN_LENGTH,
        max = PasswordPolicy.MAX_LENGTH,
        message = "Password must be between 10 and 72 characters"
    )
    val password: String = ""
)

data class VerifyEmailRequest(
    @field:NotBlank(message = "Token is required")
    val token: String = ""
)

/** A successful sign-in: the bearer token plus the profile the frontend renders. */
data class AuthResponse(
    val token: String,
    val user: UserDto
)

/**
 * Deliberately says nothing about whether the address is known. Returning
 * "no such account" here would turn the endpoint into a way to find out who
 * has registered.
 */
data class MessageResponse(
    val message: String
)
