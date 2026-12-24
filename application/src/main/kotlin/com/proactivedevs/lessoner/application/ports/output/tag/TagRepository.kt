package com.proactivedevs.lessoner.application.ports.output.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import java.time.Instant

interface TagRepository {
    fun hasAnyInitialCatalog(): Boolean

    fun claimInitialCatalog(
        ownerId: OwnerId,
        now: Instant,
    ): Boolean

    fun saveAll(tags: List<Tag>)

    fun findAllByIds(
        ownerId: OwnerId,
        ids: Set<TagId>,
    ): List<Tag>

    fun findById(
        ownerId: OwnerId,
        id: TagId,
    ): Tag?

    /** Ignores case and accents, and includes deleted tags. */
    fun findByName(
        ownerId: OwnerId,
        name: TagName,
    ): Tag?

    fun save(tag: Tag)

    fun countEntries(
        ownerId: OwnerId,
        tagId: TagId,
    ): Long

    fun findUsages(
        ownerId: OwnerId,
        deleted: Boolean,
    ): List<TagUsage>
}
