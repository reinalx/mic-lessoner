package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.text.Collator
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Tag private constructor(
    val id: TagId,
    val ownerId: OwnerId,
    val name: TagName,
    val color: TagColor,
    val createdAt: Instant,
    val deletedAt: Instant?,
) {
    val isDeleted: Boolean get() = deletedAt != null

    fun rename(name: TagName): Tag = copy(name = name)

    fun delete(now: Instant): Tag = if (isDeleted) this else copy(deletedAt = now.truncatedTo(ChronoUnit.MICROS))

    fun recover(): Tag = copy(deletedAt = null)

    fun nameConflict(): FunctionalException =
        FunctionalException(
            if (isDeleted) ErrorCode.TAG_NAME_DELETED else ErrorCode.TAG_NAME_IN_USE,
            mapOf("tagId" to id.value.toString(), "name" to name.value),
        )

    companion object {
        private val collator: Collator =
            Collator.getInstance(Locale.forLanguageTag("es")).apply { strength = Collator.PRIMARY }

        val BY_NAME: Comparator<Tag> =
            Comparator<Tag> {
                a,
                b,
                ->
                collator.compare(a.name.value, b.name.value)
            }.thenComparing { tag -> tag.id.value }

        fun create(
            ownerId: OwnerId,
            name: TagName,
            color: TagColor,
            now: Instant,
        ): Tag = Tag(TagId.new(), ownerId, name, color, now.truncatedTo(ChronoUnit.MICROS), deletedAt = null)

        fun create(
            ownerId: OwnerId,
            name: TagName,
            now: Instant,
        ): Tag = create(ownerId, name, TagColor.SLATE, now)

        fun restore(
            id: TagId,
            ownerId: OwnerId,
            name: TagName,
            color: TagColor,
            createdAt: Instant,
            deletedAt: Instant? = null,
        ): Tag = Tag(id, ownerId, name, color, createdAt, deletedAt)
    }
}
