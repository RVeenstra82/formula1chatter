package com.f1chatter.backend.controller

import com.f1chatter.backend.dto.EmailPreferencesDto
import com.f1chatter.backend.dto.UpdateEmailPreferencesRequest
import com.f1chatter.backend.service.EmailPreferenceService
import com.f1chatter.backend.service.JwtService
import com.f1chatter.backend.service.UserService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/users")
class UserController(
    private val userService: UserService,
    private val emailPreferenceService: EmailPreferenceService,
    private val jwtService: JwtService
) {
    @DeleteMapping("/me")
    fun deleteMyAccount(
        @RequestHeader(
            "Authorization",
            required = false
        ) authHeader: String?
    ): ResponseEntity<Map<String, String>> {
        val userId = userIdFrom(authHeader)
            ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(mapOf("error" to "Unauthorized"))

        return try {
            userService.deleteUserAndData(userId)
            ResponseEntity.ok(mapOf("message" to "Account deleted"))
        } catch (e: Exception) {
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(mapOf("error" to (e.message ?: "Failed to delete account")))
        }
    }

    @GetMapping("/me/preferences")
    fun getMyPreferences(
        @RequestHeader("Authorization", required = false) authHeader: String?
    ): ResponseEntity<EmailPreferencesDto> {
        val userId = userIdFrom(authHeader) ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(emailPreferenceService.getPreferences(userId))
    }

    @PutMapping("/me/preferences")
    fun updateMyPreferences(
        @RequestHeader("Authorization", required = false) authHeader: String?,
        @Valid @RequestBody request: UpdateEmailPreferencesRequest
    ): ResponseEntity<EmailPreferencesDto> {
        val userId = userIdFrom(authHeader) ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(emailPreferenceService.updatePreferences(userId, request.raceReminderEmails))
    }

    /** The caller's own id, or null when the bearer token is missing or unreadable. */
    private fun userIdFrom(authHeader: String?): Long? =
        jwtService.extractTokenFromHeader(authHeader)?.let { jwtService.extractUserId(it) }
}
