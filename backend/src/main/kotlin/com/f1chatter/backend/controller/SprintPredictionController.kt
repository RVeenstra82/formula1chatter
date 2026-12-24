package com.f1chatter.backend.controller

import com.f1chatter.backend.config.AuthenticationHelper
import com.f1chatter.backend.dto.SprintPredictionDto
import com.f1chatter.backend.service.SprintPredictionResultDto
import com.f1chatter.backend.service.SprintPredictionService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/sprint-predictions")
class SprintPredictionController(
    private val sprintPredictionService: SprintPredictionService,
    private val authenticationHelper: AuthenticationHelper
) {
    @PostMapping("/{sprintRaceId}")
    fun saveSprintPrediction(
        @PathVariable sprintRaceId: String,
        @jakarta.validation.Valid @RequestBody predictionDto: SprintPredictionDto
    ): ResponseEntity<Any> {
        return try {
            val userId = authenticationHelper.getAuthenticatedUserId()
            sprintPredictionService.saveSprintPrediction(userId, sprintRaceId, predictionDto)
            ResponseEntity.ok(predictionDto)
        } catch (e: IllegalStateException) {
            ResponseEntity.badRequest().body(mapOf("error" to e.message))
        }
    }

    @GetMapping("/user/{userId}/sprint-race/{sprintRaceId}")
    fun getUserSprintPredictionForRace(
        @PathVariable userId: Long,
        @PathVariable sprintRaceId: String
    ): ResponseEntity<SprintPredictionDto> {
        // A prediction is private until it is revealed: only its owner may read it.
        if (authenticationHelper.getAuthenticatedUserId() != userId) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        }

        val prediction = sprintPredictionService.getUserSprintPredictionForRace(userId, sprintRaceId)
        return if (prediction != null) {
            ResponseEntity.ok(prediction)
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping("/sprint-race/{sprintRaceId}/results")
    fun getSprintRaceResults(@PathVariable sprintRaceId: String): ResponseEntity<List<SprintPredictionResultDto>> {
        val results = sprintPredictionService.getSprintRaceResults(sprintRaceId)
        return ResponseEntity.ok(results)
    }
}
