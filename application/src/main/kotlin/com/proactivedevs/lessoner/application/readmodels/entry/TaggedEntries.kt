package com.proactivedevs.lessoner.application.readmodels.entry

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagAssignment
import com.proactivedevs.lessoner.domain.tag.TagId
import org.springframework.stereotype.Component

@Component
class TaggedEntries(
    private val tagRepository: TagRepository,
) {
    fun tagsOf(
        ownerId: OwnerId,
        ids: Set<TagId>,
    ): List<Tag> = assignable(ownerId, ids, kept = ids)

    fun assignable(
        ownerId: OwnerId,
        ids: Set<TagId>,
        kept: Set<TagId> = emptySet(),
    ): List<Tag> {
        if (ids.isEmpty()) return emptyList()
        val found = this.tagRepository.findAllByIds(ownerId, ids)
        val missing = TagAssignment.missing(ids, found, kept)
        if (missing.isNotEmpty()) {
            throw FunctionalException(
                ErrorCode.TAG_NOT_FOUND,
                mapOf("tagIds" to missing.map { it.value.toString() }.sorted()),
            )
        }
        return found.sortedWith(Tag.BY_NAME)
    }

    fun of(
        ownerId: OwnerId,
        entry: Entry,
    ): TaggedEntry = of(ownerId, listOf(entry)).single()

    fun of(
        ownerId: OwnerId,
        entries: List<Entry>,
    ): List<TaggedEntry> {
        val tagsById = tagsOf(ownerId, entries.flatMap { it.tagIds }.toSet()).associateBy { it.id }
        return entries.map { entry ->
            TaggedEntry(entry, entry.tagIds.map { tagsById.getValue(it) }.sortedWith(Tag.BY_NAME))
        }
    }
}
