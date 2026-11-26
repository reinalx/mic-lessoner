package com.proactivedevs.lessoner.application.readmodels.entry

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.tag.TagId

data class ListedEntry(
    val entry: TaggedEntry,
    val highlight: EntryHighlight?,
)

data class EntryHighlight(
    val entryId: EntryId,
    val originalText: List<TextRange>,
    val correctedText: List<TextRange>,
    val explanation: List<TextRange>,
    val tags: List<TagHighlight>,
) {
    companion object {
        fun of(
            tagged: TaggedEntry,
            search: EntrySearch,
        ): EntryHighlight =
            EntryHighlight(
                entryId = tagged.entry.id,
                originalText = search.rangesIn(tagged.entry.originalText.value),
                correctedText = search.rangesIn(tagged.entry.correctedText.value),
                explanation = search.rangesIn(tagged.entry.explanation?.value),
                tags =
                    tagged.tags.mapNotNull { tag ->
                        search.rangesIn(tag.name.value).takeIf { it.isNotEmpty() }?.let { TagHighlight(tag.id, it) }
                    },
            )
    }
}

data class TagHighlight(
    val tagId: TagId,
    val ranges: List<TextRange>,
)
