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
    val type: EntryType,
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

    fun ensureClassChangeAllowed(
        target: ClassSessionId?,
        active: ClassSession?,
    ) {
        if (active != null && target != this.classSessionId) throw active.alreadyActiveError()
    }

    fun edit(
        edit: EntryEdit,
        now: Instant,
    ): Entry {
        val edited =
            Entry(
                id = id,
                ownerId = ownerId,
                type = edit.type ?: type,
                originalText = edit.originalText ?: originalText,
                correctedText = edit.correctedText ?: correctedText,
                explanation =
                    when (val change = edit.explanation) {
                        ExplanationEdit.Keep -> explanation
                        is ExplanationEdit.Replace -> change.explanation
                    },
                tagIds = edit.tagIds ?: tagIds,
                classSessionId =
                    when (val change = edit.classSession) {
                        ClassSessionChange.Keep -> classSessionId
                        is ClassSessionChange.MoveTo -> change.id
                    },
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
            classSession: ClassSession?,
            now: Instant,
            requested: ClassSessionRequest = ClassSessionRequest.Unspecified,
            type: EntryType = EntryType.ERROR,
        ): Entry {
            require(classSession == null || classSession.ownerId == ownerId) {
                "The class session must belong to the owner"
            }
            require(requested !is ClassSessionRequest.Of || requested.id == classSession?.id) {
                "The class session must be the one requested"
            }
            val registeredAt = now.truncatedTo(ChronoUnit.MICROS)
            return Entry(
                id = EntryId.new(),
                ownerId = ownerId,
                type = type,
                originalText = originalText,
                correctedText = correctedText,
                explanation = explanation,
                tagIds = tagIds,
                classSessionId = classSession?.id,
                occurredAt = registeredAt,
                createdAt = registeredAt,
                updatedAt = registeredAt,
            )
        }

        fun fingerprintOf(
            originalText: EntryText,
            correctedText: EntryText,
            explanation: Explanation?,
            tagIds: Set<TagId>,
            requested: ClassSessionRequest,
            type: EntryType = EntryType.ERROR,
        ): RequestFingerprint =
            RequestFingerprint.of(
                originalText.value,
                correctedText.value,
                explanation?.value,
                *listOfNotNull(tagIdsPart(tagIds), requested.fingerprintPart(), typePart(type)).toTypedArray(),
            )

        private fun typePart(type: EntryType): String? = type.takeIf { it == EntryType.IMPROVEMENT }?.let { "type:$it" }

        private fun tagIdsPart(tagIds: Set<TagId>): String? =
            tagIds
                .takeIf { it.isNotEmpty() }
                ?.map { it.value.toString() }
                ?.sorted()
                ?.joinToString(",")

        fun restore(
            id: EntryId,
            ownerId: OwnerId,
            type: EntryType,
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
                type,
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
