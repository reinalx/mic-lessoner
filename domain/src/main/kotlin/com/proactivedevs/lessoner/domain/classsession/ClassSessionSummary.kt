package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagRanking
import com.proactivedevs.lessoner.domain.tag.TagUsage

data class ClassSessionSummary(
    val session: ClassSession,
    val durationMinutes: Int?,
    val counts: EntryCounts,
    val entryCount: Int,
    val pendingCount: Int,
    val topTags: List<TagUsage>,
) {
    companion object {
        const val TOP_TAGS = 3

        fun of(
            session: ClassSession,
            entries: List<Entry>,
            tags: List<Tag>,
        ): ClassSessionSummary {
            val stats = ClassEntryStats.of(entries)
            return ClassSessionSummary(
                session = session,
                durationMinutes = session.durationMinutes(),
                counts = stats.counts,
                entryCount = stats.entryCount,
                pendingCount = stats.pendingCount,
                topTags = topTags(entries, tags),
            )
        }

        private fun topTags(
            entries: List<Entry>,
            tags: List<Tag>,
        ): List<TagUsage> {
            val tagsById = tags.associateBy { it.id }
            val usages =
                entries
                    .flatMap { it.tagIds }
                    .groupingBy { it }
                    .eachCount()
                    .map { (tagId, count) ->
                        val tag = requireNotNull(tagsById[tagId]) { "The tag $tagId is missing" }
                        TagUsage(tag, count.toLong())
                    }
            val usageByTag = usages.associateBy { it.tag.id }
            return TagRanking.byUsage(usages).take(TOP_TAGS).map { usageByTag.getValue(it.id) }
        }
    }
}
