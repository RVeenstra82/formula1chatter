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
    name = "sprint_predictions",
    indexes = [
        Index(name = "idx_sprint_predictions_user_race", columnList = "user_id, sprint_race_id", unique = true)
    ]
)
data class SprintPrediction(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sprint_race_id", nullable = false)
    val sprintRace: SprintRace,

    val firstPlaceDriverId: String,
    val secondPlaceDriverId: String,
    val thirdPlaceDriverId: String,

    val score: Int? = null,
    val createdAt: LocalDateTime = LocalDateTime.now()
)
