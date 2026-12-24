package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.UserDb
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface UserJpaRepository : JpaRepository<UserDb, UUID> {
    fun findByUsername(username: String): UserDb?

    fun findAllByOrderByUsername(): List<UserDb>

    @Modifying
    @Query(
        value =
            "INSERT INTO lessoner.app_user " +
                "(owner_id, username, password_hash, active, created_at, updated_at) " +
                "VALUES (:ownerId, :username, :passwordHash, :active, :now, :now) ON CONFLICT DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("ownerId") ownerId: UUID,
        @Param("username") username: String,
        @Param("passwordHash") passwordHash: String,
        @Param("active") active: Boolean,
        @Param("now") now: Instant,
    ): Int
}
