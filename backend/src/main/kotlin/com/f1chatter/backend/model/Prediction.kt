package com.f1chatter.backend.model

import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(
    name = "predictions",
    indexes = [
        Index(name = "idx_predictions_user_race", columnList = "user_id, race_id", unique = true),
        Index(name = "idx_predictions_race_id", columnList = "race_id"),
        Index(name = "idx_predictions_user_id", columnList = "user_id")
    ]
)
data class Prediction(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "race_id", nullable = false)
    val race: Race,

    val firstPlaceDriverId: String,
    val secondPlaceDriverId: String,
    val thirdPlaceDriverId: String,
    val fastestLapDriverId: String,
    val driverOfTheDayId: String,

    val score: Int? = null,
    val createdAt: LocalDateTime = LocalDateTime.now()
)
