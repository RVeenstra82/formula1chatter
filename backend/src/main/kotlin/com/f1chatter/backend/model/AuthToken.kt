package com.f1chatter.backend.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

enum class AuthTokenType {
    EMAIL_VERIFICATION,
    PASSWORD_RESET,

    /**
     * The unsubscribe link carried by every prediction reminder. Unlike the
     * two above it is not a way in: redeeming one only ever turns reminder
     * mail off, so the worst a leaked link can do is stop a mail.
     */
    REMINDER_UNSUBSCRIBE
}

/**
 * A single-use, time-limited token mailed to a user.
 *
 * Only the SHA-256 hash of the token is stored. Whoever can read this table —
 * a backup, a leaked dump, an operator — therefore cannot use its contents to
 * take over an account, the same reason passwords are never stored in the clear.
 * Expired and used rows are deleted by [com.f1chatter.backend.service.AuthTokenService]
 * rather than kept around.
 */
@Entity
@Table(
    name = "auth_tokens",
    indexes = [
        Index(name = "idx_auth_tokens_token_hash", columnList = "tokenHash", unique = true),
        Index(name = "idx_auth_tokens_user_id", columnList = "user_id")
    ]
)
data class AuthToken(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = TYPE_COLUMN_LENGTH)
    val type: AuthTokenType,

    @Column(nullable = false, length = HASH_COLUMN_LENGTH)
    val tokenHash: String,

    @Column(nullable = false)
    val expiresAt: Instant,

    val usedAt: Instant? = null,

    @Column(nullable = false)
    val createdAt: Instant = Instant.now()
) {
    fun isUsable(now: Instant): Boolean = usedAt == null && expiresAt.isAfter(now)

    private companion object {
        const val TYPE_COLUMN_LENGTH = 32

        /** SHA-256 rendered as lowercase hex is always 64 characters. */
        const val HASH_COLUMN_LENGTH = 64
    }
}
