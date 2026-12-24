package com.f1chatter.backend.repository

import com.f1chatter.backend.model.AuthToken
import com.f1chatter.backend.model.AuthTokenType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
interface AuthTokenRepository : JpaRepository<AuthToken, Long> {
    fun findByTokenHash(tokenHash: String): AuthToken?

    fun deleteByUserIdAndType(userId: Long, type: AuthTokenType)

    fun deleteByUserId(userId: Long)

    @Modifying
    @Query("DELETE FROM AuthToken t WHERE t.expiresAt < :cutoff")
    fun deleteExpiredBefore(@Param("cutoff") cutoff: Instant): Int
}
