
package com.f1chatter.backend.service

import com.f1chatter.backend.dto.LeaderboardEntryDto
import com.f1chatter.backend.dto.PredictionDto
import com.f1chatter.backend.dto.PredictionResultDto
import com.f1chatter.backend.dto.SeasonProgressDto
import com.f1chatter.backend.dto.SeasonProgressPlayerDto
import com.f1chatter.backend.dto.SeasonProgressRoundDto
import com.f1chatter.backend.exception.PredictionsNotRevealedException
import com.f1chatter.backend.model.Prediction
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.ApiCacheRepository
import com.f1chatter.backend.repository.PredictionRepository
import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.repository.UserRepository
import com.f1chatter.backend.util.F1SeasonUtils
import com.f1chatter.backend.util.PredictionWindow
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.cache.annotation.CacheEvict
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.NoSuchElementException

@Service
class PredictionService(
    private val predictionRepository: PredictionRepository,
    private val raceRepository: RaceRepository,
    private val userRepository: UserRepository,
    private val apiCacheRepository: ApiCacheRepository
) {
    private val logger = KotlinLogging.logger {}

    @Transactional
    fun savePrediction(userId: Long, raceId: String, predictionDto: PredictionDto): Prediction {
        val user = if (userId == 0L) {
            User.TEST_USER
        } else {
            userRepository.findByIdOrNull(userId)
                ?: throw NoSuchElementException("User not found")
        }

        val race = raceRepository.findByIdOrNull(raceId)
            ?: throw NoSuchElementException("Race not found")

        // Check if predictions are still allowed
        check(!race.raceCompleted) { "Predictions are no longer accepted. Race has been completed." }
        check(!isPredictionsClosed(race)) {
            "Predictions are no longer accepted. Race starts within " +
                "$PREDICTION_CUTOFF_MINUTES minutes or has already started."
        }

        val existingPrediction = predictionRepository.findByUserAndRace(user, race)

        return if (existingPrediction != null) {
            val prediction = existingPrediction
            updatePrediction(prediction, predictionDto)
        } else {
            createPrediction(user, race, predictionDto)
        }
    }

    /**
     * Predictions become public only once nobody can still submit or change one.
     * Before that moment, revealing them would let anyone copy a rival's picks.
     */
    fun arePredictionsRevealed(race: Race): Boolean = race.raceCompleted || isPredictionsClosed(race)

    internal fun isPredictionsClosed(race: Race): Boolean {
        val now = LocalDateTime.now(ZoneOffset.UTC)
        // Treat race time as UTC time to match frontend behavior
        val raceDateTime = LocalDateTime.of(race.date, race.time)
        // toMinutes() truncates toward zero, so the effective cutoff is at the 5:00 mark
        val minutesUntilRace = java.time.Duration.between(now, raceDateTime).toMinutes()

        // Block predictions if race starts within 5 minutes or has already started
        return minutesUntilRace < PREDICTION_CUTOFF_MINUTES
    }

    private fun createPrediction(user: User, race: Race, predictionDto: PredictionDto): Prediction {
        val prediction = Prediction(
            user = user,
            race = race,
            firstPlaceDriverId = predictionDto.firstPlaceDriverId.ifEmpty { "" },
            secondPlaceDriverId = predictionDto.secondPlaceDriverId.ifEmpty { "" },
            thirdPlaceDriverId = predictionDto.thirdPlaceDriverId.ifEmpty { "" },
            fastestLapDriverId = predictionDto.fastestLapDriverId.ifEmpty { "" },
            driverOfTheDayId = predictionDto.driverOfTheDayId.ifEmpty { "" }
        )

        return predictionRepository.save(prediction)
    }

    private fun updatePrediction(prediction: Prediction, predictionDto: PredictionDto): Prediction {
        val updatedPrediction = prediction.copy(
            firstPlaceDriverId = predictionDto.firstPlaceDriverId.ifEmpty { "" },
            secondPlaceDriverId = predictionDto.secondPlaceDriverId.ifEmpty { "" },
            thirdPlaceDriverId = predictionDto.thirdPlaceDriverId.ifEmpty { "" },
            fastestLapDriverId = predictionDto.fastestLapDriverId.ifEmpty { "" },
            driverOfTheDayId = predictionDto.driverOfTheDayId.ifEmpty { "" }
        )

        return predictionRepository.save(updatedPrediction)
    }

    fun getUserPredictionForRace(userId: Long, raceId: String): PredictionDto? {
        val user = if (userId == 0L) {
            User.TEST_USER
        } else {
            userRepository.findByIdOrNull(userId)
                ?: throw NoSuchElementException("User not found")
        }

        val race = raceRepository.findByIdOrNull(raceId)
            ?: throw NoSuchElementException("Race not found")

        val prediction = predictionRepository.findByUserAndRace(user, race)

        return prediction?.toDto()
    }

    private fun Prediction.toDto() = PredictionDto(
        firstPlaceDriverId = firstPlaceDriverId,
        secondPlaceDriverId = secondPlaceDriverId,
        thirdPlaceDriverId = thirdPlaceDriverId,
        fastestLapDriverId = fastestLapDriverId,
        driverOfTheDayId = driverOfTheDayId
    )

    @Transactional
    @CacheEvict(value = ["stats"], allEntries = true)
    fun calculateScores(raceId: String) {
        val race = raceRepository.findByIdOrNull(raceId)
            ?: throw NoSuchElementException("Race not found")

        check(race.raceCompleted && race.firstPlaceDriverId != null) { "Race results not available yet" }

        val predictions = predictionRepository.findByRaceIdOrderByScoreDesc(raceId)

        val updatedPredictions = predictions.map { prediction ->
            prediction.copy(score = scoreOf(prediction, race))
        }

        predictionRepository.saveAll(updatedPredictions)

        // Also evict L2 database stats cache
        try {
            apiCacheRepository.deleteByUrlPrefix("stats://")
            logger.debug { "Evicted L2 database stats cache after score calculation" }
        } catch (e: Exception) {
            logger.warn(e) { "Failed to evict L2 database stats cache" }
        }
    }

    /**
     * An empty pick scores nothing, even when the race result is also empty.
     */
    private fun scoreOf(prediction: Prediction, race: Race): Int {
        var score = 0
        if (prediction.firstPlaceDriverId.matches(race.firstPlaceDriverId)) score += POINTS_FIRST_PLACE
        if (prediction.secondPlaceDriverId.matches(race.secondPlaceDriverId)) score += POINTS_SECOND_PLACE
        if (prediction.thirdPlaceDriverId.matches(race.thirdPlaceDriverId)) score += POINTS_THIRD_PLACE
        if (prediction.fastestLapDriverId.matches(race.fastestLapDriverId)) score += POINTS_FASTEST_LAP
        if (prediction.driverOfTheDayId.matches(race.driverOfTheDayId)) score += POINTS_DRIVER_OF_THE_DAY
        return score
    }

    private fun String.matches(actualDriverId: String?): Boolean = isNotEmpty() && this == actualDriverId

    fun getRaceResults(raceId: String): List<PredictionResultDto> {
        val race = raceRepository.findByIdOrNull(raceId) ?: throw NoSuchElementException("Race not found")

        if (!arePredictionsRevealed(race)) {
            throw PredictionsNotRevealedException(
                "Predictions for this race stay hidden until the prediction window closes."
            )
        }

        val predictions = predictionRepository.findByRaceIdOrderByScoreDesc(raceId)

        // Get current season leaderboard to calculate position changes
        val currentSeasonLeaderboard = getSeasonLeaderboard(race.season)
        val currentPositions = currentSeasonLeaderboard.mapIndexed { index, entry ->
            entry.userId to (index + 1)
        }.toMap()

        // Get previous season leaderboard (before this race)
        val previousSeasonLeaderboard = getSeasonLeaderboardBeforeRace(raceId, race.season)
        val previousPositions = previousSeasonLeaderboard.mapIndexed { index, entry ->
            entry.userId to (index + 1)
        }.toMap()

        return predictions.map { prediction ->
            val currentPosition = currentPositions[prediction.user.id]
            val previousPosition = previousPositions[prediction.user.id]

            PredictionResultDto(
                userId = checkNotNull(prediction.user.id),
                userName = prediction.user.name,
                profilePictureUrl = prediction.user.profilePictureUrl,
                score = prediction.score ?: 0,
                prediction = prediction.toDto(),
                seasonPosition = currentPosition,
                previousSeasonPosition = previousPosition
            )
        }
    }

    fun getSeasonLeaderboard(season: Int = F1SeasonUtils.getCurrentSeason()): List<LeaderboardEntryDto> {
        val leaderboard = predictionRepository.getSeasonLeaderboard(season)
        val userIds = leaderboard.map { it.userId }
        val usersById = userRepository.findAllById(userIds).associateBy { it.id }

        return leaderboard.map { entry ->
            val user = usersById[entry.userId] ?: throw NoSuchElementException("User not found")
            LeaderboardEntryDto(
                userId = checkNotNull(user.id),
                userName = user.name,
                profilePictureUrl = user.profilePictureUrl,
                totalScore = entry.totalScore
            )
        }
    }

    fun getUserSeasonScore(userId: Long, season: Int = F1SeasonUtils.getCurrentSeason()): Int {
        return predictionRepository.getTotalScoreByUserIdAndSeason(userId, season)
    }

    /**
     * The standings after each completed race, for the championship graph.
     *
     * A player who sat a race out keeps the total they already had, so every line runs the
     * full width of the season instead of breaking wherever someone forgot to predict.
     * The field and its order are taken straight from the season leaderboard, so the graph
     * and the standings beside it always show the same people in the same order.
     */
    fun getSeasonProgress(season: Int = F1SeasonUtils.getCurrentSeason()): SeasonProgressDto {
        val predictions = predictionRepository.findCompletedPredictionsBySeason(season)

        // The x-axis comes from the races, not from the predictions: a race nobody predicted
        // is still a round of the season and has to stay on the axis.
        val rounds = raceRepository.findBySeason(season)
            .filter { it.raceCompleted }
            .sortedBy { it.round }
            .map {
                SeasonProgressRoundDto(
                    round = it.round,
                    raceId = it.id,
                    raceName = it.raceName,
                    country = it.country
                )
            }

        if (rounds.isEmpty()) {
            return SeasonProgressDto(season = season, rounds = emptyList(), players = emptyList())
        }

        val scoreByUserAndRace = predictions.associate { (it.user.id to it.race.id) to (it.score ?: 0) }

        // The field and its order come from the leaderboard, not from the predictions, so the
        // graph shows exactly the people the standings next to it show, in the same order.
        // Someone who has only predicted the race still to come stands on the leaderboard with
        // nothing scored yet; they belong in the graph as a flat line at zero, not missing.
        val players = getSeasonLeaderboard(season)
            .map { entry ->
                var running = 0
                val totals = rounds.map { round ->
                    running += scoreByUserAndRace[entry.userId to round.raceId] ?: 0
                    running
                }
                SeasonProgressPlayerDto(
                    userId = entry.userId,
                    userName = entry.userName,
                    cumulativePoints = totals
                )
            }

        return SeasonProgressDto(season = season, rounds = rounds, players = players)
    }

    fun getSeasonLeaderboardBeforeRace(raceId: String, season: Int): List<LeaderboardEntryDto> {
        val race = raceRepository.findByIdOrNull(raceId) ?: throw NoSuchElementException("Race not found")

        // Calculate leaderboard based on races before this race
        val leaderboard = predictionRepository.getSeasonLeaderboardBeforeRace(season, race.round)
        val userIds = leaderboard.map { it.userId }
        val usersById = userRepository.findAllById(userIds).associateBy { it.id }

        return leaderboard.map { entry ->
            val user = usersById[entry.userId] ?: throw NoSuchElementException("User not found")
            LeaderboardEntryDto(
                userId = checkNotNull(user.id),
                userName = user.name,
                profilePictureUrl = user.profilePictureUrl,
                totalScore = entry.totalScore
            )
        }
    }

    private companion object {
        /** Predictions close shortly before lights out, see [isPredictionsClosed]. */
        const val PREDICTION_CUTOFF_MINUTES = PredictionWindow.CUTOFF_MINUTES

        const val POINTS_FIRST_PLACE = 5
        const val POINTS_SECOND_PLACE = 3
        const val POINTS_THIRD_PLACE = 1
        const val POINTS_FASTEST_LAP = 1
        const val POINTS_DRIVER_OF_THE_DAY = 1
    }
}
