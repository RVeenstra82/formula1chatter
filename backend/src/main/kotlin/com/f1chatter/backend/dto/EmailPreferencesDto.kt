package com.f1chatter.backend.dto

import jakarta.validation.constraints.NotBlank

/** Which mail a user wants from us. One switch today; shaped to grow. */
data class EmailPreferencesDto(
    val raceReminderEmails: Boolean
)

data class UpdateEmailPreferencesRequest(
    val raceReminderEmails: Boolean = true
)

/**
 * The token out of an unsubscribe link. It arrives in a POST body rather than
 * a GET query string on purpose: mail scanners follow links, and a GET that
 * changes a setting would let one silently unsubscribe the reader.
 */
data class UnsubscribeRequest(
    @field:NotBlank(message = "Token is required")
    val token: String = ""
)
