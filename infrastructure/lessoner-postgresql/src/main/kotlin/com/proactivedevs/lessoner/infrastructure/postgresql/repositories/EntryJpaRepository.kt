package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.EntryDb
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface EntryJpaRepository : JpaRepository<EntryDb, UUID> {
    @Modifying
    @Query(
        value =
            "INSERT INTO lessoner.entry (id, owner_id, type, original_text, corrected_text, explanation, " +
                "class_session_id, occurred_at, created_at, updated_at, idempotency_key, request_fingerprint) " +
                "VALUES (:id, :ownerId, :type, :originalText, :correctedText, :explanation, :classSessionId, " +
                ":occurredAt, :createdAt, :updatedAt, :idempotencyKey, :requestFingerprint) " +
                "ON CONFLICT (owner_id, idempotency_key) DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("id") id: UUID,
        @Param("ownerId") ownerId: UUID,
        @Param("type") type: String,
        @Param("originalText") originalText: String,
        @Param("correctedText") correctedText: String,
        @Param("explanation") explanation: String?,
        @Param("classSessionId") classSessionId: UUID?,
        @Param("occurredAt") occurredAt: Instant,
        @Param("createdAt") createdAt: Instant,
        @Param("updatedAt") updatedAt: Instant,
        @Param("idempotencyKey") idempotencyKey: UUID,
        @Param("requestFingerprint") requestFingerprint: String,
    ): Int

    @Modifying
    @Query(
        value = "INSERT INTO lessoner.entry_tag (entry_id, tag_id) VALUES (:entryId, :tagId)",
        nativeQuery = true,
    )
    fun insertTag(
        @Param("entryId") entryId: UUID,
        @Param("tagId") tagId: UUID,
    )

    @Query(
        value = "SELECT * FROM lessoner.entry WHERE owner_id = :ownerId AND idempotency_key = :idempotencyKey",
        nativeQuery = true,
    )
    fun findByOwnerIdAndIdempotencyKey(
        @Param("ownerId") ownerId: UUID,
        @Param("idempotencyKey") idempotencyKey: UUID,
    ): EntryDb?

    fun findByOwnerIdAndClassSessionIdOrderByOccurredAtDescCreatedAtDesc(
        ownerId: UUID,
        classSessionId: UUID,
    ): List<EntryDb>

    fun findByIdAndOwnerId(
        id: UUID,
        ownerId: UUID,
    ): EntryDb?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EntryDb e where e.id = :id and e.ownerId = :ownerId")
    fun findForUpdate(
        @Param("id") id: UUID,
        @Param("ownerId") ownerId: UUID,
    ): EntryDb?

    @Modifying(clearAutomatically = true)
    @Query(
        value =
            "UPDATE lessoner.entry SET deleted_at = COALESCE(deleted_at, :now) " +
                "WHERE id = :id AND owner_id = :ownerId",
        nativeQuery = true,
    )
    fun markDeleted(
        @Param("id") id: UUID,
        @Param("ownerId") ownerId: UUID,
        @Param("now") now: Instant,
    ): Int

    @Modifying(clearAutomatically = true)
    @Query(
        value = "DELETE FROM lessoner.entry WHERE owner_id = :ownerId AND deleted_at IS NOT NULL AND id <> :id",
        nativeQuery = true,
    )
    fun purgeDeletedExcept(
        @Param("ownerId") ownerId: UUID,
        @Param("id") id: UUID,
    ): Int

    @Modifying(clearAutomatically = true)
    @Query(
        value = "UPDATE lessoner.entry SET deleted_at = NULL WHERE id = :id AND owner_id = :ownerId",
        nativeQuery = true,
    )
    fun restore(
        @Param("id") id: UUID,
        @Param("ownerId") ownerId: UUID,
    ): Int
}
