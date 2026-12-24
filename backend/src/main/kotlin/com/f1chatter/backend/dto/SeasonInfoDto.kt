package com.f1chatter.backend.dto

/**
 * @param season the season the API is currently serving data for
 * @param isOffSeason true when that is a past season because the calendar for
 *        the current year has not been published yet
 */
data class SeasonInfoDto(
    val season: Int,
    val isOffSeason: Boolean
)
