package com.f1chatter.backend.dto

import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * Driver ids come straight from the request body and are stored as-is, so they
 * are bounded here. Empty is allowed: a partial prediction is a valid state.
 */
private const val DRIVER_ID_PATTERN = "^[a-zA-Z0-9_-]*$"

data class PredictionDto(
    @field:Size(max = 64)
    @field:Pattern(regexp = DRIVER_ID_PATTERN, message = "invalid driver id")
    val firstPlaceDriverId: String,

    @field:Size(max = 64)
    @field:Pattern(regexp = DRIVER_ID_PATTERN, message = "invalid driver id")
    val secondPlaceDriverId: String,

    @field:Size(max = 64)
    @field:Pattern(regexp = DRIVER_ID_PATTERN, message = "invalid driver id")
    val thirdPlaceDriverId: String,

    @field:Size(max = 64)
    @field:Pattern(regexp = DRIVER_ID_PATTERN, message = "invalid driver id")
    val fastestLapDriverId: String,

    @field:Size(max = 64)
    @field:Pattern(regexp = DRIVER_ID_PATTERN, message = "invalid driver id")
    val driverOfTheDayId: String
)
