package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.TagDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.TagMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.TagJpaRepository
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class TagPostgresqlAdapter(
    private val jpaRepository: TagJpaRepository,
    private val mapper: TagMapper,
) : TagRepository {
    override fun hasAnyInitialCatalog(): Boolean = this.jpaRepository.hasAnyInitialCatalog()

    override fun claimInitialCatalog(
        ownerId: OwnerId,
        now: Instant,
    ): Boolean = this.jpaRepository.claimInitialCatalog(ownerId.value, now) == 1

    override fun saveAll(tags: List<Tag>) {
        this.jpaRepository.saveAll(tags.map(this.mapper::toDb))
    }

    override fun findAllByIds(
        ownerId: OwnerId,
        ids: Set<TagId>,
    ): List<Tag> =
        this.jpaRepository
            .findAllByOwnerIdAndIdIn(ownerId.value, ids.map { it.value })
            .map(this.mapper::toDomain)

    override fun findById(
        ownerId: OwnerId,
        id: TagId,
    ): Tag? = this.jpaRepository.findByOwnerIdAndId(ownerId.value, id.value)?.let(this.mapper::toDomain)

    override fun findByName(
        ownerId: OwnerId,
        name: TagName,
    ): Tag? = this.jpaRepository.findByName(ownerId.value, name.value)?.let(this.mapper::toDomain)

    override fun save(tag: Tag) {
        this.jpaRepository.save(this.mapper.toDb(tag))
    }

    override fun countEntries(
        ownerId: OwnerId,
        tagId: TagId,
    ): Long = this.jpaRepository.countEntries(ownerId.value, tagId.value)

    override fun findUsages(
        ownerId: OwnerId,
        deleted: Boolean,
    ): List<TagUsage> =
        this.jpaRepository.findUsages(ownerId.value, deleted).map { (tag, entries) ->
            TagUsage(this.mapper.toDomain(tag as TagDb), entries as Long)
        }
}
