package com.f1chatter.backend.model

import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(
    name = "users",
    indexes = [
        Index(name = "idx_users_facebook_id", columnList = "facebookId", unique = true),
        // Unique: the email address is the login identifier for password accounts
        // and the key we link a Facebook account to, so two rows may never share one.
        Index(name = "idx_users_email", columnList = "email", unique = true)
    ]
)
data class User(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    /** Null for accounts that registered with an email address instead of Facebook. */
    val facebookId: String? = null,
    val name: String,
    val email: String,
    val profilePictureUrl: String?,

    /**
     * BCrypt hash of the password, or null for an account that only signs in
     * through Facebook. A value here means the mailbox was proven: see
     * [pendingPasswordHash].
     */
    val passwordHash: String? = null,

    /**
     * A password that has been chosen but not yet proven. It is promoted to
     * [passwordHash] only when the user follows the verification link, so
     * registering with somebody else's address never grants access to their
     * account.
     */
    val pendingPasswordHash: String? = null,

    /**
     * Whether the address has been confirmed. Facebook vouches for the address
     * it hands us, so OAuth accounts start out verified.
     */
    @Column(nullable = false)
    val emailVerified: Boolean = false,

    /**
     * When the user agreed to the privacy statement. AVG art. 7(1) requires the
     * controller to be able to demonstrate that consent was given, which means
     * recording the moment — not just a boolean.
     */
    val consentGivenAt: Instant? = null,

    /**
     * Whether we may mail this user a reminder before a prediction deadline.
     *
     * Defaults to on: it is a service message about something the account
     * holder signed up to do, not marketing. Every reminder carries a link
     * that flips this to false without signing in, and the profile page has
     * the same switch.
     */
    @Column(nullable = false)
    val raceReminderEmails: Boolean = true,

    val createdAt: Instant? = null,

    @OneToMany(mappedBy = "user", cascade = [CascadeType.ALL], orphanRemoval = true)
    val predictions: MutableList<Prediction> = mutableListOf()
) {
    companion object {
        val TEST_USER = User(
            id = 0L,
            facebookId = "test-user",
            name = "Test User",
            email = "testuser@f1chatter.com",
            profilePictureUrl = null,
            emailVerified = true
        )
    }
}
