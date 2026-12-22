package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import java.time.Instant
import java.util.UUID

object PracticeFixtures {
    val OWNER = OwnerId(UUID.randomUUID())
    val NOW: Instant = Instant.parse("2026-12-10T17:00:00Z")

    fun entry(
        original: String = "Yesterday I have gone to the supermarket.",
        corrected: String = "Yesterday I went to the supermarket.",
        tags: Set<TagId> = emptySet(),
        createdAt: Instant = NOW.minusSeconds(86_400),
        type: EntryType = EntryType.ERROR,
        explanation: String? = "Past simple",
    ): Entry =
        Entry.restore(
            id = EntryId.new(),
            ownerId = OWNER,
            type = type,
            originalText = EntryText.of(original),
            correctedText = EntryText.of(corrected),
            explanation = Explanation.ofNullable(explanation),
            tagIds = tags,
            classSessionId = null,
            occurredAt = createdAt,
            createdAt = createdAt,
            updatedAt = createdAt,
        )
}
