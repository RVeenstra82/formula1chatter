package com.f1chatter.backend.controller

import com.f1chatter.backend.config.AuthenticationHelper
import com.f1chatter.backend.dto.LeaderboardEntryDto
import com.f1chatter.backend.dto.PredictionDto
import com.f1chatter.backend.dto.PredictionResultDto
import com.f1chatter.backend.dto.SeasonProgressDto
import com.f1chatter.backend.service.PredictionService
import com.f1chatter.backend.service.SeasonResolver
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/predictions")
class PredictionController(
    private val predictionService: PredictionService,
    private val authenticationHelper: AuthenticationHelper,
    private val seasonResolver: SeasonResolver
) {
    @PostMapping("/{raceId}")
    fun savePrediction(
        @PathVariable raceId: String,
        @jakarta.validation.Valid @RequestBody predictionDto: PredictionDto
    ): ResponseEntity<Any> {
        return try {
            val userId = authenticationHelper.getAuthenticatedUserId()
            predictionService.savePrediction(userId, raceId, predictionDto)
            ResponseEntity.ok(predictionDto)
        } catch (e: IllegalStateException) {
            ResponseEntity.badRequest().body(mapOf("error" to e.message))
        }
    }

    @GetMapping("/user/{userId}/race/{raceId}")
    fun getUserPredictionForRace(
        @PathVariable userId: Long,
        @PathVariable raceId: String
    ): ResponseEntity<PredictionDto> {
        // A prediction is private until it is revealed: only its owner may read it.
        if (authenticationHelper.getAuthenticatedUserId() != userId) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        }

        val prediction = predictionService.getUserPredictionForRace(userId, raceId)
        return if (prediction != null) {
            ResponseEntity.ok(prediction)
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping("/race/{raceId}/results")
    fun getRaceResults(@PathVariable raceId: String): ResponseEntity<List<PredictionResultDto>> {
        val results = predictionService.getRaceResults(raceId)
        return ResponseEntity.ok(results)
    }

    @GetMapping("/leaderboard")
    fun getSeasonLeaderboard(@RequestParam(required = false) season: Int?): ResponseEntity<List<LeaderboardEntryDto>> {
        val currentSeason = season ?: seasonResolver.displaySeason()
        val leaderboard = predictionService.getSeasonLeaderboard(currentSeason)
        return ResponseEntity.ok(leaderboard)
    }

    @GetMapping("/leaderboard/history")
    fun getSeasonProgress(@RequestParam(required = false) season: Int?): ResponseEntity<SeasonProgressDto> {
        val currentSeason = season ?: seasonResolver.displaySeason()
        return ResponseEntity.ok(predictionService.getSeasonProgress(currentSeason))
    }

    @GetMapping("/user/{userId}/score")
    fun getUserSeasonScore(
        @PathVariable userId: Long,
        @RequestParam(required = false) season: Int?
    ): ResponseEntity<Int> {
        val currentSeason = season ?: seasonResolver.displaySeason()
        val score = predictionService.getUserSeasonScore(userId, currentSeason)
        return ResponseEntity.ok(score)
    }
}
