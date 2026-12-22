package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class PracticeCandidate(
    val entry: Entry,
    val review: ReviewItem?,
)

object TopErrorTags {
    private const val SIZE = 3

    fun of(
        counts: TagErrorCounts,
        tags: List<Tag>,
    ): Set<TagId> =
        tags
            .filter { !it.isDeleted && (counts.byTag[it.id] ?: 0) > 0 }
            .sortedWith(compareByDescending<Tag> { counts.byTag.getValue(it.id) }.then(Tag.BY_NAME))
            .take(SIZE)
            .map { it.id }
            .toSet()
}

object PracticeSelection {
    const val MAX_QUESTIONS = 20

    fun of(
        candidates: List<PracticeCandidate>,
        tagErrors: TagErrorCounts,
        today: LocalDate,
        zone: ZoneId,
    ): List<PracticeCandidate> {
        val (practiced, new) =
            candidates
                .filter { it.entry.originalText != it.entry.correctedText }
                .partition { it.review != null }
        val byWait =
            practiced.sortedWith(
                compareByDescending<PracticeCandidate> { daysWaiting(it, today, zone) }
                    .thenByDescending { it.review?.memory?.lapses }
                    .thenBy { it.review?.memory?.dueAt }
                    .thenBy { it.entry.createdAt },
            )
        val byTagErrors =
            new.sortedWith(
                compareByDescending<PracticeCandidate> { errorsOf(it.entry, tagErrors) }
                    .thenBy { it.entry.createdAt },
            )
        return (byWait + byTagErrors).take(MAX_QUESTIONS)
    }

    private fun daysWaiting(
        candidate: PracticeCandidate,
        today: LocalDate,
        zone: ZoneId,
    ): Long =
        candidate.review?.let {
            ChronoUnit.DAYS.between(
                it.memory.dueAt
                    .atZone(zone)
                    .toLocalDate(),
                today,
            )
        } ?: 0

    private fun errorsOf(
        entry: Entry,
        counts: TagErrorCounts,
    ): Int = entry.tagIds.maxOfOrNull { counts.byTag[it] ?: 0 } ?: 0
}
