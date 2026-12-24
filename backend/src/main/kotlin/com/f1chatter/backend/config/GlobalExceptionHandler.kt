package com.f1chatter.backend.config

import com.f1chatter.backend.exception.AuthException
import com.f1chatter.backend.exception.EmailNotVerifiedException
import com.f1chatter.backend.exception.InvalidAuthTokenException
import com.f1chatter.backend.exception.InvalidCredentialsException
import com.f1chatter.backend.exception.PredictionsNotRevealedException
import com.f1chatter.backend.exception.TooManyAttemptsException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(NoSuchElementException::class)
    fun handleNotFound(e: NoSuchElementException): ResponseEntity<Map<String, String?>> =
        ResponseEntity.status(HttpStatus.NOT_FOUND).body(mapOf("error" to e.message))

    @ExceptionHandler(PredictionsNotRevealedException::class)
    fun handleNotRevealed(e: PredictionsNotRevealedException): ResponseEntity<Map<String, String?>> =
        ResponseEntity.status(HttpStatus.FORBIDDEN).body(mapOf("error" to e.message))

    /**
     * Auth failures carry a stable [AuthException.code] next to the message so
     * the frontend can show a translated text without matching on English
     * prose.
     */
    @ExceptionHandler(AuthException::class)
    fun handleAuthException(e: AuthException): ResponseEntity<Map<String, String?>> {
        val status = when (e) {
            is InvalidCredentialsException -> HttpStatus.UNAUTHORIZED
            is EmailNotVerifiedException -> HttpStatus.FORBIDDEN
            is InvalidAuthTokenException -> HttpStatus.BAD_REQUEST
            is TooManyAttemptsException -> HttpStatus.TOO_MANY_REQUESTS
        }

        val builder = ResponseEntity.status(status)
        if (e is TooManyAttemptsException) {
            builder.header(HttpHeaders.RETRY_AFTER, e.retryAfterSeconds.toString())
        }

        return builder.body(mapOf("error" to e.message, "code" to e.code))
    }

    /**
     * Bean-validation failures on a request body. Only the first message per
     * field is returned; the form shows them one at a time anyway.
     */
    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationErrors(e: MethodArgumentNotValidException): ResponseEntity<Map<String, Any?>> {
        val fieldErrors = e.bindingResult.fieldErrors.associate { it.field to it.defaultMessage }
        return ResponseEntity.badRequest().body(
            mapOf(
                "error" to (fieldErrors.values.firstOrNull() ?: "Invalid request"),
                "code" to "VALIDATION_FAILED",
                "fields" to fieldErrors
            )
        )
    }
}
