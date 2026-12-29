package com.f1chatter.backend.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

/**
 * One row per reminder actually sent, so nobody gets the same one twice.
 *
 * The scheduler wakes up every few minutes and would otherwise re-send for the
 * whole window before a deadline. Idempotency lives in the database rather
 * than in memory on purpose: the backend sleeps on Render's free tier and
 * loses any in-process state when it does.
 *
 * [targetId] is the race id (`2026-1`) or the sprint race id (`2026-1-sprint`),
 * which are distinct by construction, so one column covers both kinds.
 */
@Entity
@Table(
    name = "sent_reminders",
    indexes = [
        Index(name = "idx_sent_reminders_user_target", columnList = "user_id,targetId", unique = true)
    ]
)
data class SentReminder(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(nullable = false, length = TARGET_ID_LENGTH)
    val targetId: String,

    @Column(nullable = false)
    val sentAt: Instant = Instant.now()
) {
    private companion object {
        /** `<season>-<round>-sprint` never comes close, but leave room. */
        const val TARGET_ID_LENGTH = 64
    }
}
