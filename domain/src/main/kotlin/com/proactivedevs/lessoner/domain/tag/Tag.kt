package com.proactivedevs.lessoner.domain.tag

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
) {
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
        ): Tag = Tag(TagId.new(), ownerId, name, color, now.truncatedTo(ChronoUnit.MICROS))

        fun restore(
            id: TagId,
            ownerId: OwnerId,
            name: TagName,
            color: TagColor,
            createdAt: Instant,
        ): Tag = Tag(id, ownerId, name, color, createdAt)
    }
}
