package com.f1chatter.backend.exception

/**
 * Base type for everything that can go wrong while signing in or registering.
 *
 * [code] is a stable identifier the frontend switches on to pick a translated
 * message; [message] is the English fallback and what ends up in the logs.
 */
sealed class AuthException(val code: String, message: String) : RuntimeException(message)

/**
 * Wrong password, unknown address, or an account that has no password at all.
 *
 * All three share one exception, and the controller turns all three into the
 * same 401 with the same text, so the response cannot be used to work out
 * which addresses have an account.
 */
class InvalidCredentialsException :
    AuthException("INVALID_CREDENTIALS", "Email address or password is incorrect")

/** The password was right, but the mailbox has not been confirmed yet. */
class EmailNotVerifiedException :
    AuthException("EMAIL_NOT_VERIFIED", "Confirm your email address before signing in")

/** A verification or reset link that is unknown, already used, or past its expiry. */
class InvalidAuthTokenException :
    AuthException("INVALID_TOKEN", "This link is invalid or has expired")

/** Too many attempts from one account in a short window. */
class TooManyAttemptsException(val retryAfterSeconds: Long) :
    AuthException("TOO_MANY_ATTEMPTS", "Too many attempts. Try again later.")
