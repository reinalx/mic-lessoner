package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.LoginAttemptsDb
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface LoginAttemptsJpaRepository : JpaRepository<LoginAttemptsDb, String> {
    @Modifying
    @Query(
        value =
            "INSERT INTO lessoner.login_attempt (username, failed_attempts, updated_at) " +
                "VALUES (:username, 0, now()) ON CONFLICT (username) DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("username") username: String,
    )

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LoginAttemptsDb a where a.username = :username")
    fun findForUpdate(
        @Param("username") username: String,
    ): LoginAttemptsDb?
}
