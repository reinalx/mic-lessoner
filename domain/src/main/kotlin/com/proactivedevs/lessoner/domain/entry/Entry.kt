package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant
import java.time.temporal.ChronoUnit

data class Entry private constructor(
    val id: EntryId,
    val ownerId: OwnerId,
    val originalText: EntryText,
    val correctedText: EntryText,
    val explanation: Explanation?,
    val occurredAt: Instant,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val isPending: Boolean get() = explanation == null

    fun registrationFingerprint(): RequestFingerprint =
        RequestFingerprint.of(originalText.value, correctedText.value, explanation?.value)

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
            now: Instant,
        ): Entry {
            val registeredAt = now.truncatedTo(ChronoUnit.MICROS)
            return Entry(
                id = EntryId.new(),
                ownerId = ownerId,
                originalText = originalText,
                correctedText = correctedText,
                explanation = explanation,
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
            occurredAt: Instant,
            createdAt: Instant,
            updatedAt: Instant,
        ): Entry = Entry(id, ownerId, originalText, correctedText, explanation, occurredAt, createdAt, updatedAt)
    }
}
