package com.proactivedevs.lessoner.domain.practice

import java.time.Instant

data class PracticeSummary(
    val counts: ReviewCounts,
    val finishedClassesSinceLastPractice: Int,
    val reminder: Boolean,
    val nextReview: NextReview?,
    val inProgressTest: PracticeTestProgress?,
) {
    companion object {
        const val REMINDER_CLASSES = 2

        fun of(
            counts: ReviewCounts,
            finishedClassesSinceLastPractice: Int,
            classInProgress: Boolean,
            nextReview: NextReview?,
            inProgressTest: PracticeTestProgress?,
        ): PracticeSummary =
            PracticeSummary(
                counts = counts,
                finishedClassesSinceLastPractice = finishedClassesSinceLastPractice,
                reminder = finishedClassesSinceLastPractice >= REMINDER_CLASSES && counts.due > 0 && !classInProgress,
                nextReview = nextReview.takeIf { counts.isUpToDate },
                inProgressTest = inProgressTest,
            )

        fun practiceSince(
            lastAnsweredAt: Instant?,
            firstEntryAt: Instant?,
        ): Instant? = lastAnsweredAt ?: firstEntryAt
    }
}
