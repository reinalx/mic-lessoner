package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PracticeTestDb
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface PracticeTestJpaRepository : JpaRepository<PracticeTestDb, UUID> {
    fun findByIdAndOwnerId(
        id: UUID,
        ownerId: UUID,
    ): PracticeTestDb?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PracticeTestDb t where t.id = :id and t.ownerId = :ownerId")
    fun findForUpdate(
        id: UUID,
        ownerId: UUID,
    ): PracticeTestDb?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PracticeTestDb t where t.ownerId = :ownerId and t.endedAt is null")
    fun findInProgressForUpdate(ownerId: UUID): PracticeTestDb?
}
