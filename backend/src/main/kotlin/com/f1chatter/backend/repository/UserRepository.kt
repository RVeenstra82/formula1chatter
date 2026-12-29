package com.f1chatter.backend.repository

import com.f1chatter.backend.model.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface UserRepository : JpaRepository<User, Long> {
    fun findByFacebookId(facebookId: String): User?
    fun findByEmail(email: String): User?

    /**
     * Everybody who may receive a prediction reminder.
     *
     * Unverified addresses are excluded: we have no proof the mailbox belongs
     * to the person who typed it, and a reminder would be mail they never
     * asked for.
     */
    @Query("SELECT u FROM User u WHERE u.raceReminderEmails = true AND u.emailVerified = true")
    fun findReminderRecipients(): List<User>
}
