package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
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
    val classSessionId: ClassSessionId?,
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
                classSessionId = classSessionId,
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
            activeSession: ClassSession?,
            now: Instant,
        ): Entry {
            require(activeSession == null || (activeSession.isActive && activeSession.ownerId == ownerId)) {
                "The class session must be in progress and belong to the owner"
            }
            val registeredAt = now.truncatedTo(ChronoUnit.MICROS)
            return Entry(
                id = EntryId.new(),
                ownerId = ownerId,
                originalText = originalText,
                correctedText = correctedText,
                explanation = explanation,
                tagIds = tagIds,
                classSessionId = activeSession?.id,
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
            classSessionId: ClassSessionId?,
            occurredAt: Instant,
            createdAt: Instant,
            updatedAt: Instant,
        ): Entry =
            Entry(
                id,
                ownerId,
                originalText,
                correctedText,
                explanation,
                tagIds,
                classSessionId,
                occurredAt,
                createdAt,
                updatedAt,
            )
    }
}
