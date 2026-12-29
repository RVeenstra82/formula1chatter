package com.f1chatter.backend.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * When a prediction window shuts.
 *
 * Race and sprint times are stored as naive local values and treated as UTC
 * throughout the app, which is what the frontend does too. The cutoff lives
 * here rather than in each service so the reminder mail and the endpoint that
 * refuses a late prediction cannot drift apart.
 */
object PredictionWindow {

    /** Predictions close this many minutes before lights out. */
    const val CUTOFF_MINUTES = 5L

    /** The last moment a prediction is accepted, in UTC. */
    fun deadlineOf(date: LocalDate, time: LocalTime): LocalDateTime =
        LocalDateTime.of(date, time).minusMinutes(CUTOFF_MINUTES)
}
