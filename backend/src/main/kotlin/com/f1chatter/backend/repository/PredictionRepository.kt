package com.f1chatter.backend.repository

import com.f1chatter.backend.model.Prediction
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.model.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface PredictionRepository : JpaRepository<Prediction, Long> {
    fun findByUserAndRace(user: User, race: Race): Prediction?

    fun findByRaceOrderByScoreDesc(race: Race): List<Prediction>

    @Query("SELECT p FROM Prediction p WHERE p.race.id = :raceId ORDER BY p.score DESC")
    fun findByRaceIdOrderByScoreDesc(raceId: String): List<Prediction>

    // COALESCE: SUM is null for a user whose predictions this season are all still
    // unscored, and the non-null Kotlin return type turns that into a crash.
    @Query(
        "SELECT COALESCE(SUM(p.score), 0) FROM Prediction p " +
            "WHERE p.user.id = :userId AND p.race.season = :season"
    )
    fun getTotalScoreByUserIdAndSeason(userId: Long, season: Int): Int

    @Query(
        "SELECT p.user.id as userId, COALESCE(SUM(p.score), 0) as totalScore FROM Prediction p " +
            "WHERE p.race.season = :season GROUP BY p.user.id ORDER BY totalScore DESC"
    )
    fun getSeasonLeaderboard(season: Int): List<UserScoreProjection>

    @Query(
        "SELECT p.user.id as userId, COALESCE(SUM(p.score), 0) as totalScore FROM Prediction p " +
            "WHERE p.race.season = :season AND p.race.round < :round " +
            "GROUP BY p.user.id ORDER BY totalScore DESC"
    )
    fun getSeasonLeaderboardBeforeRace(season: Int, round: Int): List<UserScoreProjection>

    /**
     * Every scored prediction of a season, for building the standings after each race.
     *
     * `JOIN FETCH` on both sides: the caller walks user and race on every row, and without
     * it this is one query plus two more per prediction.
     */
    @Query(
        "SELECT p FROM Prediction p JOIN FETCH p.user JOIN FETCH p.race r " +
            "WHERE r.season = :season AND r.raceCompleted = true"
    )
    fun findCompletedPredictionsBySeason(season: Int): List<Prediction>

    @Query("SELECT p FROM Prediction p WHERE p.race.season = :season")
    fun findBySeason(season: Int): List<Prediction>

    @Query("SELECT p FROM Prediction p WHERE p.race = :race")
    fun findByRace(race: Race): List<Prediction>

    fun findByUserId(userId: Long): List<Prediction>

    /** Who already predicted this race — the reminder skips exactly these people. */
    @Query("SELECT p.user.id FROM Prediction p WHERE p.race.id = :raceId")
    fun findUserIdsByRaceId(raceId: String): List<Long>

    @Query("SELECT AVG(p.score) FROM Prediction p WHERE p.score IS NOT NULL")
    fun getAverageScore(): Double?
}
