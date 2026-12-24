package com.f1chatter.backend.dto

import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class SprintPredictionDto(
    @field:Size(max = 64)
    @field:Pattern(regexp = "^[a-zA-Z0-9_-]*$", message = "invalid driver id")
    val firstPlaceDriverId: String,

    @field:Size(max = 64)
    @field:Pattern(regexp = "^[a-zA-Z0-9_-]*$", message = "invalid driver id")
    val secondPlaceDriverId: String,

    @field:Size(max = 64)
    @field:Pattern(regexp = "^[a-zA-Z0-9_-]*$", message = "invalid driver id")
    val thirdPlaceDriverId: String
)
