package com.f1chatter.backend.repository

import com.f1chatter.backend.model.SentReminder
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
interface SentReminderRepository : JpaRepository<SentReminder, Long> {

    @Query("SELECT r.user.id FROM SentReminder r WHERE r.targetId = :targetId")
    fun findUserIdsByTargetId(@Param("targetId") targetId: String): List<Long>

    fun deleteByUserId(userId: Long)

    @Modifying
    @Query("DELETE FROM SentReminder r WHERE r.sentAt < :cutoff")
    fun deleteSentBefore(@Param("cutoff") cutoff: Instant): Int
}
