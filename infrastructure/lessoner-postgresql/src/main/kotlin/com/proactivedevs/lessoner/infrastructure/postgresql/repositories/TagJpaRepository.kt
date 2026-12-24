package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.TagDb
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface TagJpaRepository : JpaRepository<TagDb, UUID> {
    @Query(value = "SELECT EXISTS (SELECT 1 FROM lessoner.tag_catalog_seed)", nativeQuery = true)
    fun hasAnyInitialCatalog(): Boolean

    @Modifying
    @Query(
        value =
            "INSERT INTO lessoner.tag_catalog_seed (owner_id, seeded_at) " +
                "VALUES (:ownerId, :seededAt) ON CONFLICT (owner_id) DO NOTHING",
        nativeQuery = true,
    )
    fun claimInitialCatalog(
        @Param("ownerId") ownerId: UUID,
        @Param("seededAt") seededAt: Instant,
    ): Int

    fun findAllByOwnerIdAndIdIn(
        ownerId: UUID,
        ids: Collection<UUID>,
    ): List<TagDb>

    fun findByOwnerIdAndId(
        ownerId: UUID,
        id: UUID,
    ): TagDb?

    @Query(
        value =
            "SELECT * FROM lessoner.tag WHERE owner_id = :ownerId " +
                "AND lessoner.lessoner_fold(name) = lessoner.lessoner_fold(:name)",
        nativeQuery = true,
    )
    fun findByName(
        @Param("ownerId") ownerId: UUID,
        @Param("name") name: String,
    ): TagDb?

    @Query("select count(e) from EntryDb e join e.tagIds ti where ti = :tagId and e.ownerId = :ownerId")
    fun countEntries(
        @Param("ownerId") ownerId: UUID,
        @Param("tagId") tagId: UUID,
    ): Long

    @Query(
        "select t, (select count(e) from EntryDb e join e.tagIds ti where ti = t.id and e.ownerId = :ownerId) " +
            "from TagDb t where t.ownerId = :ownerId and case when t.deletedAt is null then false else true end = :deleted",
    )
    fun findUsages(
        @Param("ownerId") ownerId: UUID,
        @Param("deleted") deleted: Boolean,
    ): List<Array<Any>>
}
