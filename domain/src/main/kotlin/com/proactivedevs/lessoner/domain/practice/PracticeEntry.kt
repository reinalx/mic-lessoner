package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.practice.exercise.SentenceDiff

data class PracticeEntry(
    val entryId: EntryId,
    val sentence: String,
    val changes: List<TextRange>,
    val memory: MemoryState,
) {
    companion object {
        fun of(
            entryId: EntryId,
            originalText: String,
            correctedText: String,
            memory: MemoryState,
        ): PracticeEntry =
            PracticeEntry(entryId, correctedText, SentenceDiff.of(originalText, correctedText).addedRanges, memory)
    }
}
