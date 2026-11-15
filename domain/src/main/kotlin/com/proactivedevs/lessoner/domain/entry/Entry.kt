package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import java.time.Instant
import java.time.temporal.ChronoUnit

data class Entry private constructor(
    val id: EntryId,
    val ownerId: OwnerId,
    val originalText: EntryText,
    val correctedText: EntryText,
    val explanation: Explanation?,
    val tagIds: Set<TagId>,
    val occurredAt: Instant,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val isPending: Boolean get() = explanation == null || tagIds.isEmpty()

    fun registrationFingerprint(): RequestFingerprint =
        RequestFingerprint.of(
            originalText.value,
            correctedText.value,
            explanation?.value,
            *listOfNotNull(tagIdsPart()).toTypedArray(),
        )

    private fun tagIdsPart(): String? =
        tagIds
            .takeIf { it.isNotEmpty() }
            ?.map { it.value.toString() }
            ?.sorted()
            ?.joinToString(",")

    fun edit(
        edit: EntryEdit,
        now: Instant,
    ): Entry {
        val edited =
            Entry(
                id = id,
                ownerId = ownerId,
                originalText = edit.originalText ?: originalText,
                correctedText = edit.correctedText ?: correctedText,
                explanation =
                    when (val change = edit.explanation) {
                        ExplanationEdit.Keep -> explanation
                        is ExplanationEdit.Replace -> change.explanation
                    },
                tagIds = edit.tagIds ?: tagIds,
                occurredAt = occurredAt,
                createdAt = createdAt,
                updatedAt = updatedAt,
            )
        return if (edited == this) this else edited.copy(updatedAt = now.truncatedTo(ChronoUnit.MICROS))
    }

    companion object {
        fun register(
            ownerId: OwnerId,
            originalText: EntryText,
            correctedText: EntryText,
            explanation: Explanation?,
            tagIds: Set<TagId>,
            now: Instant,
        ): Entry {
            val registeredAt = now.truncatedTo(ChronoUnit.MICROS)
            return Entry(
                id = EntryId.new(),
                ownerId = ownerId,
                originalText = originalText,
                correctedText = correctedText,
                explanation = explanation,
                tagIds = tagIds,
                occurredAt = registeredAt,
                createdAt = registeredAt,
                updatedAt = registeredAt,
            )
        }

        fun restore(
            id: EntryId,
            ownerId: OwnerId,
            originalText: EntryText,
            correctedText: EntryText,
            explanation: Explanation?,
            tagIds: Set<TagId>,
            occurredAt: Instant,
            createdAt: Instant,
            updatedAt: Instant,
        ): Entry =
            Entry(id, ownerId, originalText, correctedText, explanation, tagIds, occurredAt, createdAt, updatedAt)
    }
}
