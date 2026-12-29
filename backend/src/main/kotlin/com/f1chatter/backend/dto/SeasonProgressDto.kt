package com.f1chatter.backend.dto

/**
 * The season standings as they stood after each completed race, which is what a
 * championship graph plots.
 *
 * [SeasonProgressPlayerDto.cumulativePoints] is positional: entry `i` is the player's total
 * after [SeasonProgressDto.rounds] entry `i`. Sending the totals rather than per-race scores
 * keeps the running sum in one place, so the chart cannot disagree with the leaderboard.
 */
data class SeasonProgressDto(
    val season: Int,
    val rounds: List<SeasonProgressRoundDto>,
    val players: List<SeasonProgressPlayerDto>
)

data class SeasonProgressRoundDto(
    val round: Int,
    val raceId: String,
    val raceName: String,
    val country: String
)

data class SeasonProgressPlayerDto(
    val userId: Long,
    val userName: String,
    val cumulativePoints: List<Int>
)
