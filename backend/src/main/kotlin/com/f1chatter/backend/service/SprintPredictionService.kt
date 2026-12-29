package com.f1chatter.backend.service

import com.f1chatter.backend.dto.SprintPredictionDto
import com.f1chatter.backend.exception.PredictionsNotRevealedException
import com.f1chatter.backend.model.SprintPrediction
import com.f1chatter.backend.model.SprintRace
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.SprintPredictionRepository
import com.f1chatter.backend.repository.SprintRaceRepository
import com.f1chatter.backend.repository.UserRepository
import com.f1chatter.backend.util.PredictionWindow
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.NoSuchElementException

@Service
class SprintPredictionService(
    private val sprintPredictionRepository: SprintPredictionRepository,
    private val sprintRaceRepository: SprintRaceRepository,
    private val userRepository: UserRepository
) {
    @Transactional
    fun saveSprintPrediction(
        userId: Long,
        sprintRaceId: String,
        predictionDto: SprintPredictionDto
    ): SprintPrediction {
        val user = if (userId == 0L) {
            User.TEST_USER
        } else {
            userRepository.findByIdOrNull(userId)
                ?: throw NoSuchElementException("User not found")
        }

        val sprintRace = sprintRaceRepository.findByIdOrNull(sprintRaceId)
            ?: throw NoSuchElementException("Sprint race not found")

        // Check if predictions are still allowed
        check(!sprintRace.sprintCompleted) {
            "Sprint predictions are no longer accepted. Sprint race has been completed."
        }
        check(!isSprintPredictionsClosed(sprintRace)) {
            "Sprint predictions are no longer accepted. Sprint race starts within " +
                "$PREDICTION_CUTOFF_MINUTES minutes or has already started."
        }

        val existingPrediction = sprintPredictionRepository.findByUserAndSprintRace(user, sprintRace)

        return if (existingPrediction != null) {
            updateSprintPrediction(existingPrediction, predictionDto)
        } else {
            createSprintPrediction(user, sprintRace, predictionDto)
        }
    }

    /**
     * Sprint predictions become public only once nobody can still submit or change one.
     * Before that moment, revealing them would let anyone copy a rival's picks.
     */
    fun areSprintPredictionsRevealed(sprintRace: SprintRace): Boolean =
        sprintRace.sprintCompleted || isSprintPredictionsClosed(sprintRace)

    internal fun isSprintPredictionsClosed(sprintRace: SprintRace): Boolean {
        val now = LocalDateTime.now(ZoneOffset.UTC)
        // Treat sprint race time as UTC time to match frontend behavior
        val sprintRaceDateTime = LocalDateTime.of(sprintRace.date, sprintRace.time)
        val minutesUntilSprintRace = java.time.Duration.between(now, sprintRaceDateTime).toMinutes()

        // Block predictions if sprint race starts within 5 minutes or has already started
        return minutesUntilSprintRace < PREDICTION_CUTOFF_MINUTES
    }

    private fun createSprintPrediction(
        user: User,
        sprintRace: SprintRace,
        predictionDto: SprintPredictionDto
    ): SprintPrediction {
        val prediction = SprintPrediction(
            user = user,
            sprintRace = sprintRace,
            firstPlaceDriverId = predictionDto.firstPlaceDriverId.ifEmpty { "" },
            secondPlaceDriverId = predictionDto.secondPlaceDriverId.ifEmpty { "" },
            thirdPlaceDriverId = predictionDto.thirdPlaceDriverId.ifEmpty { "" }
        )

        return sprintPredictionRepository.save(prediction)
    }

    private fun updateSprintPrediction(
        prediction: SprintPrediction,
        predictionDto: SprintPredictionDto
    ): SprintPrediction {
        val updatedPrediction = prediction.copy(
            firstPlaceDriverId = predictionDto.firstPlaceDriverId.ifEmpty { "" },
            secondPlaceDriverId = predictionDto.secondPlaceDriverId.ifEmpty { "" },
            thirdPlaceDriverId = predictionDto.thirdPlaceDriverId.ifEmpty { "" }
        )

        return sprintPredictionRepository.save(updatedPrediction)
    }

    fun getUserSprintPredictionForRace(userId: Long, sprintRaceId: String): SprintPredictionDto? {
        val user = userRepository.findByIdOrNull(userId)
            ?: throw NoSuchElementException("User not found")

        val sprintRace = sprintRaceRepository.findByIdOrNull(sprintRaceId)
            ?: throw NoSuchElementException("Sprint race not found")

        val prediction = sprintPredictionRepository.findByUserAndSprintRace(user, sprintRace)

        return prediction?.toDto()
    }

    private fun SprintPrediction.toDto() = SprintPredictionDto(
        firstPlaceDriverId = firstPlaceDriverId,
        secondPlaceDriverId = secondPlaceDriverId,
        thirdPlaceDriverId = thirdPlaceDriverId
    )

    @Transactional
    fun calculateSprintScores(sprintRaceId: String) {
        val sprintRace = sprintRaceRepository.findByIdOrNull(sprintRaceId)
            ?: throw NoSuchElementException("Sprint race not found")

        check(sprintRace.sprintCompleted && sprintRace.firstPlaceDriverId != null) {
            "Sprint race results not available yet"
        }

        val predictions = sprintPredictionRepository.findBySprintRaceIdOrderByScoreDesc(sprintRaceId)

        predictions.forEach { prediction ->
            sprintPredictionRepository.save(prediction.copy(score = scoreOf(prediction, sprintRace)))
        }
    }

    /**
     * Sprint predictions cover the podium only — no fastest lap, no driver of
     * the day. An empty pick scores nothing.
     */
    private fun scoreOf(prediction: SprintPrediction, sprintRace: SprintRace): Int {
        var score = 0
        if (prediction.firstPlaceDriverId.matches(sprintRace.firstPlaceDriverId)) score += POINTS_FIRST_PLACE
        if (prediction.secondPlaceDriverId.matches(sprintRace.secondPlaceDriverId)) score += POINTS_SECOND_PLACE
        if (prediction.thirdPlaceDriverId.matches(sprintRace.thirdPlaceDriverId)) score += POINTS_THIRD_PLACE
        return score
    }

    private fun String.matches(actualDriverId: String?): Boolean = isNotEmpty() && this == actualDriverId

    fun getSprintRaceResults(sprintRaceId: String): List<SprintPredictionResultDto> {
        val sprintRace = sprintRaceRepository.findByIdOrNull(sprintRaceId)
            ?: throw NoSuchElementException("Sprint race not found")

        if (!areSprintPredictionsRevealed(sprintRace)) {
            throw PredictionsNotRevealedException(
                "Predictions for this sprint race stay hidden until the prediction window closes."
            )
        }

        val predictions = sprintPredictionRepository.findBySprintRaceIdOrderByScoreDesc(sprintRaceId)

        return predictions.map { prediction ->
            SprintPredictionResultDto(
                userId = checkNotNull(prediction.user.id),
                userName = prediction.user.name,
                profilePictureUrl = prediction.user.profilePictureUrl,
                score = prediction.score ?: 0,
                prediction = prediction.toDto()
            )
        }
    }

    private companion object {
        /** Predictions close shortly before lights out, see [isSprintPredictionsClosed]. */
        const val PREDICTION_CUTOFF_MINUTES = PredictionWindow.CUTOFF_MINUTES

        const val POINTS_FIRST_PLACE = 5
        const val POINTS_SECOND_PLACE = 3
        const val POINTS_THIRD_PLACE = 1
    }
}

data class SprintPredictionResultDto(
    val userId: Long,
    val userName: String,
    val profilePictureUrl: String?,
    val score: Int,
    val prediction: SprintPredictionDto
)
